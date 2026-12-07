package com.example.network

import com.example.data.GatewayInfo
import com.example.data.RouterProfile
import java.net.URI

/**
 * Enforces strict local network boundaries for cleartext HTTP and local self-signed HTTPS:
 * localhost, mwlogin.net, 10.*, 172.16-31.*, and 192.168.*.
 *
 * Uses pure Java URI parsing so policy logic is 100% unit-testable on the JVM as well as Android.
 */
object LocalNetworkPolicy {

    fun isLocalRouterHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val normalized = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (normalized == "localhost" || normalized == "127.0.0.1") return true
        if (normalized == "mwlogin.net" || normalized.endsWith(".mwlogin.net")) return true
        return isRfc1918Ipv4(normalized)
    }

    fun isRfc1918Ipv4(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it < 0 || it > 255 }) return false
        val b0 = octets[0]
        val b1 = octets[1]
        return when {
            b0 == 10 -> true // 10.0.0.0/8
            b0 == 172 && b1 in 16..31 -> true // 172.16.0.0/12
            b0 == 192 && b1 == 168 -> true // 192.168.0.0/16
            else -> false
        }
    }

    fun isIpv4Literal(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val parts = host.trim().split(".")
        if (parts.size != 4) return false
        return parts.all { part ->
            val n = part.toIntOrNull() ?: return false
            n in 0..255
        }
    }

    fun extractHost(urlOrHost: String?): String? {
        if (urlOrHost.isNullOrBlank()) return null
        val trimmed = urlOrHost.trim()
        if (!trimmed.contains("://")) {
            val hostPart = trimmed.substringBefore("/").substringBefore(":")
            return hostPart.takeIf { it.isNotBlank() }
        }
        return runCatching { URI(trimmed).host }.getOrNull()
    }

    fun normalizeBaseUrl(rawUrl: String, defaultScheme: String = "http"): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            val scheme = if (trimmed.equals("mwlogin.net", ignoreCase = true) ||
                trimmed.startsWith("mwlogin.net/", ignoreCase = true)
            ) {
                "https"
            } else {
                defaultScheme
            }
            "$scheme://$trimmed"
        }
    }

    fun isUrlAllowedForRouterTraffic(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host ?: return false
        return when (scheme) {
            "https", "http" -> isLocalRouterHost(host)
            else -> false
        }
    }

    /**
     * Returns true when both [profileBaseUrl] (as an explicit IPv4 host) and [detectedGatewayIp]
     * are RFC1918 IPv4 addresses on different /24 subnets (e.g., 192.168.0.1 vs 192.168.1.123).
     * Domain aliases such as mwlogin.net are not flagged as subnet mismatches.
     */
    fun areOnDifferentSubnets(profileBaseUrl: String, detectedGatewayIp: String?): Boolean {
        if (detectedGatewayIp.isNullOrBlank() || !isIpv4Literal(detectedGatewayIp)) return false
        val profileHost = extractHost(profileBaseUrl) ?: return false
        if (!isIpv4Literal(profileHost)) return false
        val profileSubnet = profileHost.split(".").take(3)
        val gatewaySubnet = detectedGatewayIp.trim().split(".").take(3)
        return profileSubnet != gatewaySubnet
    }

    /**
     * Picks the router profile that best matches the active Wi-Fi SSID / detected gateway.
     * Defaults toward Mercusys (mwlogin.net) rather than TP-Link 192.168.0.1 when no TP-Link
     * indicator is present and the gateway is not on 192.168.0.x.
     */
    fun findBestMatchingProfileId(
        profiles: List<RouterProfile>,
        gatewayInfo: GatewayInfo
    ): String? {
        if (profiles.isEmpty()) return null
        val ssid = gatewayInfo.ssid.orEmpty().lowercase()
        val gwIp = gatewayInfo.gatewayIp

        // 1. SSID brand clues
        if (ssid.contains("mercusys") || ssid.contains("mr80") || ssid.contains("mr70") || ssid.contains("mr50")) {
            profiles.firstOrNull { it.id == "mercusys_mwlogin" || it.vendor.equals("Mercusys", ignoreCase = true) }
                ?.let { return it.id }
        }
        if (ssid.contains("tp-link") || ssid.contains("tplink") || ssid.contains("archer")) {
            profiles.firstOrNull { it.id == "tplink_local" || it.vendor.equals("TP-Link", ignoreCase = true) }
                ?.let { return it.id }
        }

        // 2. Exact host IP match in profile baseUrl
        if (!gwIp.isNullOrBlank()) {
            profiles.firstOrNull { extractHost(it.baseUrl) == gwIp }?.let { return it.id }
        }

        // 3. Subnet / brand fallback:
        // If detected gateway is 192.168.0.1 (typical TP-Link), match TP-Link;
        // otherwise prefer Mercusys (mwlogin.net) as primary profile (e.g. 192.168.1.x / 192.168.1.123)
        if (gwIp == "192.168.0.1") {
            profiles.firstOrNull { it.id == "tplink_local" }?.let { return it.id }
        }
        profiles.firstOrNull { it.id == "mercusys_mwlogin" || it.baseUrl.contains("mwlogin.net", ignoreCase = true) }
            ?.let { return it.id }

        // 4. Same /24 subnet match
        if (!gwIp.isNullOrBlank()) {
            profiles.firstOrNull { !areOnDifferentSubnets(it.baseUrl, gwIp) }?.let { return it.id }
        }

        return profiles.firstOrNull()?.id
    }

    /**
     * Resolves the effective base URL:
     * - Manual Profile Base URLs (`hasManualBaseUrl == true`) always take precedence.
     * - Otherwise, when `bindDetectedGateway == true` and a valid local DHCP gateway is detected,
     *   route through the detected DHCP gateway (preserving its http:// scheme).
     * - Otherwise fall back to `profileBaseUrl`.
     */
    fun resolveEffectiveBaseUrl(
        profileBaseUrl: String,
        detectedGatewayBaseUrl: String?,
        bindDetectedGateway: Boolean,
        hasManualBaseUrl: Boolean
    ): String {
        val normalizedProfileBase = normalizeBaseUrl(profileBaseUrl).ifBlank { "https://mwlogin.net" }
        if (hasManualBaseUrl) {
            return normalizedProfileBase
        }
        val detectedHost = extractHost(detectedGatewayBaseUrl)
        return if (bindDetectedGateway &&
            !detectedGatewayBaseUrl.isNullOrBlank() &&
            isLocalRouterHost(detectedHost)
        ) {
            normalizeBaseUrl(detectedGatewayBaseUrl)
        } else {
            normalizedProfileBase
        }
    }

    /**
     * Resolves a relative or profile URL against the active base URL and detected gateway,
     * preserving HTTP vs HTTPS of the effective target, updating/stripping `t=` query tokens
     * (never retaining stale tokens when `sessionToken` is blank), and preserving fragments.
     */
    fun resolveEndpointUrl(
        rawEndpoint: String,
        profileBaseUrl: String,
        detectedGatewayBaseUrl: String?,
        bindDetectedGateway: Boolean,
        sessionToken: String,
        hasManualBaseUrl: Boolean = false
    ): String {
        val trimmed = rawEndpoint.trim()
        val effectiveBase = resolveEffectiveBaseUrl(
            profileBaseUrl = profileBaseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl,
            bindDetectedGateway = bindDetectedGateway,
            hasManualBaseUrl = hasManualBaseUrl
        )

        val resolved = when {
            trimmed.isEmpty() -> effectiveBase
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> {
                val parsed = runCatching { URI(trimmed) }.getOrNull()
                val baseUri = runCatching { URI(effectiveBase) }.getOrNull()
                val shouldRewriteHost = parsed != null && baseUri != null && (
                    parsed.host.equals("mwlogin.net", ignoreCase = true) ||
                        hasManualBaseUrl
                    )
                if (shouldRewriteHost && parsed != null && baseUri != null) {
                    val path = parsed.rawPath.orEmpty()
                    val query = parsed.rawQuery?.let { "?$it" }.orEmpty()
                    val fragment = parsed.rawFragment?.let { "#$it" }.orEmpty()
                    "${baseUri.scheme}://${baseUri.rawAuthority}$path$query$fragment"
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("/") -> "$effectiveBase$trimmed"
            else -> "$effectiveBase/$trimmed"
        }

        return ensureTokenPreserved(resolved, sessionToken)
    }

    /**
     * When [sessionToken] is non-blank, sets or replaces the `t=` query parameter.
     * When [sessionToken] is blank, strips any stale `t=` query parameter (such as expired t=fd808fd1).
     */
    fun ensureTokenPreserved(url: String, sessionToken: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val fragmentPart = uri.rawFragment?.let { "#$it" }.orEmpty()
        val rawQuery = uri.rawQuery
        val params = if (!rawQuery.isNullOrBlank()) {
            rawQuery.split("&")
                .filter { it.isNotBlank() }
                .filterNot { it.startsWith("t=", ignoreCase = true) }
                .toMutableList()
        } else {
            mutableListOf()
        }

        if (sessionToken.isNotBlank()) {
            params.add("t=$sessionToken")
        }

        val queryPart = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        val scheme = uri.scheme ?: return url
        val authority = uri.rawAuthority ?: return url
        val path = uri.rawPath.orEmpty()
        return "$scheme://$authority$path$queryPart$fragmentPart"
    }
}

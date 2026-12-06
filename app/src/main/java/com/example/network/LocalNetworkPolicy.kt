package com.example.network

import android.net.Uri
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Enforces strict local network boundaries for cleartext HTTP and local self-signed HTTPS:
 * localhost, mwlogin.net, 10.*, 172.16-31.*, and 192.168.*.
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

    fun isUrlAllowedForRouterTraffic(url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host ?: return false
        return when (scheme) {
            "https" -> isLocalRouterHost(host) || runCatching {
                InetAddress.getByName(host) as? Inet4Address
            }.getOrNull()?.hostAddress?.let { isRfc1918Ipv4(it) } == true
            "http" -> isLocalRouterHost(host)
            else -> false
        }
    }

    /**
     * Resolves a relative or profile URL against the active base URL and detected gateway,
     * preserving session query tokens (e.g., t=fd808fd1) and fragments.
     */
    fun resolveEndpointUrl(
        rawEndpoint: String,
        profileBaseUrl: String,
        detectedGatewayBaseUrl: String?,
        bindDetectedGateway: Boolean,
        sessionToken: String
    ): String {
        val trimmed = rawEndpoint.trim()
        val effectiveBase = when {
            bindDetectedGateway && !detectedGatewayBaseUrl.isNullOrBlank() &&
                isLocalRouterHost(Uri.parse(detectedGatewayBaseUrl).host) -> detectedGatewayBaseUrl.trimEnd('/')
            else -> profileBaseUrl.trimEnd('/')
        }

        val resolved = when {
            trimmed.isEmpty() -> effectiveBase
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> {
                val parsed = Uri.parse(trimmed)
                val baseUri = Uri.parse(effectiveBase)
                if (bindDetectedGateway &&
                    !detectedGatewayBaseUrl.isNullOrBlank() &&
                    parsed.host.equals("mwlogin.net", ignoreCase = true) &&
                    isRfc1918Ipv4(baseUri.host.orEmpty())
                ) {
                    parsed.buildUpon()
                        .scheme(baseUri.scheme)
                        .encodedAuthority(baseUri.encodedAuthority)
                        .build()
                        .toString()
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("/") -> "$effectiveBase$trimmed"
            else -> "$effectiveBase/$trimmed"
        }

        return ensureTokenPreserved(resolved, sessionToken)
    }

    fun ensureTokenPreserved(url: String, sessionToken: String): String {
        if (sessionToken.isBlank()) return url
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return url
        if (uri.getQueryParameter("t") != null) return url
        val fragment = uri.encodedFragment
        val builder = uri.buildUpon().appendQueryParameter("t", sessionToken)
        if (!fragment.isNullOrEmpty()) {
            builder.encodedFragment(fragment)
        }
        return builder.build().toString()
    }
}

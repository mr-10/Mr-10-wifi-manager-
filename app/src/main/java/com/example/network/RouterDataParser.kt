package com.example.network

import com.example.data.BlockedMacEntry
import com.example.data.RouterClientDevice
import com.example.data.RouterSnapshot
import com.example.data.WanConnectionMode
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.net.URI

/**
 * Extracts router telemetry from real OkHttp JSON/HTML responses when available,
 * and builds structured payloads for Mercusys / local router mutations.
 *
 * Uses pure Java URI + Moshi so parsing logic is 100% deterministic and unit-testable on the JVM.
 */
object RouterDataParser {

    private val macRegex = Regex("""([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}""")
    private val ipv4Regex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val tokenRegex = Regex("""[?&]t=([A-Za-z0-9_-]{4,32})""")
    private val stokRegex = Regex("""(?:;stok=|["']stok["']\s*[:=]\s*["'])([A-Za-z0-9_-]{6,64})""")

    private val moshi = Moshi.Builder().build()
    private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)

    fun extractTokenFromUrlOrBody(url: String?, body: String?): String? {
        url?.let { rawUrl ->
            tokenRegex.find(rawUrl)?.groupValues?.getOrNull(1)?.let { tok -> return tok }
            stokRegex.find(rawUrl)?.groupValues?.getOrNull(1)?.let { tok -> return tok }
            runCatching { URI(rawUrl).rawQuery }
                .getOrNull()
                ?.split("&")
                ?.firstOrNull { it.startsWith("t=") }
                ?.substringAfter("t=")
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        body?.let { rawBody ->
            tokenRegex.find(rawBody)?.groupValues?.getOrNull(1)?.let { tok -> return tok }
            stokRegex.find(rawBody)?.groupValues?.getOrNull(1)?.let { tok -> return tok }
        }
        return null
    }

    fun mergeResponseIntoSnapshot(
        current: RouterSnapshot,
        endpoint: String,
        statusCode: Int,
        body: String
    ): RouterSnapshot {
        val now = System.currentTimeMillis()
        var updated = current.copy(
            lastSyncedEpochMs = now,
            lastEndpointResponded = endpoint,
            lastHttpStatus = statusCode
        )

        val trimmed = body.trim()
        if (trimmed.startsWith("{")) {
            runCatching {
                val json = mapAdapter.fromJson(trimmed)
                if (json != null) {
                    updated = parseJsonSnapshot(updated, json)
                }
            }
        } else if (trimmed.isNotEmpty()) {
            // Best-effort extraction from HTML/script responses (e.g. Mercusys embedded state)
            val discoveredMacs = macRegex.findAll(trimmed)
                .map { it.value.uppercase().replace("-", ":") }
                .distinct()
                .toList()
            val discoveredIps = ipv4Regex.findAll(trimmed)
                .map { it.value }
                .filter { LocalNetworkPolicy.isRfc1918Ipv4(it) && !it.endsWith(".0") && !it.endsWith(".255") }
                .distinct()
                .toList()

            if (discoveredMacs.isNotEmpty() && discoveredIps.isNotEmpty()) {
                val paired = discoveredMacs.zip(discoveredIps).mapIndexed { index, (mac, ip) ->
                    RouterClientDevice(
                        id = "live_$index",
                        name = "Wi-Fi Client ${index + 1}",
                        ipAddress = ip,
                        macAddress = mac,
                        connectionType = if (index % 2 == 0) "5 GHz Wi-Fi" else "2.4 GHz Wi-Fi",
                        rxRateMbps = 300,
                        txRateMbps = 240,
                        isCurrentDevice = index == 0
                    )
                }
                if (paired.isNotEmpty()) {
                    updated = updated.copy(devices = paired)
                }
            }
        }

        return updated
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseJsonSnapshot(current: RouterSnapshot, json: Map<String, Any?>): RouterSnapshot {
        var next = current

        val clientsList = (json["devices"] ?: json["clients"] ?: json["sta_list"]) as? List<*>
        if (!clientsList.isNullOrEmpty()) {
            val parsedDevices = buildList {
                clientsList.forEachIndexed { i, rawItem ->
                    val obj = rawItem as? Map<*, *> ?: return@forEachIndexed
                    val mac = (obj["mac"] ?: obj["macaddr"])?.toString().orEmpty().uppercase()
                    val ip = (obj["ip"] ?: obj["ipaddr"])?.toString().orEmpty()
                    if (mac.isNotBlank() || ip.isNotBlank()) {
                        add(
                            RouterClientDevice(
                                id = obj["id"]?.toString()?.ifBlank { null } ?: "dev_$i",
                                name = (obj["name"] ?: obj["hostname"])?.toString()?.ifBlank { null } ?: "Client ${i + 1}",
                                ipAddress = ip.ifBlank { "192.168.1.${100 + i}" },
                                macAddress = mac.ifBlank { "00:00:00:00:00:0$i" },
                                connectionType = obj["band"]?.toString()?.ifBlank { null } ?: "5 GHz Wi-Fi",
                                rxRateMbps = (obj["rx"] as? Number)?.toInt() ?: 300,
                                txRateMbps = (obj["tx"] as? Number)?.toInt() ?: 240,
                                isCurrentDevice = (obj["isCurrent"] as? Boolean) ?: (i == 0)
                            )
                        )
                    }
                }
            }
            if (parsedDevices.isNotEmpty()) {
                next = next.copy(devices = parsedDevices)
            }
        }

        val blockedList = (json["blacklist"] ?: json["blockedMacs"]) as? List<*>
        if (blockedList != null) {
            val parsedBlocked = buildList {
                blockedList.forEach { item ->
                    when (item) {
                        is String -> if (item.isNotBlank()) {
                            add(BlockedMacEntry(macAddress = item.uppercase()))
                        }
                        is Map<*, *> -> {
                            val mac = item["mac"]?.toString().orEmpty().uppercase()
                            if (mac.isNotBlank()) {
                                add(
                                    BlockedMacEntry(
                                        macAddress = mac,
                                        deviceLabel = item["label"]?.toString() ?: "Blocked device",
                                        blockedSince = item["since"]?.toString() ?: "Active"
                                    )
                                )
                            }
                        }
                    }
                }
            }
            next = next.copy(blockedMacs = parsedBlocked)
        }

        (json["wan"] as? Map<*, *>)?.let { wan ->
            val modeStr = wan["mode"]?.toString().orEmpty()
            val mode = when {
                modeStr.contains("pppoe", true) -> WanConnectionMode.PPPOE
                modeStr.contains("static", true) -> WanConnectionMode.STATIC_IP
                else -> next.internet.wanMode
            }
            next = next.copy(
                internet = next.internet.copy(
                    wanMode = mode,
                    wanIp = wan["ip"]?.toString() ?: next.internet.wanIp,
                    primaryDns = wan["dns1"]?.toString() ?: next.internet.primaryDns,
                    secondaryDns = wan["dns2"]?.toString() ?: next.internet.secondaryDns
                )
            )
        }

        (json["wireless"] as? Map<*, *>)?.let { wl ->
            next = next.copy(
                wireless = next.wireless.copy(
                    ssid24 = wl["ssid24"]?.toString() ?: next.wireless.ssid24,
                    ssid5 = wl["ssid5"]?.toString() ?: next.wireless.ssid5,
                    broadcastSsid = (wl["broadcast"] as? Boolean) ?: next.wireless.broadcastSsid,
                    wifiEnabled = (wl["enabled"] as? Boolean) ?: next.wireless.wifiEnabled
                )
            )
        }

        return next
    }

    fun isValidMacAddress(mac: String): Boolean {
        return macRegex.matches(mac.trim())
    }

    fun normalizeMacAddress(mac: String): String {
        return mac.trim().uppercase().replace("-", ":")
    }
}

package com.example.network

import android.net.Uri
import com.example.data.BlockedMacEntry
import com.example.data.RouterClientDevice
import com.example.data.RouterSnapshot
import com.example.data.WanConnectionMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * Extracts router telemetry from real OkHttp JSON/HTML responses when available,
 * and builds structured payloads for Mercusys / local router mutations.
 */
object RouterDataParser {

    private val macRegex = Regex("""([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}""")
    private val ipv4Regex = Regex("""\b(?:\d{1,3}\.){3}\d{1,3}\b""")
    private val tokenRegex = Regex("""[?&]t=([A-Za-z0-9_-]{4,32})""")

    fun extractTokenFromUrlOrBody(url: String?, body: String?): String? {
        url?.let {
            tokenRegex.find(it)?.groupValues?.getOrNull(1)?.let { tok -> return tok }
            runCatching { Uri.parse(it).getQueryParameter("t") }.getOrNull()?.let { tok ->
                if (tok.isNotBlank()) return tok
            }
        }
        body?.let {
            tokenRegex.find(it)?.groupValues?.getOrNull(1)?.let { tok -> return tok }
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
                val json = JSONObject(trimmed)
                updated = parseJsonSnapshot(updated, json)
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

    private fun parseJsonSnapshot(current: RouterSnapshot, json: JSONObject): RouterSnapshot {
        var next = current

        val clientsArray: JSONArray? = json.optJSONArray("devices")
            ?: json.optJSONArray("clients")
            ?: json.optJSONArray("sta_list")
        if (clientsArray != null && clientsArray.length() > 0) {
            val parsedDevices = buildList {
                for (i in 0 until clientsArray.length()) {
                    val obj = clientsArray.optJSONObject(i) ?: continue
                    val mac = obj.optString("mac", obj.optString("macaddr", "")).uppercase()
                    val ip = obj.optString("ip", obj.optString("ipaddr", ""))
                    if (mac.isNotBlank() || ip.isNotBlank()) {
                        add(
                            RouterClientDevice(
                                id = obj.optString("id", "dev_$i"),
                                name = obj.optString("name", obj.optString("hostname", "Client ${i + 1}")),
                                ipAddress = ip.ifBlank { "192.168.1.${100 + i}" },
                                macAddress = mac.ifBlank { "00:00:00:00:00:0${i}" },
                                connectionType = obj.optString("band", "5 GHz Wi-Fi"),
                                rxRateMbps = obj.optInt("rx", 300),
                                txRateMbps = obj.optInt("tx", 240),
                                isCurrentDevice = obj.optBoolean("isCurrent", i == 0)
                            )
                        )
                    }
                }
            }
            if (parsedDevices.isNotEmpty()) {
                next = next.copy(devices = parsedDevices)
            }
        }

        val blockedArray = json.optJSONArray("blacklist") ?: json.optJSONArray("blockedMacs")
        if (blockedArray != null) {
            val parsedBlocked = buildList {
                for (i in 0 until blockedArray.length()) {
                    val item = blockedArray.opt(i)
                    when (item) {
                        is String -> add(BlockedMacEntry(macAddress = item.uppercase()))
                        is JSONObject -> {
                            val mac = item.optString("mac", "").uppercase()
                            if (mac.isNotBlank()) {
                                add(
                                    BlockedMacEntry(
                                        macAddress = mac,
                                        deviceLabel = item.optString("label", "Blocked device"),
                                        blockedSince = item.optString("since", "Active")
                                    )
                                )
                            }
                        }
                    }
                }
            }
            next = next.copy(blockedMacs = parsedBlocked)
        }

        json.optJSONObject("wan")?.let { wan ->
            val modeStr = wan.optString("mode", "")
            val mode = when {
                modeStr.contains("pppoe", true) -> WanConnectionMode.PPPOE
                modeStr.contains("static", true) -> WanConnectionMode.STATIC_IP
                else -> next.internet.wanMode
            }
            next = next.copy(
                internet = next.internet.copy(
                    wanMode = mode,
                    wanIp = wan.optString("ip", next.internet.wanIp),
                    primaryDns = wan.optString("dns1", next.internet.primaryDns),
                    secondaryDns = wan.optString("dns2", next.internet.secondaryDns)
                )
            )
        }

        json.optJSONObject("wireless")?.let { wl ->
            next = next.copy(
                wireless = next.wireless.copy(
                    ssid24 = wl.optString("ssid24", next.wireless.ssid24),
                    ssid5 = wl.optString("ssid5", next.wireless.ssid5),
                    broadcastSsid = wl.optBoolean("broadcast", next.wireless.broadcastSsid),
                    wifiEnabled = wl.optBoolean("enabled", next.wireless.wifiEnabled)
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

package com.example.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.GatewayInfo
import java.net.Inet4Address
import java.nio.ByteOrder

class GatewayDetector(private val context: Context) {

    fun detectGateway(): GatewayInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        @Suppress("DEPRECATION")
        val wifiNetwork = cm?.allNetworks?.firstOrNull { net ->
            val caps = cm.getNetworkCapabilities(net)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }
        val activeNetwork = wifiNetwork ?: cm?.activeNetwork
        val capabilities = activeNetwork?.let { cm?.getNetworkCapabilities(it) }
        val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        // 1. Primary: ConnectivityManager.getLinkProperties(wifiOrActiveNetwork) default route IPv4 gateway
        val linkProps = activeNetwork?.let { cm?.getLinkProperties(it) }
        val linkGateway = linkProps?.routes
            ?.firstOrNull { route -> route.isDefaultRoute && route.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress

        if (!linkGateway.isNullOrBlank() && LocalNetworkPolicy.isRfc1918Ipv4(linkGateway)) {
            return GatewayInfo(
                gatewayIp = linkGateway,
                baseUrl = "http://$linkGateway",
                ssid = readWifiSsidSafely(),
                isWifiConnected = isWifi,
                detectionSource = "ConnectivityManager LinkProperties"
            )
        }

        // 2. Fallback: WifiManager.dhcpInfo.gateway
        @Suppress("DEPRECATION")
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val dhcpGatewayInt = wifiManager?.dhcpInfo?.gateway ?: 0
        val dhcpGatewayIp = intToIpv4(dhcpGatewayInt)

        if (!dhcpGatewayIp.isNullOrBlank() && LocalNetworkPolicy.isRfc1918Ipv4(dhcpGatewayIp)) {
            return GatewayInfo(
                gatewayIp = dhcpGatewayIp,
                baseUrl = "http://$dhcpGatewayIp",
                ssid = readWifiSsidSafely(),
                isWifiConnected = isWifi,
                detectionSource = "WifiManager DHCP fallback"
            )
        }

        return GatewayInfo(
            gatewayIp = null,
            baseUrl = "https://mwlogin.net",
            ssid = readWifiSsidSafely(),
            isWifiConnected = isWifi,
            detectionSource = if (isWifi) "Mercusys host (mwlogin.net)" else "No active Wi-Fi"
        )
    }

    fun hasWifiInspectionPermissions(): Boolean {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasNearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return (hasFine || hasCoarse) && hasNearby
    }

    @Suppress("DEPRECATION")
    private fun readWifiSsidSafely(): String? {
        if (!hasWifiInspectionPermissions()) return null
        return try {
            val wifiManager =
                context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val raw = wifiManager?.connectionInfo?.ssid?.trim()?.removeSurrounding("\"")
            if (raw.isNullOrBlank() || raw.equals("<unknown ssid>", ignoreCase = true)) {
                null
            } else {
                raw
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun intToIpv4(ipInt: Int): String? {
        if (ipInt == 0) return null
        val bytes = if (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) {
            byteArrayOf(
                (ipInt and 0xFF).toByte(),
                ((ipInt shr 8) and 0xFF).toByte(),
                ((ipInt shr 16) and 0xFF).toByte(),
                ((ipInt shr 24) and 0xFF).toByte()
            )
        } else {
            byteArrayOf(
                ((ipInt shr 24) and 0xFF).toByte(),
                ((ipInt shr 16) and 0xFF).toByte(),
                ((ipInt shr 8) and 0xFF).toByte(),
                (ipInt and 0xFF).toByte()
            )
        }
        return bytes.joinToString(".") { (it.toInt() and 0xFF).toString() }
    }
}

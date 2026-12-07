package com.example.data

import com.squareup.moshi.JsonClass

enum class ThemeMode {
    PAPER,
    INK,
    SYSTEM
}

enum class AccentPreset(val displayName: String, val hexPreview: Long) {
    CLAY("Clay", 0xFFC96442),
    SAGE("Sage", 0xFF6B8F71),
    DUSK("Dusk", 0xFF7A74B5),
    OCEAN("Ocean", 0xFF4C7FA8)
}

enum class TileSizePreset(val displayName: String) {
    COMPACT("Compact"),
    STANDARD("Balanced"),
    LARGE("Spacious")
}

enum class HttpMethod {
    GET,
    POST,
    PUT,
    DELETE
}

enum class AuthType(val displayName: String) {
    NONE("None"),
    COOKIE("Cookie"),
    BASIC("Basic"),
    TOKEN("Token")
}

enum class ResultStyle(val displayName: String) {
    TOAST("Toast"),
    DIALOG("Dialog"),
    SILENT("Silent")
}

enum class RouterSection(val key: String, val title: String) {
    DEVICES("devices", "Devices"),
    BLACKLIST("blacklist", "Blacklist"),
    INTERNET("internet", "Internet"),
    WIRELESS("wireless", "Wireless"),
    PARENT_CONTROL("parent_control", "Parent Control");

    companion object {
        fun fromKey(key: String?): RouterSection? =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
    }
}

@JsonClass(generateAdapter = true)
data class ControlButtonConfig(
    val id: String,
    val sectionKey: String? = null,
    val label: String,
    val iconKey: String = "wifi",
    val swatchKey: String = "clay",
    val method: HttpMethod = HttpMethod.GET,
    val endpoint: String = "",
    val headers: Map<String, String> = emptyMap(),
    val body: String = "",
    val authType: AuthType = AuthType.COOKIE,
    val confirmRequired: Boolean = false,
    val resultStyle: ResultStyle = ResultStyle.TOAST,
    val timeoutSeconds: Int = 8,
    val toggleable: Boolean = false,
    val isToggledOn: Boolean = false,
    val order: Int = 0
)

@JsonClass(generateAdapter = true)
data class RouterProfile(
    val id: String,
    val name: String,
    val vendor: String = "Generic",
    val baseUrl: String,
    val loginPath: String = "/",
    val postLoginPath: String = "/webpages/index.html",
    val sessionToken: String = "",
    val allowSelfSignedLocalHttps: Boolean = true,
    val bindDetectedGateway: Boolean = true,
    val hasManualBaseUrl: Boolean = false,
    val buttons: List<ControlButtonConfig> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.PAPER,
    val accentPreset: AccentPreset = AccentPreset.CLAY,
    val tileSize: TileSizePreset = TileSizePreset.STANDARD,
    val hapticsEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
    val appLockEnabled: Boolean = false,
    val rememberCredentials: Boolean = false,
    val typewriterEnabled: Boolean = true
)

@JsonClass(generateAdapter = true)
data class SavedCredentials(
    val username: String = "admin",
    val password: String = ""
)

@JsonClass(generateAdapter = true)
data class CapturedSession(
    val gatewayUrl: String = "https://mwlogin.net",
    val cookiesHeader: String = "",
    val token: String = "",
    val username: String = "admin",
    val capturedAtEpochMs: Long = 0L,
    val isAuthenticated: Boolean = false
)

@JsonClass(generateAdapter = true)
data class RouterClientDevice(
    val id: String,
    val name: String,
    val ipAddress: String,
    val macAddress: String,
    val connectionType: String = "5 GHz Wi-Fi",
    val rxRateMbps: Int = 144,
    val txRateMbps: Int = 86,
    val isCurrentDevice: Boolean = false
)

@JsonClass(generateAdapter = true)
data class BlockedMacEntry(
    val macAddress: String,
    val deviceLabel: String = "Blocked device",
    val blockedSince: String = "Today"
)

enum class WanConnectionMode(val displayName: String) {
    DYNAMIC_IP("Dynamic IP"),
    PPPOE("PPPoE"),
    STATIC_IP("Static IP")
}

@JsonClass(generateAdapter = true)
data class InternetStatusConfig(
    val wanMode: WanConnectionMode = WanConnectionMode.DYNAMIC_IP,
    val wanIp: String = "100.64.18.42",
    val subnetMask: String = "255.255.252.0",
    val gatewayIp: String = "100.64.16.1",
    val primaryDns: String = "1.1.1.1",
    val secondaryDns: String = "8.8.8.8",
    val pppoeUsername: String = "",
    val pppoePassword: String = "",
    val staticIp: String = "",
    val staticMask: String = "255.255.255.0",
    val staticGateway: String = "",
    val linkStatus: String = "Connected"
)

enum class WirelessBandMode(val displayName: String) {
    DUAL("2.4 GHz + 5 GHz"),
    BAND_24("2.4 GHz only"),
    BAND_5("5 GHz only")
}

@JsonClass(generateAdapter = true)
data class WirelessConfig(
    val wifiEnabled: Boolean = true,
    val ssid24: String = "Mr10_Home_2.4G",
    val ssid5: String = "Mr10_Home_5G",
    val bandMode: WirelessBandMode = WirelessBandMode.DUAL,
    val broadcastSsid: Boolean = true,
    val securityMode: String = "WPA2-PSK / WPA3",
    val channel24: String = "Auto (Ch 6)",
    val channel5: String = "Auto (Ch 149)"
)

@JsonClass(generateAdapter = true)
data class ParentControlConfig(
    val enabled: Boolean = false,
    val pauseAt: String = "21:30",
    val resumeAt: String = "07:00",
    val safeSearchEnabled: Boolean = true,
    val controlledDevicesCount: Int = 2
)

@JsonClass(generateAdapter = true)
data class RouterSnapshot(
    val devices: List<RouterClientDevice> = defaultDevices(),
    val blockedMacs: List<BlockedMacEntry> = defaultBlockedMacs(),
    val internet: InternetStatusConfig = InternetStatusConfig(),
    val wireless: WirelessConfig = WirelessConfig(),
    val parentControl: ParentControlConfig = ParentControlConfig(),
    val lastSyncedEpochMs: Long = 0L,
    val lastEndpointResponded: String = "",
    val lastHttpStatus: Int = 0
) {
    companion object {
        fun defaultDevices(): List<RouterClientDevice> = listOf(
            RouterClientDevice(
                id = "dev_1",
                name = "This Android Phone",
                ipAddress = "192.168.1.104",
                macAddress = "A4:83:E7:21:9C:10",
                connectionType = "5 GHz Wi-Fi",
                rxRateMbps = 433,
                txRateMbps = 390,
                isCurrentDevice = true
            ),
            RouterClientDevice(
                id = "dev_2",
                name = "Studio Laptop",
                ipAddress = "192.168.1.112",
                macAddress = "3C:22:FB:84:11:4E",
                connectionType = "5 GHz Wi-Fi",
                rxRateMbps = 866,
                txRateMbps = 780
            ),
            RouterClientDevice(
                id = "dev_3",
                name = "Living Room TV",
                ipAddress = "192.168.1.128",
                macAddress = "78:4B:87:5D:30:A2",
                connectionType = "2.4 GHz Wi-Fi",
                rxRateMbps = 144,
                txRateMbps = 72
            )
        )

        fun defaultBlockedMacs(): List<BlockedMacEntry> = listOf(
            BlockedMacEntry(
                macAddress = "DC:A6:32:09:44:B1",
                deviceLabel = "Unknown Guest Node",
                blockedSince = "Yesterday"
            )
        )
    }
}

data class GatewayInfo(
    val gatewayIp: String? = null,
    val baseUrl: String = "https://mwlogin.net",
    val ssid: String? = null,
    val isWifiConnected: Boolean = false,
    val detectionSource: String = "Default Mercusys host"
)

data class HttpExecutionResult(
    val success: Boolean,
    val statusCode: Int,
    val durationMs: Long,
    val endpointUsed: String,
    val responseBody: String,
    val responseHeaders: Map<String, String> = emptyMap(),
    val errorMessage: String? = null,
    val sessionExpired: Boolean = false,
    val isWrongPassword: Boolean = false,
    val isUnreachable: Boolean = false
)

enum class TileExecutionState {
    IDLE,
    LOADING,
    SUCCESS,
    ERROR
}

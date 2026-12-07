package com.example.security

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.AppSettings
import com.example.data.CapturedSession
import com.example.data.RouterProfile
import com.example.data.RouterSnapshot
import com.example.data.SavedCredentials
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

interface CertificatePinStore {
    fun getPin(host: String): String?
    fun savePin(host: String, sha256Hex: String)
    fun getAllPins(): Map<String, String>
    fun clearPins()
}

class EncryptedRouterStore(private val context: Context) : CertificatePinStore {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val profileListType = Types.newParameterizedType(List::class.java, RouterProfile::class.java)
    private val pinMapType = Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
    private val profilesAdapter = moshi.adapter<List<RouterProfile>>(profileListType)
    private val pinsAdapter = moshi.adapter<Map<String, String>>(pinMapType)
    private val singleProfileAdapter = moshi.adapter(RouterProfile::class.java)
    private val settingsAdapter = moshi.adapter(AppSettings::class.java)
    private val sessionAdapter = moshi.adapter(CapturedSession::class.java)
    private val credentialsAdapter = moshi.adapter(SavedCredentials::class.java)
    private val snapshotAdapter = moshi.adapter(RouterSnapshot::class.java)

    private val prefs: SharedPreferences by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Fallback only if Keystore is unavailable in a test/emulated container
            context.getSharedPreferences(PREFS_FILE_FALLBACK, Context.MODE_PRIVATE)
        }
    }

    fun loadDefaultProfilesFromAssets(): List<RouterProfile> {
        return try {
            val raw = context.assets.open("default_profiles.json")
                .bufferedReader()
                .use { it.readText() }
            profilesAdapter.fromJson(raw).orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getProfiles(): List<RouterProfile> {
        val raw = prefs.getString(KEY_PROFILES, null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching { profilesAdapter.fromJson(raw) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                val migrated = migrateLegacyProfiles(parsed)
                if (migrated != parsed) {
                    saveProfiles(migrated)
                }
                return migrated
            }
        }
        val defaults = loadDefaultProfilesFromAssets()
        if (defaults.isNotEmpty()) {
            saveProfiles(defaults)
        }
        return defaults
    }

    private fun migrateLegacyProfiles(profiles: List<RouterProfile>): List<RouterProfile> {
        val migratedVersion = prefs.getInt(KEY_SCHEMA_VERSION, 0)
        if (migratedVersion >= CURRENT_SCHEMA_VERSION) return profiles
        val updated = profiles.map { profile ->
            val cleanedButtons = profile.buttons.map { btn ->
                btn.copy(
                    endpoint = btn.endpoint
                        .replace("?t=fd808fd1", "")
                        .replace("&t=fd808fd1", "")
                )
            }
            val cleanedToken = if (profile.sessionToken == "fd808fd1") "" else profile.sessionToken
            val cleanedPostLogin = profile.postLoginPath
                .replace("?t=fd808fd1", "")
                .replace("&t=fd808fd1", "")
            val fixedMercusysLoginPath = if (
                profile.id == "mercusys_mwlogin" &&
                profile.loginPath == "/webpages/login.html"
            ) {
                "/"
            } else {
                profile.loginPath
            }
            profile.copy(
                loginPath = fixedMercusysLoginPath,
                postLoginPath = cleanedPostLogin,
                sessionToken = cleanedToken,
                buttons = cleanedButtons
            )
        }
        prefs.edit().putInt(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION).apply()
        return updated
    }

    fun saveProfiles(profiles: List<RouterProfile>) {
        prefs.edit().putString(KEY_PROFILES, profilesAdapter.toJson(profiles)).apply()
    }

    fun exportProfilesJson(profiles: List<RouterProfile>): String {
        return profilesAdapter.indent("  ").toJson(profiles)
    }

    fun importProfilesJson(json: String): List<RouterProfile>? {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            if (trimmed.startsWith("[")) {
                val parsed = profilesAdapter.fromJson(trimmed)
                if (parsed != null && parsed.isNotEmpty()) parsed else null
            } else {
                val single = singleProfileAdapter.fromJson(trimmed)
                if (single != null) listOf(single) else null
            }
        }.getOrNull()
    }

    fun getActiveProfileId(): String {
        return prefs.getString(KEY_ACTIVE_PROFILE_ID, DEFAULT_PROFILE_ID) ?: DEFAULT_PROFILE_ID
    }

    fun setActiveProfileId(profileId: String) {
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, profileId).apply()
    }

    fun hasUserSelectedProfile(): Boolean {
        return prefs.getBoolean(KEY_USER_SELECTED_PROFILE, false)
    }

    fun setUserSelectedProfile(userSelected: Boolean) {
        prefs.edit().putBoolean(KEY_USER_SELECTED_PROFILE, userSelected).apply()
    }

    fun getLastAutoGatewayIp(): String? {
        return prefs.getString(KEY_LAST_AUTO_GATEWAY_IP, null)
    }

    fun setLastAutoGatewayIp(ip: String?) {
        if (ip.isNullOrBlank()) {
            prefs.edit().remove(KEY_LAST_AUTO_GATEWAY_IP).apply()
        } else {
            prefs.edit().putString(KEY_LAST_AUTO_GATEWAY_IP, ip).apply()
        }
    }

    fun getSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { settingsAdapter.fromJson(raw) }.getOrNull() ?: AppSettings()
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, settingsAdapter.toJson(settings)).apply()
        if (!settings.rememberCredentials) {
            clearSavedCredentials()
        }
    }

    fun getDetectedGatewayUrl(): String? {
        return prefs.getString(KEY_DETECTED_GATEWAY, null)
    }

    fun saveDetectedGatewayUrl(url: String) {
        prefs.edit().putString(KEY_DETECTED_GATEWAY, url).apply()
    }

    fun getCapturedSession(): CapturedSession {
        val raw = prefs.getString(KEY_SESSION, null) ?: return CapturedSession()
        val parsed = runCatching { sessionAdapter.fromJson(raw) }.getOrNull() ?: return CapturedSession()
        if (parsed.token == "fd808fd1") {
            val cleaned = parsed.copy(token = "", isAuthenticated = false)
            saveCapturedSession(cleaned)
            return cleaned
        }
        return parsed
    }

    fun saveCapturedSession(session: CapturedSession) {
        prefs.edit().putString(KEY_SESSION, sessionAdapter.toJson(session)).apply()
    }

    fun getSavedCredentials(): SavedCredentials {
        val raw = prefs.getString(KEY_CREDENTIALS, null) ?: return SavedCredentials()
        return runCatching { credentialsAdapter.fromJson(raw) }.getOrNull() ?: SavedCredentials()
    }

    fun saveCredentials(credentials: SavedCredentials) {
        prefs.edit().putString(KEY_CREDENTIALS, credentialsAdapter.toJson(credentials)).apply()
    }

    fun clearSavedCredentials() {
        prefs.edit().remove(KEY_CREDENTIALS).apply()
    }

    fun getSnapshot(): RouterSnapshot {
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return RouterSnapshot()
        return runCatching { snapshotAdapter.fromJson(raw) }.getOrNull() ?: RouterSnapshot()
    }

    fun saveSnapshot(snapshot: RouterSnapshot) {
        prefs.edit().putString(KEY_SNAPSHOT, snapshotAdapter.toJson(snapshot)).apply()
    }

    fun hasShownPermissionPrompt(): Boolean {
        return prefs.getBoolean(KEY_PERMISSION_PROMPTED, false)
    }

    fun setPermissionPrompted(shown: Boolean = true) {
        prefs.edit().putBoolean(KEY_PERMISSION_PROMPTED, shown).apply()
    }

    fun clearSessionOnly() {
        prefs.edit().remove(KEY_SESSION).apply()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    fun clearAllSessionAndData() {
        prefs.edit().clear().apply()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        val defaults = loadDefaultProfilesFromAssets()
        if (defaults.isNotEmpty()) {
            saveProfiles(defaults)
        }
    }

    override fun getPin(host: String): String? {
        return getAllPins()[host.trim().lowercase()]
    }

    override fun savePin(host: String, sha256Hex: String) {
        val current = getAllPins().toMutableMap()
        current[host.trim().lowercase()] = sha256Hex
        prefs.edit().putString(KEY_CERT_PINS, pinsAdapter.toJson(current)).apply()
    }

    override fun getAllPins(): Map<String, String> {
        val raw = prefs.getString(KEY_CERT_PINS, null) ?: return emptyMap()
        return runCatching { pinsAdapter.fromJson(raw) }.getOrNull().orEmpty()
    }

    override fun clearPins() {
        prefs.edit().remove(KEY_CERT_PINS).apply()
    }

    companion object {
        private const val PREFS_FILE = "mr10_wifi_encrypted_store"
        private const val PREFS_FILE_FALLBACK = "mr10_wifi_store_fallback"
        private const val KEY_PROFILES = "profiles_json"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_USER_SELECTED_PROFILE = "user_selected_profile"
        private const val KEY_LAST_AUTO_GATEWAY_IP = "last_auto_gateway_ip"
        private const val KEY_SCHEMA_VERSION = "schema_version"
        private const val CURRENT_SCHEMA_VERSION = 2
        private const val KEY_SETTINGS = "app_settings_json"
        private const val KEY_DETECTED_GATEWAY = "detected_gateway_url"
        private const val KEY_SESSION = "captured_session_json"
        private const val KEY_CREDENTIALS = "saved_credentials_json"
        private const val KEY_SNAPSHOT = "router_snapshot_json"
        private const val KEY_PERMISSION_PROMPTED = "permission_prompted"
        private const val KEY_CERT_PINS = "tofu_cert_pins_json"
        private const val DEFAULT_PROFILE_ID = "mercusys_mwlogin"
    }
}

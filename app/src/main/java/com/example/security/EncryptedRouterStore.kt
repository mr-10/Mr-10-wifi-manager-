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

class EncryptedRouterStore(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val profileListType = Types.newParameterizedType(List::class.java, RouterProfile::class.java)
    private val profilesAdapter = moshi.adapter<List<RouterProfile>>(profileListType)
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
            if (!parsed.isNullOrEmpty()) return parsed
        }
        val defaults = loadDefaultProfilesFromAssets()
        if (defaults.isNotEmpty()) {
            saveProfiles(defaults)
        }
        return defaults
    }

    fun saveProfiles(profiles: List<RouterProfile>) {
        prefs.edit().putString(KEY_PROFILES, profilesAdapter.toJson(profiles)).apply()
    }

    fun exportProfilesJson(profiles: List<RouterProfile>): String {
        return profilesAdapter.indent("  ").toJson(profiles)
    }

    fun importProfilesJson(json: String): List<RouterProfile>? {
        return runCatching {
            val parsed = profilesAdapter.fromJson(json)
            if (parsed != null && parsed.isNotEmpty()) parsed else null
        }.getOrNull()
    }

    fun getActiveProfileId(): String {
        return prefs.getString(KEY_ACTIVE_PROFILE_ID, DEFAULT_PROFILE_ID) ?: DEFAULT_PROFILE_ID
    }

    fun setActiveProfileId(profileId: String) {
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, profileId).apply()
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
        return runCatching { sessionAdapter.fromJson(raw) }.getOrNull() ?: CapturedSession()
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

    companion object {
        private const val PREFS_FILE = "mr10_wifi_encrypted_store"
        private const val PREFS_FILE_FALLBACK = "mr10_wifi_store_fallback"
        private const val KEY_PROFILES = "profiles_json"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_SETTINGS = "app_settings_json"
        private const val KEY_DETECTED_GATEWAY = "detected_gateway_url"
        private const val KEY_SESSION = "captured_session_json"
        private const val KEY_CREDENTIALS = "saved_credentials_json"
        private const val KEY_SNAPSHOT = "router_snapshot_json"
        private const val KEY_PERMISSION_PROMPTED = "permission_prompted"
        private const val DEFAULT_PROFILE_ID = "mercusys_mwlogin"
    }
}

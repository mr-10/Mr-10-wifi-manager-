package com.example.ui

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccentPreset
import com.example.data.AppSettings
import com.example.data.BlockedMacEntry
import com.example.data.CapturedSession
import com.example.data.ControlButtonConfig
import com.example.data.GatewayInfo
import com.example.data.HttpExecutionResult
import com.example.data.HttpMethod
import com.example.data.InternetStatusConfig
import com.example.data.ParentControlConfig
import com.example.data.ResultStyle
import com.example.data.RouterClientDevice
import com.example.data.RouterProfile
import com.example.data.RouterSection
import com.example.data.RouterSnapshot
import com.example.data.SavedCredentials
import com.example.data.ThemeMode
import com.example.data.TileExecutionState
import com.example.data.TileSizePreset
import com.example.data.WirelessConfig
import com.example.network.GatewayDetector
import com.example.network.LocalNetworkPolicy
import com.example.network.RouterDataParser
import com.example.network.RouterHttpClient
import com.example.network.TofuLocalTrustManager
import com.example.security.EncryptedRouterStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.cert.X509Certificate
import java.util.UUID

enum class ConnectionHealth {
    CONNECTED,
    LOCAL_PREVIEW,
    UNREACHABLE,
    WIFI_DISCONNECTED,
    SESSION_EXPIRED
}

data class RouterUiState(
    val isSplashVisible: Boolean = true,
    val isBiometricLocked: Boolean = false,
    val showPermissionDialog: Boolean = false,
    val hasWifiPermission: Boolean = false,
    val gatewayInfo: GatewayInfo = GatewayInfo(),
    val profiles: List<RouterProfile> = emptyList(),
    val activeProfileId: String = "mercusys_mwlogin",
    val settings: AppSettings = AppSettings(),
    val session: CapturedSession = CapturedSession(),
    val savedCredentials: SavedCredentials = SavedCredentials(),
    val snapshot: RouterSnapshot = RouterSnapshot(),
    val activeSection: RouterSection = RouterSection.DEVICES,
    val connectionHealth: ConnectionHealth = ConnectionHealth.LOCAL_PREVIEW,
    val isSyncing: Boolean = false,
    val isLoggingIn: Boolean = false,
    val loginError: String? = null,
    val loginErrorIsUnreachable: Boolean = false,
    val tileStates: Map<String, TileExecutionState> = emptyMap(),
    val tileStillWorkingIds: Set<String> = emptySet(),
    val lastHttpResult: HttpExecutionResult? = null,
    val resultDialogContent: Pair<String, HttpExecutionResult>? = null,
    val snackbarMessage: String? = null,
    val undoButtonsBackup: List<ControlButtonConfig>? = null,
    val controlsPulseNonce: Int = 0,
    val pinnedCertCount: Int = 0
) {
    val activeProfile: RouterProfile
        get() = profiles.firstOrNull { it.id == activeProfileId }
            ?: profiles.firstOrNull()
            ?: RouterProfile(
                id = "mercusys_mwlogin",
                name = "Mercusys (mwlogin.net)",
                vendor = "Mercusys",
                baseUrl = "https://mwlogin.net",
                loginPath = "/",
                postLoginPath = "/webpages/index.html"
            )

    val subnetMismatchWarning: String?
        get() {
            val gwIp = gatewayInfo.gatewayIp ?: return null
            return if (LocalNetworkPolicy.areOnDifferentSubnets(activeProfile.baseUrl, gwIp)) {
                "Subnet mismatch: ${activeProfile.name} points to ${activeProfile.baseUrl}, which is on a different subnet from your detected Wi-Fi gateway ($gwIp)."
            } else {
                null
            }
        }
}

class RouterViewModel(application: Application) : AndroidViewModel(application) {

    private val store = EncryptedRouterStore(application.applicationContext)
    private val gatewayDetector = GatewayDetector(application.applicationContext)
    private val httpClient = RouterHttpClient(pinStore = store)

    private val _uiState = MutableStateFlow(RouterUiState())
    val uiState: StateFlow<RouterUiState> = _uiState.asStateFlow()

    private val stillWorkingJobs = mutableMapOf<String, Job>()
    private var inMemoryCredentials: SavedCredentials? = null

    init {
        loadInitialState()
    }

    private fun loadInitialState() {
        val settings = store.getSettings()
        val profiles = store.getProfiles()
        val session = store.getCapturedSession()
        val savedCreds = if (settings.rememberCredentials) store.getSavedCredentials() else SavedCredentials()
        inMemoryCredentials = savedCreds.takeIf { it.password.isNotBlank() }
        val snapshot = store.getSnapshot()
        val hasPerm = gatewayDetector.hasWifiInspectionPermissions()
        val detected = gatewayDetector.detectGateway()

        if (detected.gatewayIp != null) {
            store.saveDetectedGatewayUrl(detected.baseUrl)
        }

        val activeId = resolveAutoSelectedProfileId(
            profiles = profiles,
            currentId = store.getActiveProfileId(),
            gatewayInfo = detected
        )

        _uiState.update {
            it.copy(
                isBiometricLocked = settings.appLockEnabled,
                showPermissionDialog = !hasPerm,
                hasWifiPermission = hasPerm,
                gatewayInfo = detected,
                profiles = profiles,
                activeProfileId = activeId,
                settings = settings,
                session = session,
                savedCredentials = savedCreds,
                snapshot = snapshot,
                pinnedCertCount = store.getAllPins().size,
                connectionHealth = when {
                    !detected.isWifiConnected && detected.gatewayIp == null -> ConnectionHealth.LOCAL_PREVIEW
                    session.isAuthenticated -> ConnectionHealth.CONNECTED
                    else -> ConnectionHealth.LOCAL_PREVIEW
                }
            )
        }
    }

    private fun resolveAutoSelectedProfileId(
        profiles: List<RouterProfile>,
        currentId: String,
        gatewayInfo: GatewayInfo
    ): String {
        val currentProfile = profiles.firstOrNull { it.id == currentId } ?: profiles.firstOrNull()
        val gwIp = gatewayInfo.gatewayIp
        val lastAutoIp = store.getLastAutoGatewayIp()
        val gatewayChanged = !gwIp.isNullOrBlank() && gwIp != lastAutoIp
        val firstRunOrAuto = !store.hasUserSelectedProfile()
        val currentHasSubnetMismatch = currentProfile != null &&
            LocalNetworkPolicy.areOnDifferentSubnets(currentProfile.baseUrl, gwIp)

        val shouldAutoMatch = (firstRunOrAuto || gatewayChanged || (currentHasSubnetMismatch && currentProfile?.hasManualBaseUrl == false)) &&
            (currentProfile?.hasManualBaseUrl != true)

        val resolvedId = if (shouldAutoMatch) {
            val matched = LocalNetworkPolicy.findBestMatchingProfileId(profiles, gatewayInfo) ?: currentId
            if (matched != currentId) {
                store.setActiveProfileId(matched)
            }
            if (!gwIp.isNullOrBlank()) {
                store.setLastAutoGatewayIp(gwIp)
            }
            matched
        } else {
            if (!gwIp.isNullOrBlank() && lastAutoIp == null) {
                store.setLastAutoGatewayIp(gwIp)
            }
            currentId
        }
        return resolvedId
    }

    private fun activeCredentials(): SavedCredentials {
        val state = _uiState.value
        val inMem = inMemoryCredentials
        if (inMem != null && inMem.password.isNotBlank()) return inMem
        if (state.savedCredentials.password.isNotBlank()) return state.savedCredentials
        val stored = store.getSavedCredentials()
        if (stored.password.isNotBlank()) return stored
        return SavedCredentials(username = state.session.username.ifBlank { "admin" }, password = "")
    }

    private fun detectedGatewayBaseUrl(): String? {
        return _uiState.value.gatewayInfo.gatewayIp?.let { "http://$it" }
            ?: store.getDetectedGatewayUrl()
    }

    fun dismissSplash() {
        _uiState.update { it.copy(isSplashVisible = false) }
    }

    fun unlockBiometric() {
        _uiState.update { it.copy(isBiometricLocked = false) }
    }

    fun lockForBiometricIfEnabled() {
        if (_uiState.value.settings.appLockEnabled) {
            _uiState.update { it.copy(isBiometricLocked = true) }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        store.setPermissionPrompted(true)
        val hasPerm = granted || gatewayDetector.hasWifiInspectionPermissions()
        val detected = gatewayDetector.detectGateway()
        if (detected.gatewayIp != null) {
            store.saveDetectedGatewayUrl(detected.baseUrl)
        }
        val nextProfileId = resolveAutoSelectedProfileId(
            profiles = _uiState.value.profiles,
            currentId = _uiState.value.activeProfileId,
            gatewayInfo = detected
        )
        _uiState.update {
            val nextProfile = it.profiles.firstOrNull { p -> p.id == nextProfileId } ?: it.activeProfile
            it.copy(
                showPermissionDialog = false,
                hasWifiPermission = hasPerm,
                gatewayInfo = detected,
                activeProfileId = nextProfileId,
                snackbarMessage = when {
                    !hasPerm -> "Wi-Fi permission not granted — tap Allow anytime to inspect Wi-Fi"
                    detected.gatewayIp != null -> "Detected gateway ${detected.gatewayIp} · ${nextProfile.name}"
                    else -> "Using ${nextProfile.baseUrl}"
                }
            )
        }
    }

    fun requestPermissionPrompt() {
        _uiState.update { it.copy(showPermissionDialog = true) }
    }

    fun dismissPermissionDialog() {
        _uiState.update { it.copy(showPermissionDialog = false) }
    }

    fun hasPromptedPermissionsBefore(): Boolean = store.hasShownPermissionPrompt()

    fun refreshPermissionsOnResume() {
        val hasPerm = gatewayDetector.hasWifiInspectionPermissions()
        val detected = gatewayDetector.detectGateway()
        if (detected.gatewayIp != null) {
            store.saveDetectedGatewayUrl(detected.baseUrl)
        }
        val nextProfileId = resolveAutoSelectedProfileId(
            profiles = _uiState.value.profiles,
            currentId = _uiState.value.activeProfileId,
            gatewayInfo = detected
        )
        _uiState.update {
            it.copy(
                hasWifiPermission = hasPerm,
                gatewayInfo = detected,
                activeProfileId = nextProfileId,
                showPermissionDialog = if (hasPerm) false else it.showPermissionDialog
            )
        }
    }

    fun redetectGateway() {
        val hasPerm = gatewayDetector.hasWifiInspectionPermissions()
        val detected = gatewayDetector.detectGateway()
        if (detected.gatewayIp != null) {
            store.saveDetectedGatewayUrl(detected.baseUrl)
        }
        val nextProfileId = resolveAutoSelectedProfileId(
            profiles = _uiState.value.profiles,
            currentId = _uiState.value.activeProfileId,
            gatewayInfo = detected
        )
        _uiState.update {
            val nextProfile = it.profiles.firstOrNull { p -> p.id == nextProfileId } ?: it.activeProfile
            it.copy(
                gatewayInfo = detected,
                hasWifiPermission = hasPerm,
                activeProfileId = nextProfileId,
                showPermissionDialog = !hasPerm,
                snackbarMessage = when {
                    !hasPerm -> "Allow Wi-Fi permission to detect your router gateway"
                    detected.gatewayIp != null -> "Gateway detected: ${detected.gatewayIp} · ${nextProfile.name}"
                    else -> "No local DHCP gateway found; using ${nextProfile.baseUrl}"
                }
            )
        }
    }

    fun getEffectiveBaseUrl(): String {
        val state = _uiState.value
        val profile = state.activeProfile
        return LocalNetworkPolicy.resolveEffectiveBaseUrl(
            profileBaseUrl = profile.baseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl(),
            bindDetectedGateway = profile.bindDetectedGateway,
            hasManualBaseUrl = profile.hasManualBaseUrl
        )
    }

    fun getLoginPortalUrl(): String {
        val profile = _uiState.value.activeProfile
        return LocalNetworkPolicy.resolveEndpointUrl(
            rawEndpoint = profile.loginPath.ifBlank { "/" },
            profileBaseUrl = profile.baseUrl,
            detectedGatewayBaseUrl = detectedGatewayBaseUrl(),
            bindDetectedGateway = profile.bindDetectedGateway,
            sessionToken = "",
            hasManualBaseUrl = profile.hasManualBaseUrl
        )
    }

    fun captureWebViewSession(url: String?, username: String = "admin", password: String = "") {
        val targetUrl = url ?: getEffectiveBaseUrl()
        val cookies = runCatching { CookieManager.getInstance().getCookie(targetUrl).orEmpty() }.getOrDefault("")
        val parsedToken = RouterDataParser.extractTokenFromUrlOrBody(url, null).orEmpty()
        val cleanUser = username.ifBlank { "admin" }
        if (password.isNotBlank()) {
            inMemoryCredentials = SavedCredentials(username = cleanUser, password = password)
        }

        val updatedSession = CapturedSession(
            gatewayUrl = getEffectiveBaseUrl(),
            cookiesHeader = cookies,
            token = parsedToken,
            username = cleanUser,
            capturedAtEpochMs = System.currentTimeMillis(),
            isAuthenticated = true
        )
        store.saveCapturedSession(updatedSession)

        if (_uiState.value.settings.rememberCredentials && password.isNotBlank()) {
            val creds = SavedCredentials(username = cleanUser, password = password)
            store.saveCredentials(creds)
            _uiState.update { it.copy(savedCredentials = creds) }
        }

        _uiState.update {
            it.copy(
                session = updatedSession,
                isLoggingIn = false,
                loginError = null,
                loginErrorIsUnreachable = false,
                connectionHealth = ConnectionHealth.CONNECTED,
                controlsPulseNonce = it.controlsPulseNonce + 1,
                snackbarMessage = if (parsedToken.isNotBlank()) {
                    "Session captured (token t=$parsedToken)"
                } else {
                    "Session cookies captured"
                }
            )
        }
    }

    fun attemptNativeLogin(username: String, password: String) {
        viewModelScope.launch {
            val cleanUser = username.ifBlank { "admin" }
            val creds = SavedCredentials(username = cleanUser, password = password)
            if (password.isNotBlank()) {
                inMemoryCredentials = creds
            }

            // Always clear expired session token and cookies BEFORE logging in
            store.clearSessionOnly()
            _uiState.update {
                it.copy(
                    isLoggingIn = true,
                    loginError = null,
                    loginErrorIsUnreachable = false,
                    session = CapturedSession(gatewayUrl = getEffectiveBaseUrl(), username = cleanUser)
                )
            }

            val profile = _uiState.value.activeProfile
            val detected = detectedGatewayBaseUrl()

            var outcome = httpClient.performLoginAndVerify(
                profile = profile,
                detectedGatewayBaseUrl = detected,
                credentials = creds
            )

            // If verification/login hit 401/403 (stale gate) and wasn't a clear wrong-password, clear & retry once
            if (!outcome.success && !outcome.isWrongPassword && outcome.executionResult.sessionExpired) {
                store.clearSessionOnly()
                outcome = httpClient.performLoginAndVerify(
                    profile = profile,
                    detectedGatewayBaseUrl = detected,
                    credentials = creds
                )
            }

            if (outcome.success && outcome.session != null) {
                val newSession = outcome.session
                store.saveCapturedSession(newSession)

                if (_uiState.value.settings.rememberCredentials) {
                    store.saveCredentials(creds)
                    _uiState.update { it.copy(savedCredentials = creds) }
                }

                val mergedSnapshot = RouterDataParser.mergeResponseIntoSnapshot(
                    _uiState.value.snapshot,
                    outcome.executionResult.endpointUsed,
                    outcome.executionResult.statusCode,
                    outcome.executionResult.responseBody
                )
                store.saveSnapshot(mergedSnapshot)

                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = null,
                        loginErrorIsUnreachable = false,
                        session = newSession,
                        snapshot = mergedSnapshot,
                        pinnedCertCount = store.getAllPins().size,
                        connectionHealth = ConnectionHealth.CONNECTED,
                        controlsPulseNonce = it.controlsPulseNonce + 1,
                        snackbarMessage = "Connected to ${profile.name}"
                    )
                }
            } else {
                val res = outcome.executionResult
                val isAuthFailure = outcome.isWrongPassword || res.isWrongPassword || res.sessionExpired ||
                    res.statusCode == 401 || res.statusCode == 403
                val errorText = when {
                    outcome.isWrongPassword || res.isWrongPassword ->
                        "Wrong password — check the router admin password."
                    isAuthFailure ->
                        res.errorMessage ?: "Session expired or authentication required (HTTP ${res.statusCode.takeIf { it > 0 } ?: 403})."
                    else ->
                        res.errorMessage ?: "Could not reach ${getEffectiveBaseUrl()}"
                }
                _uiState.update {
                    it.copy(
                        isLoggingIn = false,
                        loginError = errorText,
                        loginErrorIsUnreachable = res.isUnreachable && !isAuthFailure,
                        connectionHealth = if (res.isUnreachable && !isAuthFailure) {
                            ConnectionHealth.UNREACHABLE
                        } else {
                            ConnectionHealth.SESSION_EXPIRED
                        }
                    )
                }
            }
        }
    }

    /**
     * Executes an authenticated router request. If the router answers HTTP 401/403
     * (or returns a login gate), clears the expired token/cookies, performs silent re-login
     * using Keystore / session credentials + verification request, and retries.
     * If the retry also returns 403, re-logs in once more before surfacing the auth error.
     */
    private suspend fun executeWithAutoRelogin(
        action: suspend (session: CapturedSession, creds: SavedCredentials) -> HttpExecutionResult
    ): HttpExecutionResult {
        val creds = activeCredentials()
        var result = action(_uiState.value.session, creds)
        if (result.success || !result.sessionExpired || result.isWrongPassword) {
            return result
        }

        // Can't silently re-login if user has no password stored anywhere for basic/form auth
        val maxReloginAttempts = 2
        for (attempt in 1..maxReloginAttempts) {
            store.clearSessionOnly()
            val clearedSession = _uiState.value.session.copy(
                token = "",
                cookiesHeader = "",
                isAuthenticated = false
            )
            _uiState.update { it.copy(session = clearedSession) }

            val loginOutcome = httpClient.performLoginAndVerify(
                profile = _uiState.value.activeProfile,
                detectedGatewayBaseUrl = detectedGatewayBaseUrl(),
                credentials = creds
            )

            if (!loginOutcome.success || loginOutcome.session == null) {
                if (loginOutcome.isWrongPassword) {
                    return loginOutcome.executionResult.copy(
                        success = false,
                        isWrongPassword = true,
                        sessionExpired = true,
                        isUnreachable = false,
                        errorMessage = "Wrong password — check the router admin password."
                    )
                }
                return loginOutcome.executionResult
            }

            store.saveCapturedSession(loginOutcome.session)
            _uiState.update { it.copy(session = loginOutcome.session) }

            result = action(loginOutcome.session, creds)
            if (result.success || !result.sessionExpired || result.isWrongPassword) {
                return result
            }
        }

        return result
    }

    fun enterOfflinePreviewSession() {
        val session = CapturedSession(
            gatewayUrl = getEffectiveBaseUrl(),
            cookiesHeader = _uiState.value.session.cookiesHeader,
            token = "",
            username = _uiState.value.savedCredentials.username.ifBlank { "admin" },
            capturedAtEpochMs = System.currentTimeMillis(),
            isAuthenticated = true
        )
        store.saveCapturedSession(session)
        _uiState.update {
            it.copy(
                session = session,
                loginError = null,
                loginErrorIsUnreachable = false,
                connectionHealth = ConnectionHealth.LOCAL_PREVIEW,
                controlsPulseNonce = it.controlsPulseNonce + 1,
                snackbarMessage = "Ready in local control mode"
            )
        }
    }

    fun signOutSession() {
        store.clearSessionOnly()
        _uiState.update {
            it.copy(
                session = CapturedSession(gatewayUrl = getEffectiveBaseUrl()),
                connectionHealth = ConnectionHealth.SESSION_EXPIRED,
                loginError = null,
                loginErrorIsUnreachable = false
            )
        }
    }

    fun selectSection(section: RouterSection) {
        _uiState.update { it.copy(activeSection = section) }
    }

    fun syncActiveSection() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            val state = _uiState.value
            val matchingBtn = state.activeProfile.buttons.firstOrNull {
                RouterSection.fromKey(it.sectionKey) == state.activeSection
            } ?: state.activeProfile.buttons.firstOrNull()

            if (matchingBtn != null) {
                val result = executeWithAutoRelogin { session, creds ->
                    httpClient.executeButton(
                        button = matchingBtn,
                        profile = _uiState.value.activeProfile,
                        detectedGatewayBaseUrl = detectedGatewayBaseUrl(),
                        session = session,
                        credentials = creds
                    )
                }
                if (result.success) {
                    val updatedSnapshot = RouterDataParser.mergeResponseIntoSnapshot(
                        _uiState.value.snapshot,
                        result.endpointUsed,
                        result.statusCode,
                        result.responseBody
                    )
                    store.saveSnapshot(updatedSnapshot)
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            snapshot = updatedSnapshot,
                            lastHttpResult = result,
                            connectionHealth = ConnectionHealth.CONNECTED,
                            snackbarMessage = "Synced ${state.activeSection.title} (${result.durationMs}ms)"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            lastHttpResult = result,
                            connectionHealth = when {
                                result.isWrongPassword || result.sessionExpired -> ConnectionHealth.SESSION_EXPIRED
                                result.isUnreachable -> ConnectionHealth.UNREACHABLE
                                else -> it.connectionHealth
                            },
                            snackbarMessage = result.errorMessage ?: "Sync failed"
                        )
                    }
                }
            } else {
                _uiState.update { it.copy(isSyncing = false) }
            }
        }
    }

    fun executeControlButton(button: ControlButtonConfig) {
        viewModelScope.launch {
            stillWorkingJobs[button.id]?.cancel()
            _uiState.update {
                it.copy(
                    tileStates = it.tileStates + (button.id to TileExecutionState.LOADING),
                    tileStillWorkingIds = it.tileStillWorkingIds - button.id
                )
            }

            // Show "Still working…" if request takes > 3s
            stillWorkingJobs[button.id] = viewModelScope.launch {
                delay(3000L)
                _uiState.update {
                    it.copy(tileStillWorkingIds = it.tileStillWorkingIds + button.id)
                }
            }

            val state = _uiState.value
            val nextToggle = if (button.toggleable) !button.isToggledOn else button.isToggledOn
            val effectiveButton = if (button.toggleable && button.sectionKey == RouterSection.WIRELESS.key) {
                button.copy(body = """{"band":"${state.snapshot.wireless.bandMode.name}","broadcast":${state.snapshot.wireless.broadcastSsid},"enabled":$nextToggle}""")
            } else if (button.toggleable && button.sectionKey == RouterSection.PARENT_CONTROL.key) {
                button.copy(body = """{"enabled":$nextToggle,"pauseAt":"${state.snapshot.parentControl.pauseAt}","resumeAt":"${state.snapshot.parentControl.resumeAt}","safeSearch":${state.snapshot.parentControl.safeSearchEnabled}}""")
            } else {
                button
            }

            val result = executeWithAutoRelogin { session, creds ->
                httpClient.executeButton(
                    button = effectiveButton,
                    profile = _uiState.value.activeProfile,
                    detectedGatewayBaseUrl = detectedGatewayBaseUrl(),
                    session = session,
                    credentials = creds
                )
            }

            stillWorkingJobs[button.id]?.cancel()

            // Navigate section if mapped
            RouterSection.fromKey(button.sectionKey)?.let { mapped ->
                _uiState.update { it.copy(activeSection = mapped) }
            }

            if (result.success) {
                if (button.toggleable) {
                    updateButtonToggleState(button.id, nextToggle)
                }
                var merged = RouterDataParser.mergeResponseIntoSnapshot(
                    _uiState.value.snapshot,
                    result.endpointUsed,
                    result.statusCode,
                    result.responseBody
                )
                if (button.toggleable && button.sectionKey == RouterSection.WIRELESS.key) {
                    merged = merged.copy(wireless = merged.wireless.copy(wifiEnabled = nextToggle))
                } else if (button.toggleable && button.sectionKey == RouterSection.PARENT_CONTROL.key) {
                    merged = merged.copy(parentControl = merged.parentControl.copy(enabled = nextToggle))
                }
                store.saveSnapshot(merged)

                _uiState.update {
                    it.copy(
                        snapshot = merged,
                        lastHttpResult = result,
                        connectionHealth = ConnectionHealth.CONNECTED,
                        tileStates = it.tileStates + (button.id to TileExecutionState.SUCCESS),
                        tileStillWorkingIds = it.tileStillWorkingIds - button.id,
                        resultDialogContent = if (button.resultStyle == ResultStyle.DIALOG) {
                            button.label to result
                        } else {
                            it.resultDialogContent
                        },
                        snackbarMessage = if (button.resultStyle == ResultStyle.TOAST) {
                            "${button.label}: HTTP ${result.statusCode} (${result.durationMs}ms)"
                        } else {
                            it.snackbarMessage
                        }
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        lastHttpResult = result,
                        connectionHealth = when {
                            result.isWrongPassword || result.sessionExpired -> ConnectionHealth.SESSION_EXPIRED
                            result.isUnreachable -> ConnectionHealth.UNREACHABLE
                            else -> it.connectionHealth
                        },
                        tileStates = it.tileStates + (button.id to TileExecutionState.ERROR),
                        tileStillWorkingIds = it.tileStillWorkingIds - button.id,
                        resultDialogContent = if (button.resultStyle == ResultStyle.DIALOG) {
                            button.label to result
                        } else {
                            it.resultDialogContent
                        },
                        snackbarMessage = if (button.resultStyle != ResultStyle.SILENT) {
                            result.errorMessage ?: "${button.label} failed"
                        } else {
                            it.snackbarMessage
                        }
                    )
                }
            }

            // Reset tile visual tint back to IDLE after feedback window
            delay(950L)
            _uiState.update {
                if (it.tileStates[button.id] == TileExecutionState.SUCCESS ||
                    it.tileStates[button.id] == TileExecutionState.ERROR
                ) {
                    it.copy(tileStates = it.tileStates + (button.id to TileExecutionState.IDLE))
                } else {
                    it
                }
            }
        }
    }

    suspend fun testButtonDirect(button: ControlButtonConfig): HttpExecutionResult {
        return executeWithAutoRelogin { session, creds ->
            httpClient.executeButton(
                button = button,
                profile = _uiState.value.activeProfile,
                detectedGatewayBaseUrl = detectedGatewayBaseUrl(),
                session = session,
                credentials = creds
            )
        }
    }

    private fun updateButtonToggleState(buttonId: String, toggledOn: Boolean) {
        val currentProfile = _uiState.value.activeProfile
        val updatedButtons = currentProfile.buttons.map {
            if (it.id == buttonId) it.copy(isToggledOn = toggledOn) else it
        }
        updateActiveProfile(currentProfile.copy(buttons = updatedButtons))
    }

    // Native Router Section Actions (execute via OkHttp & synchronize local state)
    fun blockDevice(device: RouterClientDevice) {
        viewModelScope.launch {
            val normalizedMac = RouterDataParser.normalizeMacAddress(device.macAddress)
            val blacklistBtn = _uiState.value.activeProfile.buttons
                .firstOrNull { it.sectionKey == RouterSection.BLACKLIST.key }
                ?: ControlButtonConfig(
                    id = "blk_action",
                    label = "Blacklist",
                    method = HttpMethod.POST,
                    endpoint = "${getEffectiveBaseUrl()}/webpages/index.html#accessControl"
                )
            val reqBtn = blacklistBtn.copy(
                method = HttpMethod.POST,
                body = """{"action":"block","mac":"$normalizedMac","name":"${device.name}"}"""
            )
            val result = testButtonDirect(reqBtn)

            val currentSnap = _uiState.value.snapshot
            val alreadyBlocked = currentSnap.blockedMacs.any { it.macAddress.equals(normalizedMac, true) }
            val nextBlocked = if (alreadyBlocked) {
                currentSnap.blockedMacs
            } else {
                currentSnap.blockedMacs + BlockedMacEntry(
                    macAddress = normalizedMac,
                    deviceLabel = device.name,
                    blockedSince = "Just now"
                )
            }
            val nextDevices = currentSnap.devices.filterNot { it.id == device.id }
            val nextSnap = currentSnap.copy(devices = nextDevices, blockedMacs = nextBlocked)
            store.saveSnapshot(nextSnap)

            _uiState.update {
                it.copy(
                    snapshot = nextSnap,
                    lastHttpResult = result,
                    snackbarMessage = if (result.success) {
                        "Blocked ${device.name} ($normalizedMac)"
                    } else {
                        "Queued block for $normalizedMac (${result.errorMessage ?: "offline"})"
                    }
                )
            }
        }
    }

    fun addBlockedMac(macRaw: String, label: String) {
        val normalized = RouterDataParser.normalizeMacAddress(macRaw)
        if (!RouterDataParser.isValidMacAddress(normalized)) {
            _uiState.update { it.copy(snackbarMessage = "Enter a valid MAC (e.g. AA:BB:CC:11:22:33)") }
            return
        }
        viewModelScope.launch {
            val blacklistBtn = _uiState.value.activeProfile.buttons
                .firstOrNull { it.sectionKey == RouterSection.BLACKLIST.key }
            val endpoint = blacklistBtn?.endpoint
                ?: "${getEffectiveBaseUrl()}/webpages/index.html#accessControl"
            val result = testButtonDirect(
                ControlButtonConfig(
                    id = "add_mac",
                    label = "Add MAC",
                    method = HttpMethod.POST,
                    endpoint = endpoint,
                    body = """{"action":"add_mac","mac":"$normalized","label":"$label"}"""
                )
            )
            val snap = _uiState.value.snapshot
            val updatedList = (snap.blockedMacs.filterNot { it.macAddress.equals(normalized, true) }) +
                BlockedMacEntry(
                    macAddress = normalized,
                    deviceLabel = label.ifBlank { "Manual entry" },
                    blockedSince = "Just now"
                )
            val nextSnap = snap.copy(blockedMacs = updatedList)
            store.saveSnapshot(nextSnap)
            _uiState.update {
                it.copy(
                    snapshot = nextSnap,
                    lastHttpResult = result,
                    snackbarMessage = if (result.success) {
                        "Added $normalized to Blacklist"
                    } else {
                        "Saved $normalized locally (${result.errorMessage ?: "offline"})"
                    }
                )
            }
        }
    }

    fun allowBlockedMac(entry: BlockedMacEntry) {
        viewModelScope.launch {
            val blacklistBtn = _uiState.value.activeProfile.buttons
                .firstOrNull { it.sectionKey == RouterSection.BLACKLIST.key }
            val endpoint = blacklistBtn?.endpoint
                ?: "${getEffectiveBaseUrl()}/webpages/index.html#accessControl"
            val result = testButtonDirect(
                ControlButtonConfig(
                    id = "allow_mac",
                    label = "Allow MAC",
                    method = HttpMethod.POST,
                    endpoint = endpoint,
                    body = """{"action":"allow","mac":"${entry.macAddress}"}"""
                )
            )
            val snap = _uiState.value.snapshot
            val nextSnap = snap.copy(
                blockedMacs = snap.blockedMacs.filterNot { it.macAddress.equals(entry.macAddress, true) }
            )
            store.saveSnapshot(nextSnap)
            _uiState.update {
                it.copy(
                    snapshot = nextSnap,
                    lastHttpResult = result,
                    snackbarMessage = if (result.success) {
                        "Allowed ${entry.macAddress}"
                    } else {
                        "Removed ${entry.macAddress} locally (${result.errorMessage ?: "offline"})"
                    }
                )
            }
        }
    }

    fun saveInternetConfig(config: InternetStatusConfig) {
        viewModelScope.launch {
            val internetBtn = _uiState.value.activeProfile.buttons
                .firstOrNull { it.sectionKey == RouterSection.INTERNET.key }
            val endpoint = internetBtn?.endpoint
                ?: "${getEffectiveBaseUrl()}/webpages/index.html#internetBasic"
            val result = testButtonDirect(
                ControlButtonConfig(
                    id = "save_wan",
                    label = "Save Internet",
                    method = HttpMethod.POST,
                    endpoint = endpoint,
                    body = """{"mode":"${config.wanMode.name}","dns1":"${config.primaryDns}","dns2":"${config.secondaryDns}","pppoeUser":"${config.pppoeUsername}"}"""
                )
            )
            val nextSnap = _uiState.value.snapshot.copy(internet = config)
            store.saveSnapshot(nextSnap)
            _uiState.update {
                it.copy(
                    snapshot = nextSnap,
                    lastHttpResult = result,
                    snackbarMessage = if (result.success) "ISP settings applied" else "Saved ISP profile locally (${result.errorMessage ?: "router unreachable"})"
                )
            }
        }
    }

    fun saveWirelessConfig(config: WirelessConfig) {
        viewModelScope.launch {
            val wirelessBtn = _uiState.value.activeProfile.buttons
                .firstOrNull { it.sectionKey == RouterSection.WIRELESS.key }
            val endpoint = wirelessBtn?.endpoint
                ?: "${getEffectiveBaseUrl()}/webpages/index.html#wirelessBasic"
            val result = testButtonDirect(
                ControlButtonConfig(
                    id = "save_wl",
                    label = "Save Wireless",
                    method = HttpMethod.POST,
                    endpoint = endpoint,
                    body = """{"enabled":${config.wifiEnabled},"ssid24":"${config.ssid24}","ssid5":"${config.ssid5}","band":"${config.bandMode.name}","broadcast":${config.broadcastSsid}}"""
                )
            )
            val nextSnap = _uiState.value.snapshot.copy(wireless = config)
            store.saveSnapshot(nextSnap)
            wirelessBtn?.let { updateButtonToggleState(it.id, config.wifiEnabled) }
            _uiState.update {
                it.copy(
                    snapshot = nextSnap,
                    lastHttpResult = result,
                    snackbarMessage = if (result.success) "Wireless settings updated" else "Wireless settings saved (${result.errorMessage ?: "router unreachable"})"
                )
            }
        }
    }

    fun saveParentControlConfig(config: ParentControlConfig) {
        viewModelScope.launch {
            val pcBtn = _uiState.value.activeProfile.buttons
                .firstOrNull { it.sectionKey == RouterSection.PARENT_CONTROL.key }
            val endpoint = pcBtn?.endpoint
                ?: "${getEffectiveBaseUrl()}/webpages/index.html#parentalControls"
            val result = testButtonDirect(
                ControlButtonConfig(
                    id = "save_pc",
                    label = "Save Parent Control",
                    method = HttpMethod.POST,
                    endpoint = endpoint,
                    body = """{"enabled":${config.enabled},"pauseAt":"${config.pauseAt}","resumeAt":"${config.resumeAt}","safeSearch":${config.safeSearchEnabled}}"""
                )
            )
            val nextSnap = _uiState.value.snapshot.copy(parentControl = config)
            store.saveSnapshot(nextSnap)
            pcBtn?.let { updateButtonToggleState(it.id, config.enabled) }
            _uiState.update {
                it.copy(
                    snapshot = nextSnap,
                    lastHttpResult = result,
                    snackbarMessage = if (result.success) "Parent Control updated" else "Parent Control saved (${result.errorMessage ?: "router unreachable"})"
                )
            }
        }
    }

    // Control Button CRUD & Edit All
    fun saveControlButton(button: ControlButtonConfig) {
        val profile = _uiState.value.activeProfile
        val existingIndex = profile.buttons.indexOfFirst { it.id == button.id }
        val updatedButtons = if (existingIndex >= 0) {
            profile.buttons.toMutableList().apply { set(existingIndex, button) }
        } else {
            profile.buttons + button.copy(order = profile.buttons.size)
        }
        updateActiveProfile(profile.copy(buttons = updatedButtons))
        _uiState.update { it.copy(snackbarMessage = "Saved \"${button.label}\"") }
    }

    fun deleteControlButton(buttonId: String) {
        val profile = _uiState.value.activeProfile
        val removed = profile.buttons.firstOrNull { it.id == buttonId }
        val updatedButtons = profile.buttons
            .filterNot { it.id == buttonId }
            .mapIndexed { idx, btn -> btn.copy(order = idx) }
        updateActiveProfile(profile.copy(buttons = updatedButtons))
        _uiState.update {
            it.copy(snackbarMessage = removed?.let { b -> "Deleted \"${b.label}\"" } ?: "Button deleted")
        }
    }

    fun applyBulkEdit(
        updatedButtons: List<ControlButtonConfig>,
        message: String
    ) {
        val profile = _uiState.value.activeProfile
        val backup = profile.buttons.toList()
        val normalized = updatedButtons.mapIndexed { idx, b -> b.copy(order = idx) }
        updateActiveProfile(profile.copy(buttons = normalized))
        _uiState.update {
            it.copy(
                undoButtonsBackup = backup,
                snackbarMessage = message
            )
        }
    }

    fun undoBulkEdit() {
        val backup = _uiState.value.undoButtonsBackup ?: return
        val profile = _uiState.value.activeProfile
        updateActiveProfile(profile.copy(buttons = backup))
        _uiState.update {
            it.copy(
                undoButtonsBackup = null,
                snackbarMessage = "Changes undone"
            )
        }
    }

    fun clearUndoBackup() {
        _uiState.update { it.copy(undoButtonsBackup = null) }
    }

    // Profiles & Settings
    fun selectProfile(profileId: String) {
        store.setActiveProfileId(profileId)
        store.setUserSelectedProfile(true)
        var profiles = _uiState.value.profiles
        if (profileId == "mercusys_mwlogin") {
            profiles = profiles.map { p ->
                if (p.id == "mercusys_mwlogin" && !p.hasManualBaseUrl) {
                    p.copy(
                        baseUrl = "https://mwlogin.net",
                        loginPath = if (p.loginPath == "/webpages/login.html") "/" else p.loginPath
                    )
                } else {
                    p
                }
            }
            store.saveProfiles(profiles)
        }
        _uiState.update {
            it.copy(
                profiles = profiles,
                activeProfileId = profileId,
                loginError = null,
                loginErrorIsUnreachable = false,
                snackbarMessage = "Active router: ${profiles.firstOrNull { p -> p.id == profileId }?.name ?: profileId}"
            )
        }
    }

    fun saveConnectionPaths(baseUrlRaw: String, loginPathRaw: String, postLoginPathRaw: String) {
        val profile = _uiState.value.activeProfile
        val normalizedBase = LocalNetworkPolicy.normalizeBaseUrl(baseUrlRaw)
        if (normalizedBase.isBlank() || !LocalNetworkPolicy.isUrlAllowedForRouterTraffic(normalizedBase)) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Enter a valid local URL (localhost, mwlogin.net, 192.168.x.x, 10.x.x.x, or 172.16-31.x.x)"
                )
            }
            return
        }

        val cleanLoginPath = loginPathRaw.trim().ifBlank { "/" }
        val cleanPostPath = postLoginPathRaw.trim().ifBlank { "/" }
        val isDefaultMercusysHost = profile.id == "mercusys_mwlogin" &&
            normalizedBase.equals("https://mwlogin.net", ignoreCase = true)

        val updated = profile.copy(
            baseUrl = normalizedBase,
            loginPath = cleanLoginPath,
            postLoginPath = cleanPostPath,
            hasManualBaseUrl = !isDefaultMercusysHost
        )
        updateActiveProfile(updated)
        _uiState.update {
            it.copy(
                loginError = null,
                loginErrorIsUnreachable = false,
                snackbarMessage = "Saved connection target: $normalizedBase"
            )
        }
    }

    fun useDetectedGatewayAsProfileUrl() {
        val detected = _uiState.value.gatewayInfo.baseUrl
        val profile = _uiState.value.activeProfile
        updateActiveProfile(
            profile.copy(
                baseUrl = detected,
                hasManualBaseUrl = true
            )
        )
        _uiState.update {
            it.copy(snackbarMessage = "Profile Base URL set to $detected")
        }
    }

    fun updateActiveProfile(updated: RouterProfile) {
        val nextList = _uiState.value.profiles.map {
            if (it.id == updated.id) updated else it
        }
        store.saveProfiles(nextList)
        _uiState.update { it.copy(profiles = nextList) }
    }

    fun addProfile(name: String, baseUrl: String, vendor: String) {
        val normalizedUrl = LocalNetworkPolicy.normalizeBaseUrl(baseUrl).ifBlank { "http://192.168.1.1" }
        if (!LocalNetworkPolicy.isUrlAllowedForRouterTraffic(normalizedUrl)) {
            _uiState.update {
                it.copy(snackbarMessage = "Profile URL must be localhost, mwlogin.net, or a local RFC1918 IP")
            }
            return
        }
        val cleanVendor = vendor.ifBlank { "Custom" }
        val defaultLogin = if (cleanVendor.contains("TP-Link", ignoreCase = true)) "/webpages/login.html" else "/"
        val newProfile = RouterProfile(
            id = "profile_${UUID.randomUUID().toString().take(8)}",
            name = name.ifBlank { "Custom Router" },
            vendor = cleanVendor,
            baseUrl = normalizedUrl,
            loginPath = defaultLogin,
            postLoginPath = "/webpages/index.html",
            sessionToken = "",
            allowSelfSignedLocalHttps = true,
            bindDetectedGateway = true,
            hasManualBaseUrl = !normalizedUrl.equals("https://mwlogin.net", ignoreCase = true),
            buttons = _uiState.value.activeProfile.buttons.mapIndexed { idx, b ->
                b.copy(id = "btn_${UUID.randomUUID().toString().take(6)}_$idx")
            }
        )
        val nextList = _uiState.value.profiles + newProfile
        store.saveProfiles(nextList)
        store.setActiveProfileId(newProfile.id)
        store.setUserSelectedProfile(true)
        _uiState.update {
            it.copy(
                profiles = nextList,
                activeProfileId = newProfile.id,
                snackbarMessage = "Added ${newProfile.name}"
            )
        }
    }

    fun duplicateActiveProfile() {
        val active = _uiState.value.activeProfile
        val copy = active.copy(
            id = "profile_${UUID.randomUUID().toString().take(8)}",
            name = "${active.name} Copy",
            buttons = active.buttons.mapIndexed { idx, b ->
                b.copy(id = "btn_${UUID.randomUUID().toString().take(6)}_$idx")
            }
        )
        val nextList = _uiState.value.profiles + copy
        store.saveProfiles(nextList)
        store.setActiveProfileId(copy.id)
        store.setUserSelectedProfile(true)
        _uiState.update {
            it.copy(
                profiles = nextList,
                activeProfileId = copy.id,
                snackbarMessage = "Duplicated as ${copy.name}"
            )
        }
    }

    fun exportProfilesJson(): String {
        return store.exportProfilesJson(_uiState.value.profiles)
    }

    fun importProfilesJson(rawJson: String): Boolean {
        val imported = store.importProfilesJson(rawJson) ?: return false
        val existingById = _uiState.value.profiles.associateBy { it.id }.toMutableMap()
        imported.forEach { existingById[it.id] = it }
        val merged = existingById.values.toList()
        store.saveProfiles(merged)
        val firstId = imported.first().id
        store.setActiveProfileId(firstId)
        store.setUserSelectedProfile(true)
        _uiState.update {
            it.copy(
                profiles = merged,
                activeProfileId = firstId,
                snackbarMessage = "Imported ${imported.size} router profile(s)"
            )
        }
        return true
    }

    fun resetButtonsToDefaults() {
        val defaults = store.loadDefaultProfilesFromAssets()
        val mercusysDefault = defaults.firstOrNull { it.id == "mercusys_mwlogin" }
            ?: defaults.firstOrNull()
            ?: return
        val current = _uiState.value.activeProfile
        updateActiveProfile(current.copy(buttons = mercusysDefault.buttons))
        _uiState.update { it.copy(snackbarMessage = "Buttons reset to Mercusys defaults") }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_uiState.value.settings)
        store.saveSettings(next)
        if (next.rememberCredentials) {
            val activeCreds = inMemoryCredentials ?: _uiState.value.savedCredentials
            if (activeCreds.password.isNotBlank() || activeCreds.username.isNotBlank()) {
                store.saveCredentials(activeCreds)
                _uiState.update { it.copy(settings = next, savedCredentials = activeCreds) }
                return
            }
        } else {
            _uiState.update { it.copy(settings = next, savedCredentials = SavedCredentials()) }
            return
        }
        _uiState.update { it.copy(settings = next) }
    }

    fun togglePaperInkTheme() {
        updateSettings { current ->
            val nextMode = if (current.themeMode == ThemeMode.INK) ThemeMode.PAPER else ThemeMode.INK
            current.copy(themeMode = nextMode)
        }
    }

    fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun setAccentPreset(preset: AccentPreset) = updateSettings { it.copy(accentPreset = preset) }
    fun setTileSize(size: TileSizePreset) = updateSettings { it.copy(tileSize = size) }

    fun clearPinnedCertificates() {
        store.clearPins()
        _uiState.update {
            it.copy(
                pinnedCertCount = 0,
                snackbarMessage = "Pinned router certificates cleared"
            )
        }
    }

    fun verifyLocalWebViewCert(host: String, cert: X509Certificate?): Boolean {
        if (!LocalNetworkPolicy.isLocalRouterHost(host)) return false
        if (cert == null) return true
        return runCatching {
            TofuLocalTrustManager(host = host, pinStore = store)
                .checkServerTrusted(arrayOf(cert), "RSA")
            _uiState.update { it.copy(pinnedCertCount = store.getAllPins().size) }
            true
        }.getOrDefault(false)
    }

    fun clearAllSessionAndData() {
        inMemoryCredentials = null
        store.clearAllSessionAndData()
        loadInitialState()
        _uiState.update {
            it.copy(
                session = CapturedSession(),
                savedCredentials = SavedCredentials(),
                pinnedCertCount = 0,
                loginError = null,
                loginErrorIsUnreachable = false,
                snackbarMessage = "Session and encrypted data cleared"
            )
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun dismissResultDialog() {
        _uiState.update { it.copy(resultDialogContent = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}

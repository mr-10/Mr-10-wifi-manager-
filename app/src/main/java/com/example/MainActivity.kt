package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.ControlButtonConfig
import com.example.security.BiometricLockHelper
import com.example.ui.RouterViewModel
import com.example.ui.components.Mr10BrandMark
import com.example.ui.components.PermissionPromptDialog
import com.example.ui.screens.LoginCaptureScreen
import com.example.ui.screens.RouterDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.sheets.ControlPanelSheet
import com.example.ui.sheets.EditAllSheet
import com.example.ui.sheets.EditButtonSheet
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Mr10WifiTheme
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import kotlinx.coroutines.delay

const val ROUTE_LOGIN = "login"
const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_SETTINGS = "settings"

private sealed interface ActiveSheet {
    data object None : ActiveSheet
    data object ControlPanel : ActiveSheet
    data class EditButton(val button: ControlButtonConfig?, val returnToControlPanel: Boolean) : ActiveSheet
    data class EditAll(val returnToControlPanel: Boolean) : ActiveSheet
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: RouterViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val reduceMotion = Motion.shouldReduceMotion(context, uiState.settings.reduceMotion)

            Mr10WifiTheme(
                themeMode = uiState.settings.themeMode,
                accentPreset = uiState.settings.accentPreset,
                reduceMotion = reduceMotion
            ) {
                Mr10WifiRoot(
                    activity = this,
                    viewModel = viewModel,
                    reduceMotion = reduceMotion
                )
            }
        }
    }
}

@Composable
private fun Mr10WifiRoot(
    activity: FragmentActivity,
    viewModel: RouterViewModel,
    reduceMotion: Boolean
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Track background transitions to re-lock when Biometric App lock is ON
    var wentToBackground by remember { mutableStateOf(false) }
    var suppressNextBackgroundLock by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!activity.isChangingConfigurations && !suppressNextBackgroundLock) {
                        wentToBackground = true
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (wentToBackground) {
                        wentToBackground = false
                        viewModel.lockForBiometricIfEnabled()
                    }
                    suppressNextBackgroundLock = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var biometricErrorMessage by remember { mutableStateOf<String?>(null) }
    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            biometricErrorMessage = null
            viewModel.unlockBiometric()
        } else {
            biometricErrorMessage = "Device authentication canceled. Tap Unlock to try again."
        }
    }

    val triggerBiometricOrPinPrompt = remember(activity) {
        {
            biometricErrorMessage = null
            BiometricLockHelper.promptUnlock(
                activity = activity,
                onSuccess = {
                    biometricErrorMessage = null
                    viewModel.unlockBiometric()
                },
                onCancelOrError = { msg ->
                    biometricErrorMessage = msg
                },
                onNeedDeviceCredentialFallback = {
                    val intent = BiometricLockHelper.createConfirmDeviceCredentialIntent(activity)
                    if (intent != null) {
                        suppressNextBackgroundLock = true
                        deviceCredentialLauncher.launch(intent)
                    } else {
                        biometricErrorMessage = "No biometrics or device PIN configured. Set a screen lock in Android Settings."
                    }
                }
            )
        }
    }

    Crossfade(
        targetState = uiState.isSplashVisible,
        animationSpec = tween(
            durationMillis = if (reduceMotion) Motion.Dur.reducedFade else Motion.Dur.base,
            easing = Motion.Ease.inOut
        ),
        label = "splash_crossfade"
    ) { showSplash ->
        if (showSplash) {
            SplashScreen(onFinished = { viewModel.dismissSplash() })
        } else if (uiState.isBiometricLocked) {
            BiometricLockScreen(
                errorMessage = biometricErrorMessage,
                hasDeviceSecurity = BiometricLockHelper.canAuthenticate(activity),
                onUnlockAttempt = triggerBiometricOrPinPrompt,
                onOpenSecuritySettings = {
                    suppressNextBackgroundLock = true
                    activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                }
            )
        } else {
            val navController = rememberNavController()
            var activeSheet by remember { mutableStateOf<ActiveSheet>(ActiveSheet.None) }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val anyGranted = results.values.any { it }
                viewModel.onPermissionResult(anyGranted)
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsOnResume()
            }

            // Handle snackbar messages including 6s Undo for EditAll
            LaunchedEffect(uiState.snackbarMessage, uiState.undoButtonsBackup, activeSheet) {
                val msg = uiState.snackbarMessage ?: return@LaunchedEffect
                if (activeSheet == ActiveSheet.ControlPanel) {
                    // Displayed inline inside ControlPanelSheet so it isn't covered by the ModalBottomSheet window
                    return@LaunchedEffect
                }
                val hasUndo = uiState.undoButtonsBackup != null
                if (hasUndo) {
                    val result = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Indefinite
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoBulkEdit()
                    }
                } else {
                    snackbarHostState.showSnackbar(
                        message = msg,
                        duration = SnackbarDuration.Short
                    )
                }
                viewModel.consumeSnackbar()
            }

            // Enforce 6s timeout for Undo snackbar
            LaunchedEffect(uiState.undoButtonsBackup) {
                if (uiState.undoButtonsBackup != null) {
                    delay(6000L)
                    snackbarHostState.currentSnackbarData?.dismiss()
                    viewModel.clearUndoBackup()
                }
            }

            // Navigate to dashboard automatically once authenticated
            LaunchedEffect(uiState.session.isAuthenticated) {
                if (uiState.session.isAuthenticated &&
                    navController.currentDestination?.route == ROUTE_LOGIN
                ) {
                    navController.navigate(ROUTE_DASHBOARD) {
                        popUpTo(ROUTE_LOGIN) { inclusive = true }
                    }
                }
            }

            val startDest = if (uiState.session.isAuthenticated) ROUTE_DASHBOARD else ROUTE_LOGIN

            NavHost(
                navController = navController,
                startDestination = startDest
            ) {
                composable(ROUTE_LOGIN) {
                    LoginCaptureScreen(
                        uiState = uiState,
                        effectiveBaseUrl = viewModel.getEffectiveBaseUrl(),
                        loginPortalUrl = viewModel.getLoginPortalUrl(),
                        onLoginClick = { u, p -> viewModel.attemptNativeLogin(u, p) },
                        onWebViewSessionCaptured = { url, u, p ->
                            viewModel.captureWebViewSession(url, u, p)
                        },
                        onVerifyLocalSslCert = { host, cert ->
                            viewModel.verifyLocalWebViewCert(host, cert)
                        },
                        onRedetectGateway = { viewModel.redetectGateway() },
                        onSwitchToMercusys = { viewModel.selectProfile("mercusys_mwlogin") },
                        onRequestWifiPermission = { viewModel.requestPermissionPrompt() },
                        onToggleRememberCredentials = { rememberCreds ->
                            viewModel.updateSettings { it.copy(rememberCredentials = rememberCreds) }
                        },
                        onContinueOfflinePreview = { viewModel.enterOfflinePreviewSession() },
                        onOpenSettings = {
                            navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                        },
                        onOpenWifiSettings = {
                            suppressNextBackgroundLock = true
                            activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                        }
                    )
                }

                composable(ROUTE_DASHBOARD) {
                    RouterDashboardScreen(
                        uiState = uiState,
                        effectiveBaseUrl = viewModel.getEffectiveBaseUrl(),
                        snackbarHostState = snackbarHostState,
                        onSelectSection = { viewModel.selectSection(it) },
                        onSync = { viewModel.syncActiveSection() },
                        onToggleTheme = { viewModel.togglePaperInkTheme() },
                        onOpenSettings = {
                            navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                        },
                        onOpenControls = { activeSheet = ActiveSheet.ControlPanel },
                        onGoToLogin = {
                            viewModel.signOutSession()
                            navController.navigate(ROUTE_LOGIN) {
                                popUpTo(ROUTE_DASHBOARD) { inclusive = true }
                            }
                        },
                        onRedetectGateway = { viewModel.redetectGateway() },
                        onSwitchToMercusys = { viewModel.selectProfile("mercusys_mwlogin") },
                        onRequestWifiPermission = { viewModel.requestPermissionPrompt() },
                        onBlockDevice = { viewModel.blockDevice(it) },
                        onAddMac = { mac, label -> viewModel.addBlockedMac(mac, label) },
                        onAllowMac = { viewModel.allowBlockedMac(it) },
                        onSaveInternet = { viewModel.saveInternetConfig(it) },
                        onSaveWireless = { viewModel.saveWirelessConfig(it) },
                        onSaveParentControl = { viewModel.saveParentControlConfig(it) },
                        onOpenWifiSettings = {
                            suppressNextBackgroundLock = true
                            activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                        }
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        uiState = uiState,
                        effectiveBaseUrl = viewModel.getEffectiveBaseUrl(),
                        snackbarHostState = snackbarHostState,
                        canUseBiometrics = BiometricLockHelper.canAuthenticate(activity),
                        onBack = { navController.popBackStack() },
                        onRedetectGateway = { viewModel.redetectGateway() },
                        onRequestWifiPermission = { viewModel.requestPermissionPrompt() },
                        onSaveConnectionPaths = { base, login, post ->
                            viewModel.saveConnectionPaths(base, login, post)
                        },
                        onUseDetectedGateway = { viewModel.useDetectedGatewayAsProfileUrl() },
                        onUpdateProfile = { viewModel.updateActiveProfile(it) },
                        onSelectProfile = { viewModel.selectProfile(it) },
                        onAddProfile = { n, u, v -> viewModel.addProfile(n, u, v) },
                        onDuplicateProfile = { viewModel.duplicateActiveProfile() },
                        onOpenEditAll = { activeSheet = ActiveSheet.EditAll(returnToControlPanel = false) },
                        onExportJson = { viewModel.exportProfilesJson() },
                        onImportJson = { viewModel.importProfilesJson(it) },
                        onNotifyMessage = { viewModel.showMessage(it) },
                        onResetButtons = { viewModel.resetButtonsToDefaults() },
                        onSetThemeMode = { viewModel.setThemeMode(it) },
                        onSetAccentPreset = { viewModel.setAccentPreset(it) },
                        onSetTileSize = { viewModel.setTileSize(it) },
                        onToggleHaptics = { enabled ->
                            viewModel.updateSettings { it.copy(hapticsEnabled = enabled) }
                        },
                        onToggleReduceMotion = { enabled ->
                            viewModel.updateSettings { it.copy(reduceMotion = enabled) }
                        },
                        onToggleAppLock = { enabled ->
                            viewModel.updateSettings { it.copy(appLockEnabled = enabled) }
                        },
                        onToggleRememberCredentials = { enabled ->
                            viewModel.updateSettings { it.copy(rememberCredentials = enabled) }
                        },
                        onClearPinnedCerts = { viewModel.clearPinnedCertificates() },
                        onClearAllData = {
                            viewModel.clearAllSessionAndData()
                            navController.navigate(ROUTE_LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    )
                }
            }

            if (uiState.showPermissionDialog) {
                val trackedPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(
                        Manifest.permission.NEARBY_WIFI_DEVICES,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )
                } else {
                    listOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                val isPermanentlyDenied = viewModel.hasPromptedPermissionsBefore() &&
                    !uiState.hasWifiPermission &&
                    trackedPermissions.none { perm ->
                        ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
                    }

                PermissionPromptDialog(
                    isPermanentlyDenied = isPermanentlyDenied,
                    onRequestPermissions = { permissions ->
                        suppressNextBackgroundLock = true
                        viewModel.dismissPermissionDialog()
                        permissionLauncher.launch(permissions)
                    },
                    onOpenAppSettings = {
                        suppressNextBackgroundLock = true
                        viewModel.dismissPermissionDialog()
                        activity.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", activity.packageName, null)
                            )
                        )
                    },
                    onDismiss = { viewModel.dismissPermissionDialog() }
                )
            }

            when (val sheet = activeSheet) {
                ActiveSheet.None -> Unit
                ActiveSheet.ControlPanel -> {
                    BackHandler { activeSheet = ActiveSheet.None }
                    ControlPanelSheet(
                        uiState = uiState,
                        effectiveBaseUrl = viewModel.getEffectiveBaseUrl(),
                        onDismiss = { activeSheet = ActiveSheet.None },
                        onDismissToast = { viewModel.consumeSnackbar() },
                        onSelectProfile = { viewModel.selectProfile(it) },
                        onExecuteButton = { btn ->
                            viewModel.executeControlButton(btn)
                        },
                        onEditButton = { btn ->
                            activeSheet = ActiveSheet.EditButton(button = btn, returnToControlPanel = true)
                        },
                        onAddButton = {
                            activeSheet = ActiveSheet.EditButton(button = null, returnToControlPanel = true)
                        },
                        onOpenEditAll = {
                            activeSheet = ActiveSheet.EditAll(returnToControlPanel = true)
                        },
                        onOpenSettings = {
                            activeSheet = ActiveSheet.None
                            navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                        }
                    )
                }
                is ActiveSheet.EditButton -> {
                    BackHandler {
                        activeSheet = if (sheet.returnToControlPanel) ActiveSheet.ControlPanel else ActiveSheet.None
                    }
                    EditButtonSheet(
                        initialButton = sheet.button,
                        onDismiss = {
                            activeSheet = if (sheet.returnToControlPanel) ActiveSheet.ControlPanel else ActiveSheet.None
                        },
                        onTestButton = { draft -> viewModel.testButtonDirect(draft) },
                        onSaveButton = { draft ->
                            viewModel.saveControlButton(draft)
                            activeSheet = if (sheet.returnToControlPanel) ActiveSheet.ControlPanel else ActiveSheet.None
                        },
                        onDeleteButton = { id ->
                            viewModel.deleteControlButton(id)
                            activeSheet = if (sheet.returnToControlPanel) ActiveSheet.ControlPanel else ActiveSheet.None
                        }
                    )
                }
                is ActiveSheet.EditAll -> {
                    BackHandler {
                        activeSheet = if (sheet.returnToControlPanel) ActiveSheet.ControlPanel else ActiveSheet.None
                    }
                    EditAllSheet(
                        buttons = uiState.activeProfile.buttons,
                        currentBaseUrl = viewModel.getEffectiveBaseUrl(),
                        onDismiss = {
                            activeSheet = if (sheet.returnToControlPanel) ActiveSheet.ControlPanel else ActiveSheet.None
                        },
                        onApplyBulk = { updated, msg ->
                            viewModel.applyBulkEdit(updated, msg)
                        }
                    )
                }
            }

            // Render ResultStyle.DIALOG above sheets so Local Gateway Status and custom DIALOG actions stay visible
            uiState.resultDialogContent?.let { (title, res) ->
                val colors = LocalMr10Colors.current
                AlertDialog(
                    onDismissRequest = { viewModel.dismissResultDialog() },
                    containerColor = colors.surface,
                    shape = RoundedCornerShape(Radii.tile),
                    title = { Text(title, style = Mr10Type.Title, color = colors.text) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text(
                                text = if (res.success) "HTTP ${res.statusCode} · ${res.durationMs}ms" else (res.errorMessage ?: "Request failed"),
                                style = Mr10Type.Section,
                                color = if (res.success) colors.success else colors.danger
                            )
                            Text(res.endpointUsed, style = Mr10Type.Code, color = colors.accent)
                            if (res.responseBody.isNotBlank()) {
                                Text(res.responseBody.take(1000), style = Mr10Type.Code, color = colors.textMuted)
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = { viewModel.dismissResultDialog() },
                            shape = RoundedCornerShape(Radii.pill),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                        ) {
                            Text("Close")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun BiometricLockScreen(
    errorMessage: String?,
    hasDeviceSecurity: Boolean,
    onUnlockAttempt: () -> Unit,
    onOpenSecuritySettings: () -> Unit
) {
    val colors = LocalMr10Colors.current
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    var autoPrompted by remember { mutableStateOf(false) }

    LaunchedEffect(isWindowFocused) {
        if (isWindowFocused && !autoPrompted) {
            autoPrompted = true
            onUnlockAttempt()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .padding(Spacing.xxl),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Surface(
                color = colors.accentSoft,
                shape = RoundedCornerShape(Radii.tile),
                border = BorderStroke(1.dp, colors.border)
            ) {
                Mr10BrandMark(
                    size = 48.dp,
                    modifier = Modifier.padding(Spacing.lg)
                )
            }
            Text(
                text = stringResource(R.string.lock_title),
                style = Mr10Type.Display,
                color = colors.text,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.lock_subtitle),
                style = Mr10Type.Body,
                color = colors.textMuted,
                textAlign = TextAlign.Center
            )
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = Mr10Type.Caption,
                    color = colors.danger,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(Spacing.sm))
            Button(
                onClick = onUnlockAttempt,
                shape = RoundedCornerShape(Radii.pill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("biometric_unlock_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(Spacing.sm))
                Text(stringResource(R.string.lock_unlock))
            }
            if (!hasDeviceSecurity) {
                OutlinedButton(
                    onClick = onOpenSecuritySettings,
                    shape = RoundedCornerShape(Radii.pill),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text("Set Device Lock in Settings", color = colors.text)
                }
            }
        }
    }
}

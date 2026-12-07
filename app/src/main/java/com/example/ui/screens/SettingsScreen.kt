package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccentPreset
import com.example.data.RouterProfile
import com.example.data.ThemeMode
import com.example.data.TileSizePreset
import com.example.ui.RouterUiState
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing

@Composable
fun SettingsScreen(
    uiState: RouterUiState,
    effectiveBaseUrl: String,
    snackbarHostState: SnackbarHostState,
    canUseBiometrics: Boolean,
    onBack: () -> Unit,
    onRedetectGateway: () -> Unit,
    onRequestWifiPermission: () -> Unit,
    onSaveConnectionPaths: (baseUrl: String, loginPath: String, postLoginPath: String) -> Unit,
    onUseDetectedGateway: () -> Unit,
    onUpdateProfile: (RouterProfile) -> Unit,
    onSelectProfile: (String) -> Unit,
    onAddProfile: (name: String, baseUrl: String, vendor: String) -> Unit,
    onDuplicateProfile: () -> Unit,
    onOpenEditAll: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean,
    onNotifyMessage: (String) -> Unit,
    onResetButtons: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccentPreset: (AccentPreset) -> Unit,
    onSetTileSize: (TileSizePreset) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleReduceMotion: (Boolean) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onToggleRememberCredentials: (Boolean) -> Unit,
    onClearPinnedCerts: () -> Unit,
    onClearAllData: () -> Unit
) {
    val colors = LocalMr10Colors.current
    val clipboard = LocalClipboardManager.current

    val profile = uiState.activeProfile
    var baseUrlDraft by remember(profile.id, profile.baseUrl) { mutableStateOf(profile.baseUrl) }
    var loginPathDraft by remember(profile.id, profile.loginPath) { mutableStateOf(profile.loginPath) }
    var postLoginPathDraft by remember(profile.id, profile.postLoginPath) { mutableStateOf(profile.postLoginPath) }

    var showAddProfileDialog by remember { mutableStateOf(false) }
    var showJsonDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.bg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Surface(
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = colors.text
                        )
                    }
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    Text(
                        text = stringResource(R.string.action_settings),
                        style = Mr10Type.Title,
                        color = colors.text
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                // 1. Connection
                SettingsGroupCard(title = "Connection Target") {
                    Text(
                        text = "Detected gateway: ${uiState.gatewayInfo.gatewayIp ?: "None"} · Effective target: $effectiveBaseUrl",
                        style = Mr10Type.Code,
                        color = colors.accent
                    )
                    if (profile.hasManualBaseUrl) {
                        Text(
                            text = "Using manual Profile Base URL (${profile.baseUrl}).",
                            style = Mr10Type.Caption,
                            color = colors.textMuted
                        )
                    }
                    uiState.subnetMismatchWarning?.let { warning ->
                        Surface(
                            color = colors.warningSoft,
                            shape = RoundedCornerShape(Radii.input),
                            border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = colors.warning,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(Spacing.xs))
                                    Text("Subnet mismatch", style = Mr10Type.Section, color = colors.text)
                                }
                                Text(warning, style = Mr10Type.Caption, color = colors.textMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                    if (uiState.activeProfileId != "mercusys_mwlogin" &&
                                        uiState.profiles.any { it.id == "mercusys_mwlogin" }
                                    ) {
                                        TextButton(onClick = { onSelectProfile("mercusys_mwlogin") }) {
                                            Text("Use Mercusys (mwlogin.net)", color = colors.accent)
                                        }
                                    }
                                    if (uiState.gatewayInfo.gatewayIp != null) {
                                        TextButton(onClick = onUseDetectedGateway) {
                                            Text("Use ${uiState.gatewayInfo.gatewayIp}", color = colors.accent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onRedetectGateway,
                        shape = RoundedCornerShape(Radii.pill),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Re-detect local gateway", color = colors.text)
                    }
                    if (!uiState.hasWifiPermission) {
                        OutlinedButton(
                            onClick = onRequestWifiPermission,
                            shape = RoundedCornerShape(Radii.pill),
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.6f))
                        ) {
                            Text("Grant Wi-Fi inspection permission", color = colors.accent)
                        }
                    }
                    OutlinedTextField(
                        value = baseUrlDraft,
                        onValueChange = { baseUrlDraft = it },
                        label = { Text("Profile Base URL / Gateway") },
                        textStyle = Mr10Type.Code,
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_base_url_input")
                    )
                    OutlinedTextField(
                        value = loginPathDraft,
                        onValueChange = { loginPathDraft = it },
                        label = { Text("Login Path") },
                        textStyle = Mr10Type.Code,
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_login_path_input")
                    )
                    OutlinedTextField(
                        value = postLoginPathDraft,
                        onValueChange = { postLoginPathDraft = it },
                        label = { Text("Post-login Path") },
                        textStyle = Mr10Type.Code,
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_post_login_path_input")
                    )
                    Button(
                        onClick = {
                            onSaveConnectionPaths(baseUrlDraft, loginPathDraft, postLoginPathDraft)
                        },
                        shape = RoundedCornerShape(Radii.pill),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.testTag("settings_save_connection_paths_button")
                    ) {
                        Text("Save Connection Paths")
                    }
                    SettingsSwitchRow(
                        title = "Self-signed local HTTPS",
                        subtitle = "Trust-on-first-use SHA-256 pinning for mwlogin.net & RFC1918 IPs",
                        checked = profile.allowSelfSignedLocalHttps,
                        onCheckedChange = {
                            onUpdateProfile(profile.copy(allowSelfSignedLocalHttps = it))
                        },
                        testTag = "settings_self_signed_https_switch"
                    )
                    SettingsSwitchRow(
                        title = "Bind detected gateway IP",
                        subtitle = if (profile.hasManualBaseUrl) {
                            "Manual Profile Base URL takes priority; switch back to https://mwlogin.net to auto-bind"
                        } else {
                            "Route mwlogin.net calls through detected DHCP gateway"
                        },
                        checked = profile.bindDetectedGateway,
                        onCheckedChange = {
                            onUpdateProfile(profile.copy(bindDetectedGateway = it))
                        },
                        testTag = "settings_bind_gateway_switch"
                    )
                }

                // 2. Router Profiles
                SettingsGroupCard(title = "Router") {
                    uiState.profiles.forEach { item ->
                        val active = item.id == uiState.activeProfileId
                        Surface(
                            onClick = { onSelectProfile(item.id) },
                            color = if (active) colors.accentSoft else colors.surfaceAlt,
                            shape = RoundedCornerShape(Radii.input),
                            border = BorderStroke(1.dp, if (active) colors.accent else colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_profile_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(Spacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(item.name, style = Mr10Type.Section, color = colors.text)
                                    Text("${item.baseUrl} · ${item.buttons.size} buttons", style = Mr10Type.Caption, color = colors.textMuted)
                                }
                                if (active) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Active", tint = colors.accent)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedButton(
                            onClick = { showAddProfileDialog = true },
                            shape = RoundedCornerShape(Radii.pill),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_add_profile_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add", color = colors.text)
                        }
                        OutlinedButton(
                            onClick = onDuplicateProfile,
                            shape = RoundedCornerShape(Radii.pill),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_duplicate_profile_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Duplicate", color = colors.text)
                        }
                        OutlinedButton(
                            onClick = { showJsonDialog = true },
                            shape = RoundedCornerShape(Radii.pill),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_import_profile_button")
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import", color = colors.text)
                        }
                    }
                }

                // 3. Buttons
                SettingsGroupCard(title = "Buttons") {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedButton(
                            onClick = onOpenEditAll,
                            shape = RoundedCornerShape(Radii.pill),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_edit_all_button")
                        ) {
                            Text("Edit All", color = colors.text)
                        }
                        OutlinedButton(
                            onClick = { showJsonDialog = true },
                            shape = RoundedCornerShape(Radii.pill),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_import_export_button")
                        ) {
                            Text("Import / Export", color = colors.text)
                        }
                    }
                    TextButton(
                        onClick = onResetButtons,
                        modifier = Modifier.testTag("settings_reset_buttons")
                    ) {
                        Text("Reset buttons to Mercusys defaults", color = colors.danger)
                    }
                }

                // 4. Appearance
                SettingsGroupCard(title = "Appearance") {
                    Text("Theme", style = Mr10Type.Caption, color = colors.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        ThemeMode.entries.forEach { mode ->
                            val label = when (mode) {
                                ThemeMode.PAPER -> "Paper"
                                ThemeMode.INK -> "Ink"
                                ThemeMode.SYSTEM -> "System"
                            }
                            FilterChip(
                                selected = uiState.settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(label) },
                                shape = RoundedCornerShape(Radii.pill),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentSoft,
                                    selectedLabelColor = colors.onAccentSoft
                                ),
                                modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}")
                            )
                        }
                    }

                    Text("Accent Color", style = Mr10Type.Caption, color = colors.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = uiState.settings.accentPreset == preset
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(Radii.input))
                                    .clickable { onSetAccentPreset(preset) }
                                    .padding(horizontal = Spacing.xs, vertical = Spacing.xs)
                                    .testTag("settings_accent_${preset.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.hexPreview)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = preset.displayName, tint = Color.White)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(preset.displayName, style = Mr10Type.Caption, color = colors.text)
                            }
                        }
                    }

                    Text("Tile Size", style = Mr10Type.Caption, color = colors.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        TileSizePreset.entries.forEach { size ->
                            FilterChip(
                                selected = uiState.settings.tileSize == size,
                                onClick = { onSetTileSize(size) },
                                label = { Text(size.displayName) },
                                shape = RoundedCornerShape(Radii.pill),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentSoft,
                                    selectedLabelColor = colors.onAccentSoft
                                ),
                                modifier = Modifier.testTag("settings_tilesize_${size.name.lowercase()}")
                            )
                        }
                    }

                    SettingsSwitchRow(
                        title = "Haptic feedback",
                        subtitle = "Subtle tactile confirmation on tile tap & completion",
                        checked = uiState.settings.hapticsEnabled,
                        onCheckedChange = onToggleHaptics,
                        testTag = "settings_haptics_switch"
                    )
                    SettingsSwitchRow(
                        title = "Reduce motion",
                        subtitle = "Replace slides, staggers, shimmer, and pulse rings with gentle fades",
                        checked = uiState.settings.reduceMotion,
                        onCheckedChange = onToggleReduceMotion,
                        testTag = "settings_reduce_motion_switch"
                    )
                }

                // 5. Security
                SettingsGroupCard(title = "Security") {
                    SettingsSwitchRow(
                        title = "Biometric App lock",
                        subtitle = if (canUseBiometrics) {
                            "Require fingerprint, face, or device PIN on every launch"
                        } else {
                            "Device lock screen or biometrics recommended"
                        },
                        checked = uiState.settings.appLockEnabled,
                        onCheckedChange = onToggleAppLock,
                        leadingIcon = {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = colors.accent)
                        },
                        testTag = "settings_app_lock_switch"
                    )
                    SettingsSwitchRow(
                        title = "Remember credentials",
                        subtitle = "Off by default · Stores login in Keystore-backed EncryptedSharedPreferences",
                        checked = uiState.settings.rememberCredentials,
                        onCheckedChange = onToggleRememberCredentials,
                        testTag = "settings_remember_credentials_switch"
                    )
                    if (uiState.pinnedCertCount > 0) {
                        OutlinedButton(
                            onClick = onClearPinnedCerts,
                            shape = RoundedCornerShape(Radii.pill),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.testTag("settings_clear_pins_button")
                        ) {
                            Text(
                                text = "Reset pinned router certificates (${uiState.pinnedCertCount})",
                                color = colors.text
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        shape = RoundedCornerShape(Radii.pill),
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("settings_clear_data_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = colors.danger)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Clear session & data", color = colors.danger)
                    }
                }

                // 6. About
                SettingsGroupCard(title = "About") {
                    Text(stringResource(R.string.version_label), style = Mr10Type.Section, color = colors.text)
                    Text(
                        text = "Native local Wi-Fi router manager. All API requests run directly over OkHttp strictly to localhost, mwlogin.net, or private RFC1918 subnets.",
                        style = Mr10Type.Body,
                        color = colors.textMuted
                    )
                }
            }
        }
    }

    if (showAddProfileDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("http://192.168.1.1") }
        var vendor by remember { mutableStateOf("Mercusys") }
        AlertDialog(
            onDismissRequest = { showAddProfileDialog = false },
            containerColor = colors.surface,
            title = { Text("Add Router Profile", style = Mr10Type.Title, color = colors.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Router Name") }, singleLine = true)
                    OutlinedTextField(value = vendor, onValueChange = { vendor = it }, label = { Text("Vendor") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Base URL") }, textStyle = Mr10Type.Code, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddProfile(name, url, vendor)
                        showAddProfileDialog = false
                    },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddProfileDialog = false }) { Text("Cancel", color = colors.textMuted) }
            }
        )
    }

    if (showJsonDialog) {
        var jsonText by remember(showJsonDialog, uiState.profiles) { mutableStateOf(onExportJson()) }
        var parseError by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showJsonDialog = false },
            containerColor = colors.surface,
            title = { Text("Import / Export JSON", style = Mr10Type.Title, color = colors.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(
                        value = jsonText,
                        onValueChange = {
                            jsonText = it
                            parseError = false
                        },
                        textStyle = Mr10Type.Code,
                        minLines = 6,
                        maxLines = 10,
                        isError = parseError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (parseError) {
                        Text("Invalid router profile JSON.", style = Mr10Type.Caption, color = colors.danger)
                    }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(jsonText))
                        onNotifyMessage("Profiles JSON copied to clipboard")
                    }) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy JSON to clipboard", color = colors.accent)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onImportJson(jsonText)) {
                            showJsonDialog = false
                        } else {
                            parseError = true
                        }
                    },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Import JSON") }
            },
            dismissButton = {
                TextButton(onClick = { showJsonDialog = false }) { Text("Close", color = colors.textMuted) }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surface,
            title = { Text("Clear session & data?", style = Mr10Type.Title, color = colors.text) },
            text = {
                Text(
                    text = "Removes captured cookies, saved credentials, and custom settings from EncryptedSharedPreferences.",
                    style = Mr10Type.Body,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAllData()
                    },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger, contentColor = Color.White)
                ) { Text("Clear all") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel", color = colors.textMuted) }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalMr10Colors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(Radii.tile),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(title, style = Mr10Type.Title, color = colors.text)
            HorizontalDivider(color = colors.border)
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    leadingIcon: (@Composable () -> Unit)? = null,
    testTag: String? = null
) {
    val colors = LocalMr10Colors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(Spacing.sm))
            }
            Column {
                Text(title, style = Mr10Type.Body, color = colors.text)
                Text(subtitle, style = Mr10Type.Caption, color = colors.textMuted)
            }
        }
        Spacer(modifier = Modifier.width(Spacing.md))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

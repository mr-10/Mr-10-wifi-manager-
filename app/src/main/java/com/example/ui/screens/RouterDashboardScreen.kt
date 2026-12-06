package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.Motion
import com.example.R
import com.example.data.BlockedMacEntry
import com.example.data.InternetStatusConfig
import com.example.data.ParentControlConfig
import com.example.data.RouterClientDevice
import com.example.data.RouterSection
import com.example.data.ThemeMode
import com.example.data.WirelessConfig
import com.example.network.LocalNetworkPolicy
import com.example.ui.ConnectionHealth
import com.example.ui.RouterUiState
import com.example.ui.components.BlacklistSectionContent
import com.example.ui.components.DevicesSectionContent
import com.example.ui.components.InternetSectionContent
import com.example.ui.components.Mr10BrandMark
import com.example.ui.components.ParentControlSectionContent
import com.example.ui.components.WirelessSectionContent
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing

@Composable
fun RouterDashboardScreen(
    uiState: RouterUiState,
    effectiveBaseUrl: String,
    snackbarHostState: SnackbarHostState,
    onSelectSection: (RouterSection) -> Unit,
    onSync: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenControls: () -> Unit,
    onGoToLogin: () -> Unit,
    onRedetectGateway: () -> Unit,
    onRequestWifiPermission: () -> Unit,
    onBlockDevice: (RouterClientDevice) -> Unit,
    onAddMac: (String, String) -> Unit,
    onAllowMac: (BlockedMacEntry) -> Unit,
    onSaveInternet: (InternetStatusConfig) -> Unit,
    onSaveWireless: (WirelessConfig) -> Unit,
    onSaveParentControl: (ParentControlConfig) -> Unit,
    onDismissResultDialog: () -> Unit
) {
    val colors = LocalMr10Colors.current
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    var overflowExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.bg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            // Native Editorial Android Top App Bar (no browser URL bar)
            Surface(
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = colors.accentSoft,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Mr10BrandMark(
                                size = 24.dp,
                                modifier = Modifier.padding(6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.activeProfile.name,
                                style = Mr10Type.Section,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val (dotColor, statusText) = when (uiState.connectionHealth) {
                                    ConnectionHealth.CONNECTED -> colors.success to "Connected"
                                    ConnectionHealth.LOCAL_PREVIEW -> colors.warning to "Local mode"
                                    ConnectionHealth.UNREACHABLE -> colors.danger to "Unreachable"
                                    ConnectionHealth.WIFI_DISCONNECTED -> colors.danger to "No Wi-Fi"
                                    ConnectionHealth.SESSION_EXPIRED -> colors.warning to "Session ended"
                                }
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "$statusText · ${uiState.gatewayInfo.gatewayIp ?: "mwlogin.net"}",
                                    style = Mr10Type.Caption,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onSync,
                            enabled = !uiState.isSyncing,
                            modifier = Modifier.testTag("topbar_sync_button")
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.action_sync),
                                    tint = colors.text
                                )
                            }
                        }

                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier.testTag("topbar_theme_toggle")
                        ) {
                            Icon(
                                imageVector = if (uiState.settings.themeMode == ThemeMode.INK) {
                                    Icons.Rounded.LightMode
                                } else {
                                    Icons.Rounded.DarkMode
                                },
                                contentDescription = stringResource(R.string.action_theme_toggle),
                                tint = colors.text
                            )
                        }

                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("topbar_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.action_settings),
                                tint = colors.text
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.testTag("topbar_overflow_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.action_more),
                                    tint = colors.text
                                )
                            }
                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Re-detect gateway") },
                                    onClick = {
                                        overflowExpanded = false
                                        onRedetectGateway()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Router login portal") },
                                    onClick = {
                                        overflowExpanded = false
                                        onGoToLogin()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open Control Panel") },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenControls()
                                    }
                                )
                            }
                        }
                    }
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
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 720.dp
                Column(
                    modifier = Modifier
                        .widthIn(max = if (isWide) 840.dp else 600.dp)
                        .align(Alignment.TopCenter)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg, vertical = Spacing.lg)
                        .padding(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg)
                ) {
                    if (!uiState.hasWifiPermission) {
                        Surface(
                            color = colors.warningSoft,
                            shape = RoundedCornerShape(Radii.tile),
                            border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Wi-Fi permission needed to inspect active network.",
                                    style = Mr10Type.Caption,
                                    color = colors.text,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onRequestWifiPermission,
                                    modifier = Modifier.testTag("dashboard_allow_wifi_permission_button")
                                ) {
                                    Text("Allow", color = colors.accent)
                                }
                            }
                        }
                    }

                    // Contextual friendly error states
                    when (uiState.connectionHealth) {
                        ConnectionHealth.UNREACHABLE -> {
                            Surface(
                                color = colors.dangerSoft,
                                shape = RoundedCornerShape(Radii.tile),
                                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(Spacing.lg),
                                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = null,
                                            tint = colors.danger
                                        )
                                        Spacer(modifier = Modifier.width(Spacing.sm))
                                        Text(
                                            text = stringResource(R.string.err_unreachable_title),
                                            style = Mr10Type.Section,
                                            color = colors.text
                                        )
                                    }
                                    Text(stringResource(R.string.err_unreachable_check_1), style = Mr10Type.Caption, color = colors.text)
                                    Text(stringResource(R.string.err_unreachable_check_2), style = Mr10Type.Caption, color = colors.text)
                                    Text(stringResource(R.string.err_unreachable_check_3), style = Mr10Type.Caption, color = colors.text)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        modifier = Modifier.padding(top = Spacing.xs)
                                    ) {
                                        OutlinedButton(onClick = onSync, shape = RoundedCornerShape(Radii.pill)) {
                                            Text(stringResource(R.string.action_retry), color = colors.text)
                                        }
                                        OutlinedButton(onClick = onOpenSettings, shape = RoundedCornerShape(Radii.pill)) {
                                            Text(stringResource(R.string.action_change_url), color = colors.text)
                                        }
                                    }
                                }
                            }
                        }
                        ConnectionHealth.WIFI_DISCONNECTED -> {
                            Surface(
                                color = colors.warningSoft,
                                shape = RoundedCornerShape(Radii.tile),
                                border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(Spacing.lg),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = colors.warning)
                                        Spacer(modifier = Modifier.width(Spacing.sm))
                                        Text(stringResource(R.string.err_wifi_disconnected), style = Mr10Type.Body, color = colors.text)
                                    }
                                    TextButton(onClick = {
                                        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                                    }) {
                                        Text(stringResource(R.string.action_open_wifi_settings), color = colors.accent)
                                    }
                                }
                            }
                        }
                        ConnectionHealth.SESSION_EXPIRED -> {
                            Surface(
                                color = colors.warningSoft,
                                shape = RoundedCornerShape(Radii.tile),
                                border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(Spacing.lg),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.err_session_ended),
                                        style = Mr10Type.Body,
                                        color = colors.text,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = onGoToLogin,
                                        shape = RoundedCornerShape(Radii.pill),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                                    ) {
                                        Text(stringResource(R.string.action_go_to_login))
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }

                    // Section selector pills
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        contentPadding = PaddingValues(vertical = Spacing.xs)
                    ) {
                        items(RouterSection.entries, key = { it.key }) { section ->
                            val selected = uiState.activeSection == section
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectSection(section) },
                                label = { Text(section.title) },
                                shape = RoundedCornerShape(Radii.pill),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentSoft,
                                    selectedLabelColor = colors.onAccentSoft,
                                    containerColor = colors.surface,
                                    labelColor = colors.text
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = colors.border,
                                    selectedBorderColor = colors.accent.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.testTag("section_chip_${section.key}")
                            )
                        }
                    }

                    // Active Section Endpoint resolution
                    val sectionButton = uiState.activeProfile.buttons.firstOrNull {
                        RouterSection.fromKey(it.sectionKey) == uiState.activeSection
                    }
                    val resolvedEndpoint = LocalNetworkPolicy.resolveEndpointUrl(
                        rawEndpoint = sectionButton?.endpoint ?: uiState.activeProfile.postLoginPath,
                        profileBaseUrl = uiState.activeProfile.baseUrl,
                        detectedGatewayBaseUrl = effectiveBaseUrl,
                        bindDetectedGateway = uiState.activeProfile.bindDetectedGateway,
                        sessionToken = uiState.session.token.ifBlank { uiState.activeProfile.sessionToken }
                    )

                    when (uiState.activeSection) {
                        RouterSection.DEVICES -> DevicesSectionContent(
                            devices = uiState.snapshot.devices,
                            endpointUrl = resolvedEndpoint,
                            onBlockDevice = onBlockDevice
                        )
                        RouterSection.BLACKLIST -> BlacklistSectionContent(
                            blockedMacs = uiState.snapshot.blockedMacs,
                            endpointUrl = resolvedEndpoint,
                            onAddMac = onAddMac,
                            onAllowMac = onAllowMac
                        )
                        RouterSection.INTERNET -> InternetSectionContent(
                            internet = uiState.snapshot.internet,
                            endpointUrl = resolvedEndpoint,
                            onSaveInternet = onSaveInternet
                        )
                        RouterSection.WIRELESS -> WirelessSectionContent(
                            wireless = uiState.snapshot.wireless,
                            themeMode = uiState.settings.themeMode,
                            endpointUrl = resolvedEndpoint,
                            onSaveWireless = onSaveWireless,
                            onToggleTheme = onToggleTheme
                        )
                        RouterSection.PARENT_CONTROL -> ParentControlSectionContent(
                            parentControl = uiState.snapshot.parentControl,
                            endpointUrl = resolvedEndpoint,
                            onSaveParentControl = onSaveParentControl
                        )
                    }
                }
            }

            // Floating Controls Pill: rises 24dp with ease.spring + one 800ms accentSoft pulse ring
            AnimatedVisibility(
                visible = uiState.session.isAuthenticated,
                enter = if (reduceMotion) {
                    fadeIn(tween(Motion.Dur.reducedFade))
                } else {
                    fadeIn(Motion.tweenOut(Motion.Dur.base)) +
                        slideInVertically(animationSpec = tween(Motion.Dur.base)) { 24 }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = Spacing.xl)
            ) {
                FloatingControlsPill(
                    pulseNonce = uiState.controlsPulseNonce,
                    onClick = onOpenControls
                )
            }
        }
    }

    // Optional Dialog result inspector when ResultStyle == DIALOG
    uiState.resultDialogContent?.let { (title, res) ->
        AlertDialog(
            onDismissRequest = onDismissResultDialog,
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
                    onClick = onDismissResultDialog,
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun FloatingControlsPill(
    pulseNonce: Int,
    onClick: () -> Unit
) {
    val colors = LocalMr10Colors.current
    val reduceMotion = LocalReduceMotion.current

    val riseOffset = remember { Animatable(if (reduceMotion) 0f else 24f) }
    val pulseProgress = remember { Animatable(1f) }

    LaunchedEffect(pulseNonce, reduceMotion) {
        if (!reduceMotion) {
            riseOffset.snapTo(24f)
            riseOffset.animateTo(0f, animationSpec = Motion.Ease.spring)
            pulseProgress.snapTo(0f)
            pulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = Motion.Dur.pulseRing, easing = Motion.Ease.out)
            )
        }
    }

    val ringScale by animateFloatAsState(
        targetValue = 1f + (pulseProgress.value * 0.28f),
        label = "pulse_ring_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.graphicsLayer { translationY = riseOffset.value.dp.toPx() }
    ) {
        if (!reduceMotion && pulseProgress.value < 0.99f) {
            Box(
                modifier = Modifier
                    .height(52.dp)
                    .width(156.dp)
                    .graphicsLayer {
                        scaleX = ringScale
                        scaleY = ringScale
                        alpha = (1f - pulseProgress.value) * 0.7f
                    }
                    .clip(RoundedCornerShape(Radii.pill))
                    .background(colors.accentSoft)
            )
        }

        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(Radii.pill),
            color = colors.accent,
            contentColor = colors.onAccent,
            modifier = Modifier
                .height(52.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(Radii.pill),
                    ambientColor = Color.Black.copy(alpha = 0.12f),
                    spotColor = Color.Black.copy(alpha = 0.12f)
                )
                .testTag("floating_controls_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Spacing.xxl),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.action_controls),
                    style = Mr10Type.Section,
                    color = colors.onAccent
                )
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.BlockedMacEntry
import com.example.data.InternetStatusConfig
import com.example.data.ParentControlConfig
import com.example.data.RouterClientDevice
import com.example.data.RouterSnapshot
import com.example.data.ThemeMode
import com.example.data.WanConnectionMode
import com.example.data.WirelessBandMode
import com.example.data.WirelessConfig
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing

@Composable
fun DevicesSectionContent(
    devices: List<RouterClientDevice>,
    endpointUrl: String,
    onBlockDevice: (RouterClientDevice) -> Unit
) {
    val colors = LocalMr10Colors.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeaderCard(
            title = "Connected Devices",
            subtitle = "${devices.size} active client(s) on your LAN",
            endpoint = endpointUrl
        )

        if (devices.isEmpty()) {
            EmptySectionCard(
                title = "No connected clients",
                body = "Tap Sync in the top bar after connecting to your router to refresh the client list."
            )
        } else {
            devices.forEach { device ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(Radii.tile),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = if (device.isCurrentDevice) colors.accentSoft else colors.surfaceAlt,
                                shape = RoundedCornerShape(Radii.input)
                            ) {
                                Icon(
                                    imageVector = if (device.isCurrentDevice) Icons.Rounded.Smartphone else Icons.Rounded.Devices,
                                    contentDescription = null,
                                    tint = if (device.isCurrentDevice) colors.accent else colors.textMuted,
                                    modifier = Modifier.padding(Spacing.sm)
                                )
                            }
                            Spacer(modifier = Modifier.width(Spacing.md))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = device.name,
                                        style = Mr10Type.Section,
                                        color = colors.text
                                    )
                                    if (device.isCurrentDevice) {
                                        Spacer(modifier = Modifier.width(Spacing.xs))
                                        Text(
                                            text = "· This phone",
                                            style = Mr10Type.Caption,
                                            color = colors.accent
                                        )
                                    }
                                }
                                Text(
                                    text = "${device.ipAddress} · ${device.macAddress}",
                                    style = Mr10Type.Code,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = "${device.connectionType} · ↓${device.rxRateMbps} / ↑${device.txRateMbps} Mbps",
                                    style = Mr10Type.Caption,
                                    color = colors.textMuted
                                )
                            }
                        }

                        if (!device.isCurrentDevice) {
                            OutlinedButton(
                                onClick = { onBlockDevice(device) },
                                shape = RoundedCornerShape(Radii.pill),
                                border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("block_device_${device.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = null,
                                    tint = colors.danger,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Text("Block", color = colors.danger)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BlacklistSectionContent(
    blockedMacs: List<BlockedMacEntry>,
    endpointUrl: String,
    onAddMac: (mac: String, label: String) -> Unit,
    onAllowMac: (BlockedMacEntry) -> Unit
) {
    val colors = LocalMr10Colors.current
    var showAddDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeaderCard(
            title = "Access Control Blacklist",
            subtitle = "${blockedMacs.size} MAC address(es) blocked",
            endpoint = endpointUrl,
            trailingAction = {
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.testTag("add_mac_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text("Add MAC")
                }
            }
        )

        if (blockedMacs.isEmpty()) {
            EmptySectionCard(
                title = "No blocked MAC addresses",
                body = "Use + Add MAC or tap Block on any connected client to prevent network access."
            )
        } else {
            blockedMacs.forEach { entry ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(Radii.tile),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = entry.deviceLabel,
                                style = Mr10Type.Section,
                                color = colors.text
                            )
                            Text(
                                text = entry.macAddress,
                                style = Mr10Type.Code,
                                color = colors.danger
                            )
                            Text(
                                text = "Blocked: ${entry.blockedSince}",
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                        }
                        OutlinedButton(
                            onClick = { onAllowMac(entry) },
                            shape = RoundedCornerShape(Radii.pill),
                            border = BorderStroke(1.dp, colors.success.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("allow_mac_${entry.macAddress}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircleOutline,
                                contentDescription = null,
                                tint = colors.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text("Allow", color = colors.success)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var macInput by remember { mutableStateOf("") }
        var labelInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(Radii.tile),
            title = { Text("Block MAC Address", style = Mr10Type.Title, color = colors.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    OutlinedTextField(
                        value = macInput,
                        onValueChange = { macInput = it },
                        label = { Text("MAC Address") },
                        placeholder = { Text("AA:BB:CC:11:22:33") },
                        singleLine = true,
                        textStyle = Mr10Type.Code,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_mac_input")
                    )
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Device note (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddMac(macInput, labelInput)
                        showAddDialog = false
                    },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Block MAC")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = colors.textMuted)
                }
            }
        )
    }
}

@Composable
fun InternetSectionContent(
    internet: InternetStatusConfig,
    endpointUrl: String,
    onSaveInternet: (InternetStatusConfig) -> Unit
) {
    val colors = LocalMr10Colors.current
    var draft by remember(internet) { mutableStateOf(internet) }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeaderCard(
            title = "Internet & WAN",
            subtitle = "ISP connection mode, WAN IP & DNS",
            endpoint = endpointUrl
        )

        // Readout Card
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(Radii.tile),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    Text("WAN Readout · ${draft.linkStatus}", style = Mr10Type.Section, color = colors.text)
                }
                HorizontalDivider(color = colors.border)
                KeyValueReadoutRow("WAN IP", draft.wanIp)
                KeyValueReadoutRow("Subnet Mask", draft.subnetMask)
                KeyValueReadoutRow("ISP Gateway", draft.gatewayIp)
                KeyValueReadoutRow("DNS Servers", "${draft.primaryDns} · ${draft.secondaryDns}")
            }
        }

        // Configuration Card
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(Radii.tile),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Text("Connection Type", style = Mr10Type.Section, color = colors.text)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    WanConnectionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = draft.wanMode == mode,
                            onClick = { draft = draft.copy(wanMode = mode) },
                            label = { Text(mode.displayName) },
                            shape = RoundedCornerShape(Radii.pill),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentSoft,
                                selectedLabelColor = colors.onAccentSoft
                            )
                        )
                    }
                }

                when (draft.wanMode) {
                    WanConnectionMode.DYNAMIC_IP -> {
                        Text(
                            text = "Obtains IPv4 & DNS automatically from your ISP via DHCP.",
                            style = Mr10Type.Body,
                            color = colors.textMuted
                        )
                    }
                    WanConnectionMode.PPPOE -> {
                        OutlinedTextField(
                            value = draft.pppoeUsername,
                            onValueChange = { draft = draft.copy(pppoeUsername = it) },
                            label = { Text("PPPoE Username") },
                            singleLine = true,
                            shape = RoundedCornerShape(Radii.input),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = draft.pppoePassword,
                            onValueChange = { draft = draft.copy(pppoePassword = it) },
                            label = { Text("PPPoE Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(Radii.input),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    WanConnectionMode.STATIC_IP -> {
                        OutlinedTextField(
                            value = draft.staticIp,
                            onValueChange = { draft = draft.copy(staticIp = it) },
                            label = { Text("Static WAN IP") },
                            singleLine = true,
                            textStyle = Mr10Type.Code,
                            shape = RoundedCornerShape(Radii.input),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = draft.staticGateway,
                            onValueChange = { draft = draft.copy(staticGateway = it) },
                            label = { Text("Default Gateway") },
                            singleLine = true,
                            textStyle = Mr10Type.Code,
                            shape = RoundedCornerShape(Radii.input),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(
                        value = draft.primaryDns,
                        onValueChange = { draft = draft.copy(primaryDns = it) },
                        label = { Text("Primary DNS") },
                        singleLine = true,
                        textStyle = Mr10Type.Code,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.secondaryDns,
                        onValueChange = { draft = draft.copy(secondaryDns = it) },
                        label = { Text("Secondary DNS") },
                        singleLine = true,
                        textStyle = Mr10Type.Code,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = { onSaveInternet(draft) },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_internet_button")
                ) {
                    Text("Apply ISP Settings")
                }
            }
        }
    }
}

@Composable
fun WirelessSectionContent(
    wireless: WirelessConfig,
    themeMode: ThemeMode,
    endpointUrl: String,
    onSaveWireless: (WirelessConfig) -> Unit,
    onToggleTheme: () -> Unit
) {
    val colors = LocalMr10Colors.current
    var draft by remember(wireless) { mutableStateOf(wireless) }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeaderCard(
            title = "Wireless Radios",
            subtitle = "SSIDs, 2.4 GHz / 5 GHz bands & broadcast",
            endpoint = endpointUrl
        )

        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(Radii.tile),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Column {
                            Text("Wi-Fi Radio Power", style = Mr10Type.Section, color = colors.text)
                            Text(
                                text = if (draft.wifiEnabled) "Broadcasting active" else "Radios paused",
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = draft.wifiEnabled,
                        onCheckedChange = { draft = draft.copy(wifiEnabled = it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
                        modifier = Modifier.testTag("wireless_master_switch")
                    )
                }

                HorizontalDivider(color = colors.border)

                Text("Frequency Band", style = Mr10Type.Caption, color = colors.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    WirelessBandMode.entries.forEach { band ->
                        FilterChip(
                            selected = draft.bandMode == band,
                            onClick = { draft = draft.copy(bandMode = band) },
                            label = { Text(band.displayName) },
                            shape = RoundedCornerShape(Radii.pill),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentSoft,
                                selectedLabelColor = colors.onAccentSoft
                            )
                        )
                    }
                }

                if (draft.bandMode != WirelessBandMode.BAND_5) {
                    OutlinedTextField(
                        value = draft.ssid24,
                        onValueChange = { draft = draft.copy(ssid24 = it) },
                        label = { Text("2.4 GHz SSID Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wireless_ssid24_input")
                    )
                }

                if (draft.bandMode != WirelessBandMode.BAND_24) {
                    OutlinedTextField(
                        value = draft.ssid5,
                        onValueChange = { draft = draft.copy(ssid5 = it) },
                        label = { Text("5 GHz SSID Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wireless_ssid5_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SSID Broadcast", style = Mr10Type.Body, color = colors.text)
                        Text("Visible to nearby Wi-Fi devices", style = Mr10Type.Caption, color = colors.textMuted)
                    }
                    Switch(
                        checked = draft.broadcastSsid,
                        onCheckedChange = { draft = draft.copy(broadcastSsid = it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent)
                    )
                }

                HorizontalDivider(color = colors.border)

                // Paper/Ink app theme switch in Wireless card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (themeMode == ThemeMode.INK) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Column {
                            Text("App Appearance", style = Mr10Type.Body, color = colors.text)
                            Text(
                                text = if (themeMode == ThemeMode.INK) "Ink (Dark)" else "Paper (Light)",
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = themeMode == ThemeMode.INK,
                        onCheckedChange = { onToggleTheme() },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
                        modifier = Modifier.testTag("wireless_theme_switch")
                    )
                }

                Button(
                    onClick = { onSaveWireless(draft) },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_wireless_button")
                ) {
                    Text("Apply Wireless Settings")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentControlSectionContent(
    parentControl: ParentControlConfig,
    endpointUrl: String,
    onSaveParentControl: (ParentControlConfig) -> Unit
) {
    val colors = LocalMr10Colors.current
    var draft by remember(parentControl) { mutableStateOf(parentControl) }
    var editingPauseTime by remember { mutableStateOf(false) }
    var editingResumeTime by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeaderCard(
            title = "Parent Control",
            subtitle = "Bedtime schedule & SafeSearch filtering",
            endpoint = endpointUrl
        )

        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(Radii.tile),
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Column {
                            Text("Bedtime Schedule", style = Mr10Type.Section, color = colors.text)
                            Text(
                                text = if (draft.enabled) "Active · ${draft.controlledDevicesCount} devices" else "Paused",
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                        }
                    }
                    Switch(
                        checked = draft.enabled,
                        onCheckedChange = { draft = draft.copy(enabled = it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
                        modifier = Modifier.testTag("parent_control_master_switch")
                    )
                }

                HorizontalDivider(color = colors.border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    Surface(
                        onClick = { editingPauseTime = true },
                        color = colors.surfaceAlt,
                        shape = RoundedCornerShape(Radii.input),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pause_at_picker_button")
                    ) {
                        Column(modifier = Modifier.padding(Spacing.md)) {
                            Text("Pause at", style = Mr10Type.Caption, color = colors.textMuted)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(draft.pauseAt, style = Mr10Type.Title, color = colors.text)
                        }
                    }

                    Surface(
                        onClick = { editingResumeTime = true },
                        color = colors.surfaceAlt,
                        shape = RoundedCornerShape(Radii.input),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("resume_at_picker_button")
                    ) {
                        Column(modifier = Modifier.padding(Spacing.md)) {
                            Text("Resume at", style = Mr10Type.Caption, color = colors.textMuted)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(draft.resumeAt, style = Mr10Type.Title, color = colors.text)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colors.success,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(Spacing.sm))
                        Column {
                            Text("SafeSearch Enforcement", style = Mr10Type.Body, color = colors.text)
                            Text("Filters explicit results across profiles", style = Mr10Type.Caption, color = colors.textMuted)
                        }
                    }
                    Switch(
                        checked = draft.safeSearchEnabled,
                        onCheckedChange = { draft = draft.copy(safeSearchEnabled = it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = colors.accent)
                    )
                }

                Button(
                    onClick = { onSaveParentControl(draft) },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_parent_control_button")
                ) {
                    Text("Apply Parent Control")
                }
            }
        }
    }

    if (editingPauseTime) {
        val (h, m) = parseHourMinute(draft.pauseAt, 21, 30)
        val pickerState = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editingPauseTime = false },
            containerColor = colors.surface,
            title = { Text("Pause Wi-Fi at", style = Mr10Type.Title, color = colors.text) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        draft = draft.copy(pauseAt = "%02d:%02d".format(pickerState.hour, pickerState.minute))
                        editingPauseTime = false
                    },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { editingPauseTime = false }) { Text("Cancel", color = colors.textMuted) }
            }
        )
    }

    if (editingResumeTime) {
        val (h, m) = parseHourMinute(draft.resumeAt, 7, 0)
        val pickerState = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = true)
        AlertDialog(
            onDismissRequest = { editingResumeTime = false },
            containerColor = colors.surface,
            title = { Text("Resume Wi-Fi at", style = Mr10Type.Title, color = colors.text) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                Button(
                    onClick = {
                        draft = draft.copy(resumeAt = "%02d:%02d".format(pickerState.hour, pickerState.minute))
                        editingResumeTime = false
                    },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { editingResumeTime = false }) { Text("Cancel", color = colors.textMuted) }
            }
        )
    }
}

private fun parseHourMinute(raw: String, fallbackH: Int, fallbackM: Int): Pair<Int, Int> {
    val parts = raw.split(":")
    val h = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: fallbackH
    val m = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: fallbackM
    return h to m
}

@Composable
private fun SectionHeaderCard(
    title: String,
    subtitle: String,
    endpoint: String,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val colors = LocalMr10Colors.current
    Surface(
        color = colors.surfaceAlt,
        shape = RoundedCornerShape(Radii.tile),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = Mr10Type.Title, color = colors.text)
                    Text(subtitle, style = Mr10Type.Caption, color = colors.textMuted)
                }
                trailingAction?.invoke()
            }
            Text(
                text = endpoint,
                style = Mr10Type.Code,
                color = colors.accent
            )
        }
    }
}

@Composable
private fun EmptySectionCard(title: String, body: String) {
    val colors = LocalMr10Colors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(Radii.tile),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(title, style = Mr10Type.Section, color = colors.text)
            Text(body, style = Mr10Type.Body, color = colors.textMuted)
        }
    }
}

@Composable
private fun KeyValueReadoutRow(label: String, value: String) {
    val colors = LocalMr10Colors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = Mr10Type.Body, color = colors.textMuted)
        Text(value, style = Mr10Type.Code, color = colors.text)
    }
}

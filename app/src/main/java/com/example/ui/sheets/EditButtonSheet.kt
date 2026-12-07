package com.example.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AuthType
import com.example.data.ControlButtonConfig
import com.example.data.HttpExecutionResult
import com.example.data.HttpMethod
import com.example.data.ResultStyle
import com.example.ui.components.RouterIconRegistry
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditButtonSheet(
    initialButton: ControlButtonConfig?,
    onDismiss: () -> Unit,
    onTestButton: suspend (ControlButtonConfig) -> HttpExecutionResult,
    onSaveButton: (ControlButtonConfig) -> Unit,
    onDeleteButton: (String) -> Unit
) {
    val colors = LocalMr10Colors.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isNew = initialButton == null
    var label by remember(initialButton) { mutableStateOf(initialButton?.label ?: "New Action") }
    var iconKey by remember(initialButton) { mutableStateOf(initialButton?.iconKey ?: "wifi") }
    var iconQuery by remember { mutableStateOf("") }
    var swatchKey by remember(initialButton) { mutableStateOf(initialButton?.swatchKey ?: "clay") }
    var method by remember(initialButton) { mutableStateOf(initialButton?.method ?: HttpMethod.GET) }
    var endpoint by remember(initialButton) { mutableStateOf(initialButton?.endpoint ?: "/webpages/index.html") }
    var body by remember(initialButton) { mutableStateOf(initialButton?.body ?: "") }
    var authType by remember(initialButton) { mutableStateOf(initialButton?.authType ?: AuthType.COOKIE) }
    var confirmRequired by remember(initialButton) { mutableStateOf(initialButton?.confirmRequired ?: false) }
    var toggleable by remember(initialButton) { mutableStateOf(initialButton?.toggleable ?: false) }
    var resultStyle by remember(initialButton) { mutableStateOf(initialButton?.resultStyle ?: ResultStyle.TOAST) }
    var timeoutSeconds by remember(initialButton) { mutableIntStateOf(initialButton?.timeoutSeconds ?: 8) }

    val headerEntries = remember(initialButton) {
        mutableStateListOf<Pair<String, String>>().apply {
            initialButton?.headers?.forEach { (k, v) -> add(k to v) }
            if (isEmpty()) add("Accept" to "application/json, */*")
        }
    }

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<HttpExecutionResult?>(null) }
    var testExpanded by remember { mutableStateOf(true) }

    val contentTypeHeader = headerEntries.firstOrNull {
        it.first.trim().equals("Content-Type", ignoreCase = true)
    }?.second?.trim().orEmpty()
    val expectsJson = contentTypeHeader.isBlank() || contentTypeHeader.contains("json", ignoreCase = true)

    val isBodyValid = remember(body, expectsJson) {
        val trimmed = body.trim()
        if (trimmed.isEmpty() || !expectsJson) true
        else runCatching {
            if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
            true
        }.getOrDefault(false)
    }

    fun buildDraft(): ControlButtonConfig {
        val cleanHeaders = headerEntries
            .filter { it.first.isNotBlank() }
            .associate { it.first.trim() to it.second.trim() }
        return ControlButtonConfig(
            id = initialButton?.id ?: "btn_${UUID.randomUUID().toString().take(8)}",
            sectionKey = initialButton?.sectionKey,
            label = label.take(20).ifBlank { "Action" },
            iconKey = iconKey,
            swatchKey = swatchKey,
            method = method,
            endpoint = endpoint.trim(),
            headers = cleanHeaders,
            body = body,
            authType = authType,
            confirmRequired = confirmRequired,
            resultStyle = resultStyle,
            timeoutSeconds = timeoutSeconds.coerceIn(2, 60),
            toggleable = toggleable,
            isToggledOn = initialButton?.isToggledOn ?: false,
            order = initialButton?.order ?: 0
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bg,
        shape = RoundedCornerShape(topStart = Radii.sheet, topEnd = Radii.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isNew) "New Control Button" else "Edit Button",
                    style = Mr10Type.Title,
                    color = colors.text
                )
                if (!isNew && initialButton != null) {
                    TextButton(
                        onClick = { onDeleteButton(initialButton.id) },
                        modifier = Modifier.testTag("edit_button_delete")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete", color = colors.danger)
                    }
                }
            }

            // Label (max 20)
            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 20) label = it },
                label = { Text("Label (${label.length}/20)") },
                singleLine = true,
                shape = RoundedCornerShape(Radii.input),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_button_label_input")
            )

            // Searchable Icon Picker
            Text("Icon", style = Mr10Type.Section, color = colors.text)
            OutlinedTextField(
                value = iconQuery,
                onValueChange = { iconQuery = it },
                placeholder = { Text("Search router icons…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(Radii.input),
                modifier = Modifier.fillMaxWidth()
            )
            val filteredIcons = remember(iconQuery) {
                val q = iconQuery.trim()
                if (q.isEmpty()) RouterIconRegistry.options
                else RouterIconRegistry.options.filter {
                    it.label.contains(q, true) || it.key.contains(q, true)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(filteredIcons, key = { it.key }) { opt ->
                    val selected = opt.key == iconKey
                    Surface(
                        onClick = { iconKey = opt.key },
                        color = if (selected) colors.accentSoft else colors.surface,
                        shape = RoundedCornerShape(Radii.input),
                        border = BorderStroke(1.dp, if (selected) colors.accent else colors.border)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.label,
                                tint = if (selected) colors.accent else colors.text,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = opt.key,
                                style = Mr10Type.Caption,
                                color = colors.textMuted
                            )
                        }
                    }
                }
            }

            // Color Swatches
            Text("Color Swatch", style = Mr10Type.Section, color = colors.text)
            val swatches = listOf(
                "clay" to Color(0xFFC96442),
                "sage" to Color(0xFF6B8F71),
                "dusk" to Color(0xFF7A74B5),
                "ocean" to Color(0xFF4C7FA8),
                "success" to colors.success,
                "warning" to colors.warning,
                "danger" to colors.danger
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                swatches.forEach { (key, swatch) ->
                    val selected = swatchKey == key
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .clickable { swatchKey = key },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected $key",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // HTTP Method
            Text("HTTP Method", style = Mr10Type.Section, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                HttpMethod.entries.forEach { m ->
                    FilterChip(
                        selected = method == m,
                        onClick = { method = m },
                        label = { Text(m.name) },
                        shape = RoundedCornerShape(Radii.pill),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.onAccentSoft
                        )
                    )
                }
            }

            // Monospace Endpoint
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                label = { Text("Endpoint URL or Path") },
                textStyle = Mr10Type.Code,
                singleLine = true,
                shape = RoundedCornerShape(Radii.input),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_button_endpoint_input")
            )

            // Key/Value Headers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Headers", style = Mr10Type.Section, color = colors.text)
                TextButton(onClick = { headerEntries.add("" to "") }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Add header")
                }
            }
            headerEntries.forEachIndexed { idx, pair ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = pair.first,
                        onValueChange = { headerEntries[idx] = it to pair.second },
                        label = { Text("Key") },
                        textStyle = Mr10Type.Code,
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pair.second,
                        onValueChange = { headerEntries[idx] = pair.first to it },
                        label = { Text("Value") },
                        textStyle = Mr10Type.Code,
                        singleLine = true,
                        shape = RoundedCornerShape(Radii.input),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { headerEntries.removeAt(idx) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Remove header", tint = colors.textMuted)
                    }
                }
            }

            // Body (JSON-validated when Content-Type is JSON)
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = {
                    Text(
                        when {
                            !expectsJson -> "Request Body"
                            isBodyValid -> "JSON Body (Valid)"
                            else -> "JSON Body (Invalid JSON)"
                        }
                    )
                },
                isError = !isBodyValid,
                textStyle = Mr10Type.Code,
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(Radii.input),
                modifier = Modifier.fillMaxWidth()
            )

            // Auth & Result Style
            Text("Auth", style = Mr10Type.Section, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                AuthType.entries.forEach { a ->
                    FilterChip(
                        selected = authType == a,
                        onClick = { authType = a },
                        label = { Text(a.displayName) },
                        shape = RoundedCornerShape(Radii.pill),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.onAccentSoft
                        )
                    )
                }
            }

            Text("Result Style", style = Mr10Type.Section, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ResultStyle.entries.forEach { rs ->
                    FilterChip(
                        selected = resultStyle == rs,
                        onClick = { resultStyle = rs },
                        label = { Text(rs.displayName) },
                        shape = RoundedCornerShape(Radii.pill),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.onAccentSoft
                        )
                    )
                }
            }

            // Switches & Timeout stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Confirm before running", style = Mr10Type.Body, color = colors.text)
                Switch(
                    checked = confirmRequired,
                    onCheckedChange = { confirmRequired = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.accent)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Toggleable state dot", style = Mr10Type.Body, color = colors.text)
                Switch(
                    checked = toggleable,
                    onCheckedChange = { toggleable = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.accent)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Timeout", style = Mr10Type.Body, color = colors.text)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (timeoutSeconds > 2) timeoutSeconds-- }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease timeout")
                    }
                    Text("${timeoutSeconds}s", style = Mr10Type.Code, color = colors.text)
                    IconButton(onClick = { if (timeoutSeconds < 30) timeoutSeconds++ }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase timeout")
                    }
                }
            }

            // Collapsible Test Response Viewer
            testResult?.let { res ->
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(Radii.tile),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(Spacing.md)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { testExpanded = !testExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (res.success) "HTTP ${res.statusCode} · ${res.durationMs}ms" else "Failed · ${res.durationMs}ms",
                                style = Mr10Type.Section,
                                color = if (res.success) colors.success else colors.danger
                            )
                            Icon(
                                imageVector = if (testExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle response details"
                            )
                        }
                        AnimatedVisibility(visible = testExpanded) {
                            Column(
                                modifier = Modifier.padding(top = Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                HorizontalDivider(color = colors.border)
                                Text(res.endpointUsed, style = Mr10Type.Code, color = colors.accent)
                                res.errorMessage?.let {
                                    Text(it, style = Mr10Type.Caption, color = colors.danger)
                                }
                                if (res.responseBody.isNotBlank()) {
                                    Text(
                                        text = res.responseBody.take(1200),
                                        style = Mr10Type.Code,
                                        color = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Test & Save actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isTesting = true
                            testResult = onTestButton(buildDraft())
                            isTesting = false
                        }
                    },
                    enabled = !isTesting,
                    shape = RoundedCornerShape(Radii.pill),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_button_test")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    Text("Test", color = colors.text)
                }

                Button(
                    onClick = { onSaveButton(buildDraft()) },
                    enabled = isBodyValid,
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_button_save")
                ) {
                    Text("Save")
                }
            }
        }
    }
}

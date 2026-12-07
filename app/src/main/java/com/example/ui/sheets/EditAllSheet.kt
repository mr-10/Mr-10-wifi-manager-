package com.example.ui.sheets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.Motion
import com.example.data.AuthType
import com.example.data.ControlButtonConfig
import com.example.data.ResultStyle
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditAllSheet(
    buttons: List<ControlButtonConfig>,
    currentBaseUrl: String,
    onDismiss: () -> Unit,
    onApplyBulk: (updated: List<ControlButtonConfig>, summary: String) -> Unit
) {
    val colors = LocalMr10Colors.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val orderedButtons = remember(buttons) {
        mutableStateListOf<ControlButtonConfig>().apply {
            addAll(buttons.sortedBy { it.order })
        }
    }
    var applyToAll by remember { mutableStateOf(true) }
    val selectedIds = remember(buttons) {
        mutableStateListOf<String>().apply { addAll(buttons.map { it.id }) }
    }

    var bulkBaseUrl by remember { mutableStateOf("") }
    var bulkAuth by remember { mutableStateOf<AuthType?>(null) }
    var bulkHeaderKey by remember { mutableStateOf("") }
    var bulkHeaderVal by remember { mutableStateOf("") }
    var bulkTimeout by remember { mutableStateOf<Int?>(null) }
    var bulkConfirm by remember { mutableStateOf<Boolean?>(null) }
    var bulkResultStyle by remember { mutableStateOf<ResultStyle?>(null) }

    var shimmerIndex by remember { mutableIntStateOf(-1) }
    var isApplying by remember { mutableStateOf(false) }

    val targetIds = if (applyToAll) orderedButtons.map { it.id }.toSet() else selectedIds.toSet()
    val hasAnyBulkField = bulkBaseUrl.isNotBlank() ||
        bulkAuth != null ||
        bulkHeaderKey.isNotBlank() ||
        bulkTimeout != null ||
        bulkConfirm != null ||
        bulkResultStyle != null
    val changingCount = if (hasAnyBulkField) targetIds.size else 0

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
            Text("Edit All Buttons", style = Mr10Type.Title, color = colors.text)

            // Scope selector
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilterChip(
                    selected = applyToAll,
                    onClick = { applyToAll = true },
                    label = { Text("All (${orderedButtons.size})") },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentSoft,
                        selectedLabelColor = colors.onAccentSoft
                    )
                )
                FilterChip(
                    selected = !applyToAll,
                    onClick = { applyToAll = false },
                    label = { Text("Selected only (${selectedIds.size})") },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentSoft,
                        selectedLabelColor = colors.onAccentSoft
                    )
                )
            }

            // Reorder & Selection List (drag-to-reorder + accessible arrows)
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(Radii.tile),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(Spacing.md)) {
                    Text(
                        text = "Order & Selection (long-press drag or arrows)",
                        style = Mr10Type.Caption,
                        color = colors.textMuted,
                        modifier = Modifier.padding(bottom = Spacing.xs)
                    )
                    orderedButtons.forEachIndexed { idx, btn ->
                        var dragDeltaY by remember { mutableFloatStateOf(0f) }
                        val isShimmering = shimmerIndex == idx
                        val rowBg by animateColorAsState(
                            targetValue = if (isShimmering) colors.accentSoft else colors.surface,
                            animationSpec = tween(durationMillis = Motion.Dur.fast),
                            label = "bulk_shimmer"
                        )

                        Surface(
                            color = rowBg,
                            shape = RoundedCornerShape(Radii.input),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .pointerInput(btn.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragDeltaY += dragAmount.y
                                            if (dragDeltaY > 64f && idx < orderedButtons.lastIndex) {
                                                val item = orderedButtons.removeAt(idx)
                                                orderedButtons.add(idx + 1, item)
                                                dragDeltaY = 0f
                                            } else if (dragDeltaY < -64f && idx > 0) {
                                                val item = orderedButtons.removeAt(idx)
                                                orderedButtons.add(idx - 1, item)
                                                dragDeltaY = 0f
                                            }
                                        },
                                        onDragEnd = { dragDeltaY = 0f },
                                        onDragCancel = { dragDeltaY = 0f }
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Drag to reorder ${btn.label}",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                if (!applyToAll) {
                                    Checkbox(
                                        checked = btn.id in selectedIds,
                                        onCheckedChange = { checked ->
                                            if (checked) selectedIds.add(btn.id)
                                            else selectedIds.remove(btn.id)
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = colors.accent)
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(Spacing.sm))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(btn.label, style = Mr10Type.Body, color = colors.text)
                                    Text(btn.method.name, style = Mr10Type.Caption, color = colors.textMuted)
                                }
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val item = orderedButtons.removeAt(idx)
                                            orderedButtons.add(idx - 1, item)
                                        }
                                    },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < orderedButtons.lastIndex) {
                                            val item = orderedButtons.removeAt(idx)
                                            orderedButtons.add(idx + 1, item)
                                        }
                                    },
                                    enabled = idx < orderedButtons.lastIndex
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                }
                            }
                        }
                    }
                }
            }

            // Bulk Fields
            OutlinedTextField(
                value = bulkBaseUrl,
                onValueChange = { bulkBaseUrl = it },
                label = { Text("Override Base URL (optional)") },
                placeholder = { Text(currentBaseUrl) },
                textStyle = Mr10Type.Code,
                singleLine = true,
                shape = RoundedCornerShape(Radii.input),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Bulk Auth", style = Mr10Type.Section, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                AuthType.entries.forEach { a ->
                    FilterChip(
                        selected = bulkAuth == a,
                        onClick = { bulkAuth = if (bulkAuth == a) null else a },
                        label = { Text(a.displayName) },
                        shape = RoundedCornerShape(Radii.pill),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.onAccentSoft
                        )
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = bulkHeaderKey,
                    onValueChange = { bulkHeaderKey = it },
                    label = { Text("Default Header Key") },
                    textStyle = Mr10Type.Code,
                    singleLine = true,
                    shape = RoundedCornerShape(Radii.input),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = bulkHeaderVal,
                    onValueChange = { bulkHeaderVal = it },
                    label = { Text("Header Value") },
                    textStyle = Mr10Type.Code,
                    singleLine = true,
                    shape = RoundedCornerShape(Radii.input),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bulk Timeout", style = Mr10Type.Body, color = colors.text)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (bulkTimeout != null) {
                        OutlinedButton(
                            onClick = { bulkTimeout = null },
                            shape = RoundedCornerShape(Radii.pill),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.padding(end = Spacing.xs)
                        ) {
                            Text("Reset", color = colors.textMuted, style = Mr10Type.Caption)
                        }
                    }
                    IconButton(onClick = { bulkTimeout = ((bulkTimeout ?: 8) - 1).coerceAtLeast(2) }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease bulk timeout")
                    }
                    Text(
                        text = bulkTimeout?.let { "${it}s" } ?: "Unchanged",
                        style = Mr10Type.Code,
                        color = colors.text
                    )
                    IconButton(onClick = { bulkTimeout = ((bulkTimeout ?: 8) + 1).coerceAtMost(30) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase bulk timeout")
                    }
                }
            }

            Text("Confirm before running (Targeted)", style = Mr10Type.Section, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                listOf(null to "Unchanged", true to "Require", false to "Skip").forEach { (value, label) ->
                    FilterChip(
                        selected = bulkConfirm == value,
                        onClick = { bulkConfirm = value },
                        label = { Text(label) },
                        shape = RoundedCornerShape(Radii.pill),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.onAccentSoft
                        )
                    )
                }
            }

            Text("Bulk Result Style", style = Mr10Type.Section, color = colors.text)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ResultStyle.entries.forEach { rs ->
                    FilterChip(
                        selected = bulkResultStyle == rs,
                        onClick = { bulkResultStyle = if (bulkResultStyle == rs) null else rs },
                        label = { Text(rs.displayName) },
                        shape = RoundedCornerShape(Radii.pill),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentSoft,
                            selectedLabelColor = colors.onAccentSoft
                        )
                    )
                }
            }

            HorizontalDivider(color = colors.border)

            // Live "N buttons will change" preview
            Surface(
                color = colors.accentSoft,
                shape = RoundedCornerShape(Radii.input),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (changingCount > 0) {
                        "$changingCount button(s) will change · Reorder also saved"
                    } else {
                        "Reorder saved · Choose a field above to bulk-update"
                    },
                    style = Mr10Type.Caption,
                    color = colors.onAccentSoft,
                    modifier = Modifier.padding(Spacing.md)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                if (!applyToAll && selectedIds.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val remaining = orderedButtons.filterNot { it.id in targetIds }
                            onApplyBulk(remaining, "Deleted ${targetIds.size} button(s)")
                            onDismiss()
                        },
                        shape = RoundedCornerShape(Radii.pill),
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("bulk_delete_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete (${selectedIds.size})", color = colors.danger)
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            isApplying = true
                            if (!reduceMotion) {
                                orderedButtons.forEachIndexed { idx, btn ->
                                    if (btn.id in targetIds) {
                                        shimmerIndex = idx
                                        delay(55L)
                                    }
                                }
                                shimmerIndex = -1
                            }

                            val transformed = orderedButtons.mapIndexed { idx, btn ->
                                if (btn.id !in targetIds) {
                                    btn.copy(order = idx)
                                } else {
                                    val updatedEndpoint = if (bulkBaseUrl.isNotBlank()) {
                                        rewriteBaseUrl(btn.endpoint, bulkBaseUrl.trim())
                                    } else {
                                        btn.endpoint
                                    }
                                    val updatedHeaders = if (bulkHeaderKey.isNotBlank()) {
                                        btn.headers + (bulkHeaderKey.trim() to bulkHeaderVal.trim())
                                    } else {
                                        btn.headers
                                    }
                                    btn.copy(
                                        endpoint = updatedEndpoint,
                                        authType = bulkAuth ?: btn.authType,
                                        headers = updatedHeaders,
                                        timeoutSeconds = bulkTimeout ?: btn.timeoutSeconds,
                                        confirmRequired = bulkConfirm ?: btn.confirmRequired,
                                        resultStyle = bulkResultStyle ?: btn.resultStyle,
                                        order = idx
                                    )
                                }
                            }
                            isApplying = false
                            val msg = if (changingCount > 0) {
                                "Updated $changingCount button(s)"
                            } else {
                                "Updated button order"
                            }
                            onApplyBulk(transformed, msg)
                            onDismiss()
                        }
                    },
                    enabled = !isApplying,
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bulk_apply_button")
                ) {
                    Text(if (isApplying) "Applying…" else "Apply")
                }
            }
        }
    }
}

private fun rewriteBaseUrl(endpoint: String, newBase: String): String {
    val cleanBase = newBase.trimEnd('/')
    if (endpoint.startsWith("http://") || endpoint.startsWith("https://")) {
        val schemeEnd = endpoint.indexOf("://") + 3
        val pathStart = endpoint.indexOf('/', schemeEnd)
        return if (pathStart >= 0) "$cleanBase${endpoint.substring(pathStart)}" else cleanBase
    }
    val rel = if (endpoint.startsWith("/")) endpoint else "/$endpoint"
    return "$cleanBase$rel"
}

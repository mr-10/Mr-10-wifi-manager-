package com.example.ui.sheets

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.Motion
import com.example.data.ControlButtonConfig
import com.example.data.RouterProfile
import com.example.data.TileExecutionState
import com.example.data.TileSizePreset
import com.example.ui.RouterUiState
import com.example.ui.components.AnimatedCheckmarkStroke
import com.example.ui.components.RadiatingWifiLoader
import com.example.ui.components.RouterIconRegistry
import com.example.ui.theme.LocalMr10Colors
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Mr10Palette
import com.example.ui.theme.Mr10Type
import com.example.ui.theme.Radii
import com.example.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlPanelSheet(
    uiState: RouterUiState,
    effectiveBaseUrl: String,
    onDismiss: () -> Unit,
    onDismissToast: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onExecuteButton: (ControlButtonConfig) -> Unit,
    onEditButton: (ControlButtonConfig) -> Unit,
    onAddButton: () -> Unit,
    onOpenEditAll: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalMr10Colors.current
    val reduceMotion = LocalReduceMotion.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    var pendingConfirmButton by remember { mutableStateOf<ControlButtonConfig?>(null) }
    var profileMenuExpanded by remember { mutableStateOf(false) }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val fullCaption = "Connected target · $effectiveBaseUrl"
    var revealedChars by remember(fullCaption, reduceMotion) {
        mutableIntStateOf(if (reduceMotion || !uiState.settings.typewriterEnabled) fullCaption.length else 0)
    }
    LaunchedEffect(fullCaption, reduceMotion, uiState.settings.typewriterEnabled) {
        if (reduceMotion || !uiState.settings.typewriterEnabled) {
            revealedChars = fullCaption.length
        } else {
            revealedChars = 0
            for (i in 1..fullCaption.length) {
                delay(Motion.Dur.typewriterPerCharMs)
                revealedChars = i
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bg,
        shape = RoundedCornerShape(topStart = Radii.sheet, topEnd = Radii.sheet),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = Spacing.md, bottom = Spacing.xs)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(Radii.pill))
                    .background(colors.border)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.xl)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            // Serif greeting + caption + router profile pill
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = greeting,
                        style = Mr10Type.Display,
                        color = colors.text
                    )
                    Box {
                        Surface(
                            onClick = { profileMenuExpanded = true },
                            color = colors.surface,
                            shape = RoundedCornerShape(Radii.pill),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.testTag("control_panel_profile_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = uiState.activeProfile.name,
                                    style = Mr10Type.Caption,
                                    color = colors.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Switch router profile",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = profileMenuExpanded,
                            onDismissRequest = { profileMenuExpanded = false }
                        ) {
                            uiState.profiles.forEach { profile: RouterProfile ->
                                DropdownMenuItem(
                                    text = { Text(profile.name) },
                                    onClick = {
                                        profileMenuExpanded = false
                                        onSelectProfile(profile.id)
                                    }
                                )
                            }
                        }
                    }
                }

                Text(
                    text = fullCaption.take(revealedChars),
                    style = Mr10Type.Caption,
                    color = colors.textMuted
                )
            }

            // Inline toast banner inside ModalBottomSheet window
            uiState.snackbarMessage?.let { toastMsg ->
                LaunchedEffect(toastMsg) {
                    delay(3200L)
                    onDismissToast()
                }
                Surface(
                    color = colors.surface,
                    shape = RoundedCornerShape(Radii.input),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = toastMsg,
                            style = Mr10Type.Caption,
                            color = colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissToast) {
                            Text("OK", color = colors.accent)
                        }
                    }
                }
            }

            // 3-column (4 on tablets) staggered tile grid
            val sortedButtons = remember(uiState.activeProfile.buttons) {
                uiState.activeProfile.buttons.sortedBy { it.order }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 600.dp) 4 else 3
                val tileMinHeight = when (uiState.settings.tileSize) {
                    TileSizePreset.COMPACT -> 96.dp
                    TileSizePreset.STANDARD -> 112.dp
                    TileSizePreset.LARGE -> 128.dp
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(vertical = Spacing.xs),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    itemsIndexed(sortedButtons, key = { _, b -> b.id }) { index, button ->
                        var visible by remember(button.id) { mutableStateOf(reduceMotion) }
                        LaunchedEffect(button.id, reduceMotion) {
                            if (!reduceMotion) {
                                delay(index * Motion.Stagger.step.toLong())
                            }
                            visible = true
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = visible,
                            enter = if (reduceMotion) {
                                fadeIn(tween(Motion.Dur.reducedFade))
                            } else {
                                fadeIn(Motion.tweenOut(Motion.Dur.base)) +
                                    slideInVertically(Motion.tweenOut(Motion.Dur.base)) { it / 5 }
                            }
                        ) {
                            ControlTileCard(
                                button = button,
                                state = uiState.tileStates[button.id] ?: TileExecutionState.IDLE,
                                isStillWorking = button.id in uiState.tileStillWorkingIds,
                                hapticsEnabled = uiState.settings.hapticsEnabled,
                                minHeight = tileMinHeight,
                                onTap = {
                                    if (button.confirmRequired) {
                                        pendingConfirmButton = button
                                    } else {
                                        onExecuteButton(button)
                                    }
                                },
                                onLongPress = { onEditButton(button) }
                            )
                        }
                    }

                    // + Add tile
                    item(key = "add_tile") {
                        Surface(
                            onClick = onAddButton,
                            color = colors.surfaceAlt.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(Radii.tile),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(tileMinHeight)
                                .testTag("control_panel_add_tile")
                        ) {
                            Column(
                                modifier = Modifier.padding(Spacing.md),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add control button",
                                    tint = colors.accent,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(modifier = Modifier.height(Spacing.xs))
                                Text(
                                    text = "Add",
                                    style = Mr10Type.Caption,
                                    color = colors.text
                                )
                            }
                        }
                    }
                }
            }

            // Footer pills: Edit all & Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                OutlinedButton(
                    onClick = onOpenEditAll,
                    shape = RoundedCornerShape(Radii.pill),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("control_panel_edit_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    Text("Edit all", color = colors.text)
                }

                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(Radii.pill),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("control_panel_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    Text("Settings", color = colors.text)
                }
            }
        }
    }

    pendingConfirmButton?.let { btn ->
        AlertDialog(
            onDismissRequest = { pendingConfirmButton = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(Radii.tile),
            title = {
                Text("Run \"${btn.label}\"?", style = Mr10Type.Title, color = colors.text)
            },
            text = {
                Text(
                    text = "Executes ${btn.method.name} on ${btn.endpoint.ifBlank { effectiveBaseUrl }}.",
                    style = Mr10Type.Body,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmButton = null
                        onExecuteButton(btn)
                    },
                    shape = RoundedCornerShape(Radii.pill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("Run")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmButton = null }) {
                    Text("Cancel", color = colors.textMuted)
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlTileCard(
    button: ControlButtonConfig,
    state: TileExecutionState,
    isStillWorking: Boolean,
    hapticsEnabled: Boolean,
    minHeight: androidx.compose.ui.unit.Dp,
    onTap: () -> Unit,
    onLongPress: () -> Unit
) {
    val colors = LocalMr10Colors.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isLongPressedLift by remember { mutableStateOf(false) }

    val shakeOffset = remember { Animatable(0f) }

    // Trigger haptics & shake when state transitions
    LaunchedEffect(state) {
        when (state) {
            TileExecutionState.SUCCESS -> {
                if (hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
            TileExecutionState.ERROR -> {
                if (hapticsEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.REJECT)
                }
                if (!reduceMotion) {
                    val steps = listOf(-6f, 6f, -5f, 5f, -3f, 0f)
                    val perStep = Motion.Dur.errorShake / steps.size
                    steps.forEach { target ->
                        shakeOffset.animateTo(target, tween(perStep))
                    }
                }
            }
            else -> Unit
        }
    }

    val targetScale = when {
        isLongPressedLift -> 1.03f
        isPressed -> 0.97f
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = if (reduceMotion) Motion.Dur.reducedFade else Motion.Dur.instant),
        label = "tile_scale"
    )

    val swatchColor = swatchColorFor(button.swatchKey, colors)
    val bgTint = when (state) {
        TileExecutionState.SUCCESS -> colors.success.copy(alpha = 0.12f)
        TileExecutionState.ERROR -> colors.danger.copy(alpha = 0.12f)
        else -> colors.surface
    }

    val stateDesc = when (state) {
        TileExecutionState.LOADING -> if (isStillWorking) "Still working" else "Running"
        TileExecutionState.SUCCESS -> "Succeeded"
        TileExecutionState.ERROR -> "Failed"
        TileExecutionState.IDLE -> if (button.toggleable) {
            if (button.isToggledOn) "Active" else "Inactive"
        } else {
            "Ready"
        }
    }

    Surface(
        color = bgTint,
        shape = RoundedCornerShape(Radii.tile),
        border = BorderStroke(
            width = 1.dp,
            color = when (state) {
                TileExecutionState.SUCCESS -> colors.success.copy(alpha = 0.5f)
                TileExecutionState.ERROR -> colors.danger.copy(alpha = 0.5f)
                else -> colors.border
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(minHeight)
            .offset { IntOffset(shakeOffset.value.dp.roundToPx(), 0) }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(Radii.tile))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = {
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onTap()
                },
                onLongClick = {
                    isLongPressedLift = true
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onLongPress()
                    isLongPressedLift = false
                }
            )
            .semantics {
                stateDescription = stateDesc
                contentDescription = "${button.label}, ${button.method.name}, $stateDesc. Long press to edit."
            }
            .testTag("control_tile_${button.id}")
    ) {
        Box(modifier = Modifier.padding(Spacing.md)) {
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(swatchColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        when (state) {
                            TileExecutionState.LOADING -> RadiatingWifiLoader(size = 22.dp, tint = swatchColor)
                            TileExecutionState.SUCCESS -> AnimatedCheckmarkStroke(size = 22.dp, tint = colors.success)
                            TileExecutionState.ERROR -> Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = colors.danger,
                                modifier = Modifier.size(20.dp)
                            )
                            TileExecutionState.IDLE -> Icon(
                                imageVector = RouterIconRegistry.iconFor(button.iconKey),
                                contentDescription = null,
                                tint = swatchColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (isLongPressedLift) {
                        Surface(
                            color = colors.accentSoft,
                            shape = RoundedCornerShape(Radii.pill)
                        ) {
                            Text(
                                text = "Edit",
                                style = Mr10Type.Caption,
                                color = colors.onAccentSoft,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (button.toggleable) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (button.isToggledOn) colors.success else colors.border)
                        )
                    }
                }

                Column {
                    Text(
                        text = button.label,
                        style = Mr10Type.Section.copy(fontSize = 14.sp),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isStillWorking -> "Still working…"
                            state == TileExecutionState.LOADING -> "Sending…"
                            else -> button.method.name
                        },
                        style = Mr10Type.Caption,
                        color = if (state == TileExecutionState.ERROR) colors.danger else colors.textMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun swatchColorFor(key: String, colors: Mr10Palette): Color {
    return when (key.lowercase()) {
        "sage" -> Color(0xFF6B8F71)
        "dusk" -> Color(0xFF7A74B5)
        "ocean" -> Color(0xFF4C7FA8)
        "success" -> colors.success
        "warning" -> colors.warning
        "danger" -> colors.danger
        else -> colors.accent
    }
}

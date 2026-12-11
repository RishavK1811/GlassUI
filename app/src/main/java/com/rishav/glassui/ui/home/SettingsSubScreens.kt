package com.rishav.glassui.ui.home

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rishav.glassui.core.glass.AppleActionRow
import com.rishav.glassui.core.glass.AppleHairlineDivider
import com.rishav.glassui.core.glass.AppleIcons
import com.rishav.glassui.core.glass.AppleSegmentedControl
import com.rishav.glassui.core.glass.AppleSettingsGroup
import com.rishav.glassui.core.glass.AppleSettingsRow
import com.rishav.glassui.core.glass.AppleSettingsToggleRow
import com.rishav.glassui.core.glass.AppleSliderRow
import com.rishav.glassui.core.glass.AppleSubScreenScaffold
import com.rishav.glassui.core.system.SystemPopupController
import com.rishav.glassui.feature.island.IslandConfig
import com.rishav.glassui.feature.island.IslandCustomConfig
import com.rishav.glassui.feature.island.IslandNotificationListener
import com.rishav.glassui.feature.island.IslandPreferences
import com.rishav.glassui.feature.island.IslandPreviewState
import com.rishav.glassui.ui.theme.AppleColors
import kotlin.math.roundToInt

private const val ADB_GRANT_CMD =
    "adb shell pm grant com.rishav.glassui android.permission.WRITE_SECURE_SETTINGS"

@Immutable
internal data class PermissionStatus(
    val notificationAccess: Boolean,
    val accessibilityService: Boolean,
    val batteryUnrestricted: Boolean,
)

@Immutable
private data class IslandPreset(
    val label: String,
    val offsetX: Int,
    val offsetY: Int,
    val pillWidth: Int,
    val pillHeight: Int,
)

private val PositionPresets = listOf(
    IslandPreset(label = "Compact", offsetX = 0, offsetY = 8, pillWidth = 96, pillHeight = 30),
    IslandPreset(label = "Standard", offsetX = 0, offsetY = 8, pillWidth = 120, pillHeight = 34),
    IslandPreset(label = "Wide", offsetX = 0, offsetY = 10, pillWidth = 176, pillHeight = 38),
)

@Composable
internal fun IslandLayoutScreen(
    context: Context,
    config: IslandConfig,
    preferences: IslandPreferences,
    onBack: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val activePreviewState by preferences.forcedPreviewState.collectAsStateWithLifecycle()
    val expandedMode by preferences.expandedPositionMode.collectAsStateWithLifecycle()
    val expandedX by preferences.expandedOffsetXDp.collectAsStateWithLifecycle()
    val expandedY by preferences.expandedOffsetYDp.collectAsStateWithLifecycle()
    val previewExpanded by preferences.previewExpandedOverride.collectAsStateWithLifecycle()
    val custom = config.customConfig

    DisposableEffect(Unit) {
        onDispose {
            preferences.setForcedPreviewState(null)
            preferences.setPreviewExpandedOverride(false)
        }
    }

    AppleSubScreenScaffold(
        title = "Island Layout Studio",
        onBack = onBack,
        trailingAction = {
            val resetInteraction = remember { MutableInteractionSource() }
            Text(
                text = "Reset",
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = AppleColors.Blue,
                modifier = Modifier
                    .clickable(
                        interactionSource = resetInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            preferences.resetToIosDefault()
                        },
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        },
    ) {
        item(key = "sizeModeGroup") {
            AppleSettingsGroup(title = "DYNAMIC ISLAND SIZE MODE") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Size Mode",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = AppleColors.LabelPrimary,
                        maxLines = 1,
                    )
                    AppleSegmentedControl(
                        options = IslandCustomConfig.SIZE_MODE_OPTIONS,
                        isSelected = { mode -> custom.sizeMode == mode },
                        labelFor = { mode ->
                            when (mode) {
                                IslandCustomConfig.SIZE_MODE_IOS_DEFAULT -> "iOS Default"
                                IslandCustomConfig.SIZE_MODE_SLIM -> "Slim"
                                else -> "Custom"
                            }
                        },
                        onSelect = { mode ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            preferences.updateCustomConfig(sizeMode = mode)
                        },
                    )
                }
            }
        }

        item(key = "livePreviewGroup") {
            AppleSettingsGroup(title = "LIVE PREVIEW STATE") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Show Temporary Overlay Preview",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = AppleColors.LabelPrimary,
                        maxLines = 1,
                    )
                    val previewModes = listOf(
                        IslandPreviewState.NONE,
                        IslandPreviewState.IDLE,
                        IslandPreviewState.COMPACT,
                        IslandPreviewState.EXPANDED,
                        IslandPreviewState.VOLUME,
                    )
                    AppleSegmentedControl(
                        options = previewModes,
                        isSelected = { p -> (activePreviewState ?: IslandPreviewState.NONE) == p },
                        labelFor = { p ->
                            when (p) {
                                IslandPreviewState.NONE -> "Off"
                                IslandPreviewState.IDLE -> "Idle"
                                IslandPreviewState.COMPACT -> "Compact"
                                IslandPreviewState.EXPANDED -> "Expanded"
                                IslandPreviewState.VOLUME -> "Volume"
                            }
                        },
                        onSelect = { p ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            preferences.setForcedPreviewState(if (p == IslandPreviewState.NONE) null else p)
                        },
                    )
                }
            }
        }

        item(key = "expandedCardPositionGroup") {
            AppleSettingsGroup(title = "EXPANDED CARD POSITION (CAMERA AVOIDANCE)") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Expanded Position Mode",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            color = AppleColors.LabelPrimary,
                        )
                        Text(
                            text = "Reset",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = AppleColors.Blue,
                            modifier = Modifier.clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                preferences.resetExpandedPosition()
                            },
                        )
                    }
                    val positionModes = listOf(
                        IslandPreferences.EXPANDED_POSITION_MODE_ON_CAMERA,
                        IslandPreferences.EXPANDED_POSITION_MODE_BELOW_CAMERA,
                        IslandPreferences.EXPANDED_POSITION_MODE_CUSTOM,
                    )
                    AppleSegmentedControl(
                        options = positionModes,
                        isSelected = { mode -> expandedMode == mode },
                        labelFor = { mode ->
                            when (mode) {
                                IslandPreferences.EXPANDED_POSITION_MODE_ON_CAMERA -> "On Camera"
                                IslandPreferences.EXPANDED_POSITION_MODE_BELOW_CAMERA -> "Below Punch-Hole"
                                else -> "Custom Offset"
                            }
                        },
                        onSelect = { mode ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            preferences.setExpandedPositionMode(mode)
                        },
                    )
                }
                AppleHairlineDivider(hasLeadingIcon = false)
                AppleSettingsToggleRow(
                    title = "Preview Expanded Position",
                    checked = previewExpanded,
                    onCheckedChange = { preferences.setPreviewExpandedOverride(it) },
                )
                if (expandedMode == IslandPreferences.EXPANDED_POSITION_MODE_CUSTOM || expandedMode == IslandPreferences.EXPANDED_POSITION_MODE_BELOW_CAMERA) {
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Expanded Vertical Offset (Y)",
                        value = expandedY,
                        range = IslandPreferences.EXPANDED_OFFSET_Y_RANGE,
                        valueText = if (expandedY > 0) "+${expandedY.roundToInt()} dp" else "${expandedY.roundToInt()} dp",
                        onValueChange = {
                            preferences.setPreviewExpandedOverride(true)
                            preferences.setExpandedOffsetY(it)
                        },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Expanded Horizontal Offset (X)",
                        value = expandedX,
                        range = IslandPreferences.EXPANDED_OFFSET_X_RANGE,
                        valueText = if (expandedX > 0) "+${expandedX.roundToInt()} dp" else "${expandedX.roundToInt()} dp",
                        onValueChange = {
                            preferences.setPreviewExpandedOverride(true)
                            preferences.setExpandedOffsetX(it)
                        },
                    )
                }
            }
        }

        if (custom.sizeMode == IslandCustomConfig.SIZE_MODE_CUSTOM) {
            item(key = "customDimensionsGroup") {
                AppleSettingsGroup(title = "CUSTOM DIMENSIONS & CORNERS") {
                    AppleSliderWithStepRow(
                        label = "Idle Width",
                        value = custom.idleWidthDp,
                        range = IslandCustomConfig.IDLE_WIDTH_RANGE,
                        valueText = "${custom.idleWidthDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(idleWidthDp = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Pill Height",
                        value = custom.idleHeightDp,
                        range = IslandCustomConfig.IDLE_HEIGHT_RANGE,
                        valueText = "${custom.idleHeightDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(idleHeightDp = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Active / Compact Width",
                        value = custom.compactWidthDp,
                        range = IslandCustomConfig.COMPACT_WIDTH_RANGE,
                        valueText = "${custom.compactWidthDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(compactWidthDp = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Expanded Width",
                        value = custom.expandedWidthDp,
                        range = IslandCustomConfig.EXPANDED_WIDTH_RANGE,
                        valueText = "${custom.expandedWidthDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(expandedWidthDp = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Expanded Height",
                        value = custom.expandedHeightDp,
                        range = IslandCustomConfig.EXPANDED_HEIGHT_RANGE,
                        valueText = "${custom.expandedHeightDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(expandedHeightDp = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Volume HUD Width",
                        value = custom.volumeWidthDp,
                        range = IslandCustomConfig.VOLUME_WIDTH_RANGE,
                        valueText = "${custom.volumeWidthDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(volumeWidthDp = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSettingsToggleRow(
                        title = "Auto Pill Corners",
                        checked = custom.autoCornerRadius,
                        onCheckedChange = { preferences.updateCustomConfig(autoCornerRadius = it) },
                    )
                    if (!custom.autoCornerRadius) {
                        AppleHairlineDivider(hasLeadingIcon = false)
                        AppleSliderWithStepRow(
                            label = "Corner Radius",
                            value = custom.cornerRadiusDp,
                            range = IslandCustomConfig.CORNER_RADIUS_RANGE,
                            valueText = "${custom.cornerRadiusDp.roundToInt()} dp",
                            onValueChange = { preferences.updateCustomConfig(cornerRadiusDp = it) },
                            enabled = !custom.autoCornerRadius,
                        )
                    }
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Horizontal Offset (X)",
                        value = custom.offsetXDp,
                        range = IslandCustomConfig.OFFSET_X_RANGE,
                        valueText = if (custom.offsetXDp > 0) "+${custom.offsetXDp.roundToInt()} dp" else "${custom.offsetXDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(offsetXDp = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = false)
                    AppleSliderWithStepRow(
                        label = "Vertical Offset (Y)",
                        value = custom.offsetYDp,
                        range = IslandCustomConfig.OFFSET_Y_RANGE,
                        valueText = if (custom.offsetYDp > 0) "+${custom.offsetYDp.roundToInt()} dp" else "${custom.offsetYDp.roundToInt()} dp",
                        onValueChange = { preferences.updateCustomConfig(offsetYDp = it) },
                    )
                }
            }
        }

        item(key = "presetsPosition") {
            AppleSettingsGroup(title = "PRESETS & POSITION") {
                AppleSegmentedControl(
                    options = PositionPresets,
                    isSelected = { preset ->
                        config.offsetX == preset.offsetX &&
                            config.offsetY == preset.offsetY &&
                            config.pillWidth == preset.pillWidth &&
                            config.pillHeight == preset.pillHeight
                    },
                    labelFor = { it.label },
                    onSelect = { preset ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        preferences.update(
                            offsetX = preset.offsetX,
                            offsetY = preset.offsetY,
                            pillWidth = preset.pillWidth,
                            pillHeight = preset.pillHeight,
                        )
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        item(key = "resetDefaultGroup") {
            AppleSettingsGroup {
                AppleActionRow(
                    title = "Reset to iOS Default",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        preferences.resetToIosDefault()
                    },
                )
            }
        }

        item(key = "testPreview") {
            AppleSettingsGroup {
                AppleActionRow(
                    title = "Send Test Notification",
                    onClick = {
                        if (!IslandNotificationListener.triggerLocalTestNotification()) {
                            Toast.makeText(
                                context,
                                "Enable Accessibility Service to preview Island",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            }
        }

        item(key = "motionBehavior") {
            AppleSettingsGroup(title = "MOTION & BEHAVIOR") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Animation Speed",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = AppleColors.LabelPrimary,
                        maxLines = 1,
                    )
                    AppleSegmentedControl(
                        options = IslandConfig.ANIMATION_SPEED_OPTIONS,
                        isSelected = { it == config.animationSpeed },
                        labelFor = { it },
                        onSelect = { speed ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            preferences.update(animationSpeed = speed)
                        },
                    )
                }
                AppleHairlineDivider(hasLeadingIcon = false)
                AppleSettingsToggleRow(
                    title = "Hide When Idle",
                    checked = config.hideWhenIdle,
                    icon = AppleIcons.EyeOff,
                    iconColor = AppleColors.Gray,
                    onCheckedChange = { preferences.update(hideWhenIdle = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Invert Swipe Direction",
                    checked = config.invertSwipe,
                    icon = AppleIcons.Swap,
                    iconColor = AppleColors.Indigo,
                    onCheckedChange = { preferences.update(invertSwipe = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Battery-Saver Waveform (Static)",
                    checked = config.staticWaveform,
                    icon = AppleIcons.Waveform,
                    iconColor = AppleColors.Purple,
                    onCheckedChange = { preferences.update(staticWaveform = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = false)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Landscape Mode",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            color = AppleColors.LabelPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = when (config.landscapeBehavior) {
                                IslandConfig.LANDSCAPE_TOP_CENTER -> "Pinned at top center in horizontal view"
                                IslandConfig.LANDSCAPE_HIDE -> "Hidden during fullscreen games & videos"
                                else -> "Automatically wraps physical camera cutout"
                            },
                            fontSize = 12.sp,
                            color = AppleColors.LabelSecondary,
                            maxLines = 2,
                        )
                    }
                    AppleSegmentedControl(
                        options = IslandConfig.LANDSCAPE_BEHAVIOR_OPTIONS,
                        isSelected = { it == config.landscapeBehavior },
                        labelFor = { mode ->
                            when (mode) {
                                IslandConfig.LANDSCAPE_FOLLOW_CAMERA -> "Camera"
                                IslandConfig.LANDSCAPE_TOP_CENTER -> "Top"
                                else -> "Hide"
                            }
                        },
                        onSelect = { mode ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val targetPosMode = if (mode == IslandConfig.LANDSCAPE_TOP_CENTER) {
                                IslandPreferences.LANDSCAPE_POSITION_TOP
                            } else {
                                IslandPreferences.LANDSCAPE_POSITION_CAMERA
                            }
                            preferences.setLandscapePositionMode(targetPosMode)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleSliderWithStepRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = if (enabled) AppleColors.LabelPrimary else AppleColors.LabelSecondary.copy(alpha = 0.5f),
            )
            Text(
                text = valueText,
                fontSize = 15.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = if (enabled) AppleColors.Blue else AppleColors.LabelSecondary.copy(alpha = 0.5f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(AppleColors.SurfaceElevated)
                    .clickable(enabled = enabled && value > range.start) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChange((value - 1f).coerceIn(range))
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "-",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled && value > range.start) AppleColors.LabelPrimary else AppleColors.LabelSecondary.copy(alpha = 0.3f),
                )
            }

            androidx.compose.material3.Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(AppleColors.SurfaceElevated)
                    .clickable(enabled = enabled && value < range.endInclusive) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChange((value + 1f).coerceIn(range))
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled && value < range.endInclusive) AppleColors.LabelPrimary else AppleColors.LabelSecondary.copy(alpha = 0.3f),
                )
            }
        }
    }
}

@Composable
internal fun LiveActivitiesScreen(
    config: IslandConfig,
    preferences: IslandPreferences,
    onBack: () -> Unit,
) {
    AppleSubScreenScaffold(
        title = "Live Activities",
        onBack = onBack,
    ) {
        item(key = "activeTrackers") {
            AppleSettingsGroup(
                title = "ACTIVE TRACKERS",
                footer = "All live activities are parsed strictly on-device from active notifications with zero network access.",
            ) {
                AppleSettingsToggleRow(
                    title = "Calls & VoIP",
                    checked = config.enableCalls,
                    icon = AppleIcons.Phone,
                    iconColor = AppleColors.Green,
                    onCheckedChange = { preferences.update(enableCalls = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Timers & Stopwatches",
                    checked = config.enableTimers,
                    icon = AppleIcons.Timer,
                    iconColor = AppleColors.Orange,
                    onCheckedChange = { preferences.update(enableTimers = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Rides & Deliveries",
                    checked = config.enableRidesDelivery,
                    icon = AppleIcons.Car,
                    iconColor = AppleColors.Teal,
                    onCheckedChange = { preferences.update(enableRidesDelivery = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Maps Navigation",
                    checked = config.enableNavigation,
                    icon = AppleIcons.NavArrow,
                    iconColor = AppleColors.Blue,
                    onCheckedChange = { preferences.update(enableNavigation = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Live Downloads",
                    checked = config.enableDownloads,
                    icon = AppleIcons.Download,
                    iconColor = AppleColors.Indigo,
                    onCheckedChange = { preferences.update(enableDownloads = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Companion Split-Bubble",
                    checked = config.enableSplitBubble,
                    icon = AppleIcons.SplitBubble,
                    iconColor = AppleColors.Purple,
                    onCheckedChange = { preferences.update(enableSplitBubble = it) },
                )
            }
        }
    }
}

@Composable
internal fun SystemIdleScreen(
    config: IslandConfig,
    preferences: IslandPreferences,
    onBack: () -> Unit,
) {
    AppleSubScreenScaffold(
        title = "System & Idle",
        onBack = onBack,
    ) {
        item(key = "systemEvents") {
            AppleSettingsGroup(title = "SYSTEM EVENTS") {
                AppleSettingsToggleRow(
                    title = "Bluetooth & Audio Devices",
                    checked = config.enableAudioEvents,
                    icon = AppleIcons.Bluetooth,
                    iconColor = AppleColors.Blue,
                    onCheckedChange = { preferences.update(enableAudioEvents = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Low Battery & Saver",
                    checked = config.enableBatteryEvents,
                    icon = AppleIcons.LowBattery,
                    iconColor = AppleColors.Red,
                    onCheckedChange = { preferences.update(enableBatteryEvents = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Flashlight Indicator",
                    checked = config.enableFlashlightEvent,
                    icon = AppleIcons.Flashlight,
                    iconColor = AppleColors.Orange,
                    onCheckedChange = { preferences.update(enableFlashlightEvent = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Recording, Hotspot & VPN",
                    checked = config.enableSystemBadges,
                    icon = AppleIcons.Radar,
                    iconColor = AppleColors.Teal,
                    onCheckedChange = { preferences.update(enableSystemBadges = it) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Unlock Animation",
                    checked = config.enableUnlockAnimation,
                    icon = AppleIcons.Unlock,
                    iconColor = AppleColors.Green,
                    onCheckedChange = { preferences.update(enableUnlockAnimation = it) },
                )
            }
        }

        item(key = "offlineIdlePill") {
            AppleSettingsGroup(
                title = "OFFLINE IDLE PILL",
                footer = "Off gives lowest battery drain. Enabled widgets refresh strictly once per minute with zero background polling.",
            ) {
                AppleSettingsToggleRow(
                    title = "Show Offline Idle Pill",
                    checked = config.enableIdleWidgets,
                    icon = AppleIcons.PillWidget,
                    iconColor = AppleColors.Purple,
                    onCheckedChange = { preferences.update(enableIdleWidgets = it) },
                )
                if (config.enableIdleWidgets) {
                    AppleHairlineDivider(hasLeadingIcon = true)
                    AppleSettingsToggleRow(
                        title = "Clock & Date",
                        checked = config.enableIdleClock,
                        icon = AppleIcons.Clock,
                        iconColor = AppleColors.Blue,
                        onCheckedChange = { preferences.update(enableIdleClock = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = true)
                    AppleSettingsToggleRow(
                        title = "Battery Level",
                        checked = config.enableIdleBattery,
                        icon = AppleIcons.BoltBattery,
                        iconColor = AppleColors.Green,
                        onCheckedChange = { preferences.update(enableIdleBattery = it) },
                    )
                    AppleHairlineDivider(hasLeadingIcon = true)
                    AppleSettingsToggleRow(
                        title = "Next Alarm",
                        checked = config.enableIdleAlarm,
                        icon = AppleIcons.Alarm,
                        iconColor = AppleColors.Orange,
                        onCheckedChange = { preferences.update(enableIdleAlarm = it) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrivacySecurityScreen(
    context: Context,
    config: IslandConfig,
    blockedCount: Int,
    hasWriteSecureSettings: Boolean,
    isPopupHidden: Boolean,
    preferences: IslandPreferences,
    onOpenBlocklist: () -> Unit,
    onPopupStateChanged: (hasPermission: Boolean, isHidden: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var showAdbUnlockDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onPopupStateChanged(
            SystemPopupController.hasPermission(context),
            SystemPopupController.isSystemPopupHidden(context),
        )
    }

    AppleSubScreenScaffold(
        title = "Privacy & Security",
        onBack = onBack,
    ) {
        item(key = "appLockPrivacy") {
            AppleSettingsGroup(
                title = "APP & LOCK-SCREEN PRIVACY",
                footer = "When Hide Completely on Lock Screen is off, music controls stay interactive while notifications show only the app icon and redacted text.",
            ) {
                AppleSettingsRow(
                    title = "Privacy Blocklist",
                    valueText = "$blockedCount hidden",
                    icon = AppleIcons.Shield,
                    iconColor = AppleColors.Indigo,
                    onClick = onOpenBlocklist,
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsToggleRow(
                    title = "Hide Completely on Lock Screen",
                    checked = config.hideCompletelyOnLockScreen,
                    icon = AppleIcons.Lock,
                    iconColor = AppleColors.Blue,
                    onCheckedChange = { preferences.update(hideCompletelyOnLockScreen = it) },
                )
            }
        }

        item(key = "systemPopups") {
            AppleSettingsGroup(title = "SYSTEM POP-UPS") {
                val popupSubtitle = when {
                    !hasWriteSecureSettings -> "Tap switch to unlock 1-time setup"
                    isPopupHidden -> "Pop-ups hidden · Control Centre only"
                    else -> "Normal system pop-ups active"
                }
                AppleSettingsToggleRow(
                    title = "Hide System Pop-ups",
                    subtitle = popupSubtitle,
                    subtitleMaxLines = 2,
                    checked = hasWriteSecureSettings && isPopupHidden,
                    icon = AppleIcons.Layers,
                    iconColor = AppleColors.Orange,
                    onCheckedChange = { newChecked ->
                        val grantedNow = SystemPopupController.hasPermission(context)
                        if (grantedNow) {
                            SystemPopupController.setSystemPopupHidden(context, newChecked, preferences)
                            onPopupStateChanged(
                                true,
                                SystemPopupController.isSystemPopupHidden(context),
                            )
                        } else {
                            onPopupStateChanged(
                                false,
                                SystemPopupController.isSystemPopupHidden(context),
                            )
                            showAdbUnlockDialog = true
                        }
                    },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsRow(
                    title = "Per-App Floating Banners",
                    icon = AppleIcons.Tune,
                    iconColor = AppleColors.Gray,
                    onClick = {
                        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
                        } else {
                            Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS
                        }
                        openSettings(context, action)
                    },
                )
            }
        }
    }

    if (showAdbUnlockDialog) {
        AdbUnlockDialog(
            onCopyCommand = {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                    ClipData.newPlainText("GlassUI ADB Grant", ADB_GRANT_CMD),
                )
                Toast.makeText(
                    context,
                    "ADB grant command copied",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onVerifyAndEnable = {
                val grantedNow = SystemPopupController.hasPermission(context)
                if (grantedNow) {
                    SystemPopupController.setSystemPopupHidden(context, true, preferences)
                    onPopupStateChanged(
                        true,
                        SystemPopupController.isSystemPopupHidden(context),
                    )
                    showAdbUnlockDialog = false
                } else {
                    onPopupStateChanged(
                        false,
                        SystemPopupController.isSystemPopupHidden(context),
                    )
                    Toast.makeText(
                        context,
                        "Permission not granted yet — run the ADB command first",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onDismiss = { showAdbUnlockDialog = false },
        )
    }
}

@Composable
private fun AdbUnlockDialog(
    onCopyCommand: () -> Unit,
    onVerifyAndEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AppleColors.SurfaceGrouped),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Unlock System Pop-up Control",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    color = AppleColors.LabelPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Android requires a 1-time ADB command so GlassUI can toggle floating banners on/off directly:",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = AppleColors.LabelSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppleColors.Background)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = ADB_GRANT_CMD,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = AppleColors.LabelPrimary,
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = AppleColors.Separator)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val copyInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clickable(
                            interactionSource = copyInteraction,
                            indication = null,
                            onClick = onCopyCommand,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Copy Command",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        color = AppleColors.Blue,
                        maxLines = 1,
                    )
                }

                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(46.dp)
                        .background(AppleColors.Separator),
                )

                val verifyInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clickable(
                            interactionSource = verifyInteraction,
                            indication = null,
                            onClick = onVerifyAndEnable,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Verify & Enable",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppleColors.Blue,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PermissionsSetupScreen(
    context: Context,
    status: PermissionStatus,
    onBack: () -> Unit,
) {
    AppleSubScreenScaffold(
        title = "Permissions",
        onBack = onBack,
    ) {
        item(key = "requiredAccess") {
            AppleSettingsGroup(title = "REQUIRED ACCESS") {
                AppleSettingsRow(
                    title = "Notification Access",
                    valueText = if (status.notificationAccess) "On" else "Off",
                    valueColor = if (status.notificationAccess) AppleColors.Green else AppleColors.LabelSecondary,
                    icon = AppleIcons.Bell,
                    iconColor = AppleColors.Red,
                    onClick = { openSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                )
                AppleHairlineDivider(hasLeadingIcon = true)
                AppleSettingsRow(
                    title = "Accessibility Service",
                    valueText = if (status.accessibilityService) "On" else "Off",
                    valueColor = if (status.accessibilityService) AppleColors.Green else AppleColors.LabelSecondary,
                    icon = AppleIcons.Accessibility,
                    iconColor = AppleColors.Blue,
                    onClick = { openSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                )
            }
        }

        item(key = "recommendedAccess") {
            AppleSettingsGroup(title = "RECOMMENDED") {
                AppleSettingsRow(
                    title = "Battery Unrestricted",
                    valueText = if (status.batteryUnrestricted) "On" else "Off",
                    valueColor = if (status.batteryUnrestricted) AppleColors.Green else AppleColors.LabelSecondary,
                    icon = AppleIcons.BoltBattery,
                    iconColor = AppleColors.Green,
                    onClick = { openSettings(context, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) },
                )
            }
        }
    }
}

private fun openSettings(
    context: Context,
    action: String,
) {
    val intent = Intent(action).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply {
                        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
            }
        }
}

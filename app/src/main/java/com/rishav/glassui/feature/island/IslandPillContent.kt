package com.rishav.glassui.feature.island

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rishav.glassui.core.glass.GlassPill
import com.rishav.glassui.core.glass.PillMorphState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin

enum class IslandTab {
    MUSIC,
    NOTIFICATION,
}

internal sealed interface IslandSlot {
    val slotId: String

    data class Call(val activity: LiveActivityState.CallActivity) : IslandSlot {
        override val slotId: String = "CALL:${activity.key}"
    }

    data class Notification(val state: IslandNotificationState) : IslandSlot {
        override val slotId: String = "NOTIF"
    }

    data class Live(val activity: LiveActivityState) : IslandSlot {
        override val slotId: String = "LIVE:${activity.key}"
    }

    data class SystemOngoing(val event: SystemEventState) : IslandSlot {
        override val slotId: String = when (event) {
            is SystemEventState.FlashlightEvent -> "SYS:FLASHLIGHT"
            is SystemEventState.SystemBadgeEvent -> "SYS:${event.type.name}"
            else -> "SYS:OTHER"
        }
    }

    data class Media(val state: IslandMediaState) : IslandSlot {
        override val slotId: String = "MEDIA"
    }
}

private sealed interface CompactSlotSnapshot {
    val contentKey: String

    data class Charging(val state: ChargingEventState) : CompactSlotSnapshot {
        override val contentKey: String = "CHARGING"
    }

    data object Unlock : CompactSlotSnapshot {
        override val contentKey: String = "UNLOCK"
    }

    data class TransientSystem(val event: SystemEventState) : CompactSlotSnapshot {
        override val contentKey: String = "SYS:$event"
    }

    data class Slot(val slot: IslandSlot) : CompactSlotSnapshot {
        override val contentKey: String = slot.slotId
    }

    data class IdleWidget(
        val snapshot: IdleWidgetSnapshot,
        val mode: IdleWidgetMode,
    ) : CompactSlotSnapshot {
        override val contentKey: String = "IDLE_WIDGET:${mode.name}"
    }

    data object Idle : CompactSlotSnapshot {
        override val contentKey: String = "IDLE"
    }
}

private sealed interface ExpandedSlotSnapshot {
    val contentKey: String

    data class Slot(val slot: IslandSlot) : ExpandedSlotSnapshot {
        override val contentKey: String = slot.slotId
    }

    data class IdleWidget(val snapshot: IdleWidgetSnapshot) : ExpandedSlotSnapshot {
        override val contentKey: String = "IDLE_WIDGET"
    }

    data object Idle : ExpandedSlotSnapshot {
        override val contentKey: String = "IDLE"
    }
}

internal fun filterTransientSystemForLock(
    event: SystemEventState?,
    isDeviceLocked: Boolean,
): SystemEventState? {
    if (event == null) return null
    if (!isDeviceLocked) return event
    return if (event is SystemEventState.LowBatteryEvent) event else null
}

internal fun filterOngoingSystemForLock(
    indicators: List<SystemEventState>,
    isDeviceLocked: Boolean,
): List<SystemEventState> {
    if (indicators.isEmpty()) return emptyList()
    if (!isDeviceLocked) return indicators
    return indicators.filterIsInstance<SystemEventState.FlashlightEvent>()
}

private val MutedArtistColor = Color(0xFF98989D)
private val MutedBodyColor = Color(0xFFAEAEB2)
private val OtpBadgeColor = Color(0xFFFBBF24)
private val ReplyInputBg = Color(0xFF141416)
private val ActionChipBg = Color(0xFF1F1F24)
private val ArtFallbackBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF283044), Color(0xFF12151E)),
)

internal const val SPLIT_BUBBLE_GAP_DP = 8
internal const val SPLIT_BUBBLE_SIZE_DP = 38
internal const val LANDSCAPE_TOP_OFFSET_DP = 8
internal const val VERTICAL_PILL_WIDTH_DP = 36
internal const val VERTICAL_IDLE_HEIGHT_DP = 88
internal const val VERTICAL_ACTIVE_HEIGHT_DP = 118
internal const val LANDSCAPE_IDLE_WIDTH_DP = 124
internal const val LANDSCAPE_IDLE_HEIGHT_DP = 34
internal const val LANDSCAPE_MAX_CARD_WIDTH_DP = 340

internal fun resolveOrderedIslandSlots(
    notification: IslandNotificationState?,
    liveActivities: List<LiveActivityState>,
    ongoingSystemEvents: List<SystemEventState> = emptyList(),
    media: IslandMediaState?,
    swappedPrimaryId: String?,
    landscapeAlertOnly: Boolean = false,
): List<IslandSlot> {
    val base = buildList {
        liveActivities.filterIsInstance<LiveActivityState.CallActivity>()
            .forEach { add(IslandSlot.Call(it)) }
        if (notification != null) {
            add(IslandSlot.Notification(notification))
        }
        if (!landscapeAlertOnly) {
            liveActivities.filterNot { it is LiveActivityState.CallActivity }
                .forEach { add(IslandSlot.Live(it)) }
            ongoingSystemEvents
                .filter { it.isOngoing }
                .forEach { add(IslandSlot.SystemOngoing(it)) }
            if (media != null) {
                add(IslandSlot.Media(media))
            }
        }
    }
    if (swappedPrimaryId == null || base.size < 2) return base
    val targetIndex = base.indexOfFirst { it.slotId == swappedPrimaryId }
    if (targetIndex <= 0) return base
    return buildList(base.size) {
        add(base[targetIndex])
        add(base[0])
        base.forEachIndexed { idx, slot ->
            if (idx != 0 && idx != targetIndex) add(slot)
        }
    }
}

internal fun resolveSwipeTarget(dx: Float, invertSwipe: Boolean): IslandTab {
    val swipeRight = dx > 0f
    val targetNotification = if (invertSwipe) !swipeRight else swipeRight
    return if (targetNotification) IslandTab.NOTIFICATION else IslandTab.MUSIC
}

internal fun compactMusicWidthDp(
    config: IslandConfig,
    portraitScreenWidthDp: Int = 390,
): Int {
    val resolved = config.customConfig.resolveEffective(portraitScreenWidthDp)
    return when (resolved.sizeMode) {
        IslandCustomConfig.SIZE_MODE_IOS_DEFAULT -> {
            val offset = config.pillWidth - IslandConfig.DEFAULT_PILL_WIDTH
            (206 + offset).coerceIn(170, 280)
        }
        IslandCustomConfig.SIZE_MODE_SLIM -> 180
        else -> resolved.compactWidthDp.roundToInt()
    }
}

internal fun compactMusicHeightDp(
    config: IslandConfig,
    portraitScreenWidthDp: Int = 390,
): Int {
    val resolved = config.customConfig.resolveEffective(portraitScreenWidthDp)
    return maxOf(resolved.idleHeightDp.roundToInt(), 34)
}

internal fun compactNotificationWidthDp(
    isOtp: Boolean,
    groupCount: Int = 1,
    isDeviceLocked: Boolean = false,
    config: IslandConfig? = null,
    portraitScreenWidthDp: Int = 390,
): Int {
    if (isDeviceLocked) return 184
    if (config != null) {
        val resolved = config.customConfig.resolveEffective(portraitScreenWidthDp)
        if (resolved.sizeMode == IslandCustomConfig.SIZE_MODE_CUSTOM) {
            return resolved.compactWidthDp.roundToInt()
        } else if (resolved.sizeMode == IslandCustomConfig.SIZE_MODE_SLIM) {
            return 180
        }
    }
    val base = if (isOtp) 264 else 248
    return if (groupCount > 1) base + 24 else base
}

internal fun compactNotificationHeightDp(
    config: IslandConfig,
    portraitScreenWidthDp: Int = 390,
): Int {
    val resolved = config.customConfig.resolveEffective(portraitScreenWidthDp)
    return maxOf(resolved.idleHeightDp.roundToInt(), 34)
}

internal fun compactSlotWidthDp(
    slot: IslandSlot?,
    config: IslandConfig,
    isDeviceLocked: Boolean = false,
    portraitScreenWidthDp: Int = 390,
): Int = when (slot) {
    is IslandSlot.Call -> compactLiveWidthDp(slot.activity, isDeviceLocked)
    is IslandSlot.Notification -> compactNotificationWidthDp(
        isOtp = slot.state.isOtp,
        groupCount = slot.state.groupCount,
        isDeviceLocked = isDeviceLocked,
        config = config,
        portraitScreenWidthDp = portraitScreenWidthDp,
    )
    is IslandSlot.Live -> compactLiveWidthDp(slot.activity, isDeviceLocked)
    is IslandSlot.SystemOngoing -> compactSystemEventWidthDp(slot.event)
    is IslandSlot.Media -> compactMusicWidthDp(config, portraitScreenWidthDp)
    null -> config.customConfig.resolveEffective(portraitScreenWidthDp).idleWidthDp.roundToInt()
}

internal fun compactSlotHeightDp(
    slot: IslandSlot?,
    config: IslandConfig,
    portraitScreenWidthDp: Int = 390,
): Int {
    val resolved = config.customConfig.resolveEffective(portraitScreenWidthDp)
    val baseH = resolved.idleHeightDp.roundToInt()
    return when (slot) {
        is IslandSlot.Call,
        is IslandSlot.Live,
        is IslandSlot.SystemOngoing,
        is IslandSlot.Notification -> maxOf(baseH, 34)
        is IslandSlot.Media -> compactMusicHeightDp(config, portraitScreenWidthDp)
        null -> baseH
    }
}

internal fun landscapeMaxCardWidthDp(screenWidthDp: Int): Int =
    minOf(LANDSCAPE_MAX_CARD_WIDTH_DP, (screenWidthDp * 0.58f).roundToInt()).coerceAtLeast(220)

internal fun horizontalCollapsedWidthDp(
    slot: IslandSlot?,
    config: IslandConfig,
    isDeviceLocked: Boolean,
    isLandscape: Boolean,
    maxLandscapeWidthDp: Int,
    portraitScreenWidthDp: Int = 390,
): Int {
    val resolved = config.customConfig.resolveEffective(portraitScreenWidthDp)
    val base = when (slot) {
        is IslandSlot.Call -> compactLiveWidthDp(slot.activity, isDeviceLocked)
        is IslandSlot.Notification -> {
            val raw = compactNotificationWidthDp(
                isOtp = slot.state.isOtp,
                groupCount = slot.state.groupCount,
                isDeviceLocked = isDeviceLocked,
                config = config,
                portraitScreenWidthDp = portraitScreenWidthDp,
            )
            if (isLandscape && !isDeviceLocked) {
                maxOf(raw, minOf(312, maxLandscapeWidthDp))
            } else {
                raw
            }
        }
        is IslandSlot.Live -> compactLiveWidthDp(slot.activity, isDeviceLocked)
        is IslandSlot.SystemOngoing -> compactSystemEventWidthDp(slot.event)
        is IslandSlot.Media -> compactMusicWidthDp(config, portraitScreenWidthDp)
        null -> if (isLandscape) LANDSCAPE_IDLE_WIDTH_DP else resolved.idleWidthDp.roundToInt()
    }
    return if (isLandscape) base.coerceAtMost(maxLandscapeWidthDp) else base
}

internal fun horizontalCollapsedHeightDp(
    slot: IslandSlot?,
    config: IslandConfig,
    isLandscape: Boolean,
    portraitScreenWidthDp: Int = 390,
): Int {
    if (!isLandscape) return compactSlotHeightDp(slot, config, portraitScreenWidthDp)
    return when (slot) {
        is IslandSlot.Call,
        is IslandSlot.Live,
        is IslandSlot.SystemOngoing,
        is IslandSlot.Notification -> maxOf(config.pillHeight, 38)
        is IslandSlot.Media -> 36
        null -> LANDSCAPE_IDLE_HEIGHT_DP
    }
}

internal fun isOnCameraPortraitExpanded(
    isLandscape: Boolean,
    expandedPositionMode: String,
): Boolean = !isLandscape && expandedPositionMode == IslandPreferences.EXPANDED_POSITION_MODE_ON_CAMERA

internal fun portraitExpandedWidthDp(
    config: IslandConfig,
    screenWidthDp: Int,
): Int {
    val maxSafeWidth = (screenWidthDp - 24).coerceAtMost(388).coerceAtLeast(160)
    val resolved = config.customConfig.resolveEffective(screenWidthDp)
    return if (resolved.sizeMode == IslandCustomConfig.SIZE_MODE_CUSTOM) {
        resolved.expandedWidthDp.roundToInt().coerceIn(160, maxSafeWidth)
    } else {
        maxSafeWidth
    }
}

internal fun resolveExpandedCardHeightDp(
    primarySlot: IslandSlot?,
    hasIdleWidget: Boolean,
    config: IslandConfig,
    isDeviceLocked: Boolean,
    isLandscape: Boolean,
    expandedPositionMode: String,
    portraitScreenWidthDp: Int,
    imagePreviewExpanded: Boolean,
    replyActiveForCurrent: Boolean,
    hasNotifAndMusic: Boolean,
    forcedPreviewState: IslandPreviewState?,
): Int {
    val resolvedCustom = config.customConfig.resolveEffective(portraitScreenWidthDp)
    val effExpandedHeight = resolvedCustom.expandedHeightDp.roundToInt()
    val onCamera = isOnCameraPortraitExpanded(isLandscape, expandedPositionMode)
    val extraExternalTop = if (onCamera) 12 else 0
    if (forcedPreviewState == IslandPreviewState.EXPANDED) {
        return maxOf(effExpandedHeight, if (onCamera) 194 else 186)
    }
    return when (primarySlot) {
        is IslandSlot.Call -> expandedLiveHeightDp(primarySlot.activity, isDeviceLocked) + extraExternalTop
        is IslandSlot.Live -> expandedLiveHeightDp(primarySlot.activity, isDeviceLocked) + extraExternalTop
        is IslandSlot.Notification -> if (isDeviceLocked) {
            if (onCamera) 114 else 104
        } else {
            val base = if (onCamera) 120 else 108
            val groupRow = if (primarySlot.state.groupCount > 1) 32 else 0
            val expandedPic = if (primarySlot.state.picture != null && imagePreviewExpanded) 136 else 0
            val actionsOrReply = when {
                replyActiveForCurrent -> 52
                primarySlot.state.actions.isNotEmpty() -> 40
                else -> 0
            }
            val dots = if (hasNotifAndMusic) 16 else 0
            (base + groupRow + expandedPic + actionsOrReply + dots)
                .coerceAtLeast(if (onCamera) 124 else 114)
        }
        is IslandSlot.SystemOngoing -> expandedSystemEventHeightDp() + extraExternalTop
        is IslandSlot.Media -> if (onCamera) 194 else 186
        null -> if (hasIdleWidget) {
            expandedIdleWidgetHeightDp(config) + extraExternalTop
        } else {
            maxOf(effExpandedHeight, if (onCamera) 128 else 116)
        }
    }
}

@Composable
fun IslandPillContent(
    config: IslandConfig,
    expanded: Boolean,
    activeTab: IslandTab,
    slideDirection: Int = 1,
    isScreenOn: Boolean = true,
    isDeviceLocked: Boolean = false,
    isLandscape: Boolean = false,
    isLandscapeAlertOnly: Boolean = false,
    anchorEdge: IslandAnchorEdge = IslandAnchorEdge.TOP_CENTER,
    isVerticalSidePill: Boolean = false,
    anchorCornerOffsetYDp: Int = 0,
    landscapeScreenWidthDp: Int = 0,
    portraitFullWidthDp: Int = 0,
    isUnlockAnimating: Boolean = false,
    touchPhysics: IslandTouchPhysics = IslandTouchPhysics(),
    charging: ChargingEventState? = null,
    transientSystemEvent: SystemEventState? = null,
    ongoingSystemEvents: List<SystemEventState> = emptyList(),
    notification: IslandNotificationState? = null,
    liveActivities: List<LiveActivityState> = emptyList(),
    media: IslandMediaState? = null,
    idleWidget: IdleWidgetSnapshot? = null,
    idleWidgetMode: IdleWidgetMode = IdleWidgetMode.CLOCK,
    swappedPrimarySlotId: String? = null,
    activeReplyTarget: ActiveReplyTarget? = null,
    drafts: Map<String, String> = emptyMap(),
    forcedPreviewState: IslandPreviewState? = null,
    isWindowSecureApplied: Boolean = false,
    expandedPositionMode: String = IslandPreferences.DEFAULT_EXPANDED_POSITION_MODE,
    collapsedShiftXDp: Dp = 0.dp,
    collapsedShiftYDp: Dp = 0.dp,
    expandedShiftXDp: Dp = 0.dp,
    expandedShiftYDp: Dp = 0.dp,
    displayRotation: Int = android.view.Surface.ROTATION_0,
    landscapePositionMode: String = IslandPreferences.DEFAULT_LANDSCAPE_POSITION_MODE,
    onImagePreviewExpandedChanged: (Boolean) -> Unit = {},
    onCollapseAnimationSettled: () -> Unit = {},
    onToggleExpanded: () -> Unit = {},
    onCollapse: () -> Unit = {},
    onSelectTab: (IslandTab) -> Unit = {},
    onHorizontalSwipe: (Float) -> Unit = {},
    onSwapSplitBubble: () -> Unit = {},
    onToggleTorchOff: () -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSeek: (Long) -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    onOpenNotification: () -> Unit = {},
    onDismissNotification: () -> Unit = {},
    onOpenNotificationShade: () -> Unit = {},
    onSelectGroupedNotification: (Int) -> Unit = {},
    onTriggerNotificationAction: (String, IslandNotificationAction) -> Unit = { _, _ -> },
    onTriggerLiveAction: (IslandNotificationAction) -> Unit = {},
    onOpenLiveActivity: (LiveActivityState) -> Unit = {},
    onUpdateReplyDraft: (String, String) -> Unit = { _, _ -> },
    onSendReply: () -> Unit = {},
    onCancelReply: (Boolean) -> Unit = {},
) {
    if (isDeviceLocked && config.hideCompletelyOnLockScreen) return
    if (isLandscape && config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE) return

    val previewNotif = remember {
        IslandNotificationState(
            key = "preview_notif_key",
            packageName = "com.rishav.glassui",
            appName = "GlassUI",
            title = "Dynamic Island",
            text = "Custom Size Mode Active",
            isOtp = false,
            appIcon = null,
            contentIntent = null,
            groupCount = 1,
        )
    }
    val previewMedia = remember {
        IslandMediaState(
            title = "Dynamic Island",
            artist = "GlassUI Custom Size",
            albumArt = null,
            isPlaying = true,
            packageName = "com.rishav.glassui",
            accentColorArgb = 0xFF0A84FF.toInt(),
        )
    }
    val previewVolume = remember {
        SystemEventState.VolumeEvent(
            streamType = android.media.AudioManager.STREAM_MUSIC,
            currentVolume = 11,
            maxVolume = 15,
            isMuted = false,
        )
    }

    val effectiveNotification = when (forcedPreviewState) {
        IslandPreviewState.COMPACT -> previewNotif
        else -> notification
    }
    val effectiveMedia = when (forcedPreviewState) {
        IslandPreviewState.EXPANDED -> previewMedia
        else -> media
    }
    val effectiveTransientSystem = when (forcedPreviewState) {
        IslandPreviewState.VOLUME -> previewVolume
        else -> filterTransientSystemForLock(transientSystemEvent, isDeviceLocked)
    }
    val effectiveExpanded = when (forcedPreviewState) {
        IslandPreviewState.EXPANDED -> true
        IslandPreviewState.COMPACT, IslandPreviewState.IDLE, IslandPreviewState.VOLUME -> false
        else -> expanded
    }
    val renderSensitiveText = isWindowSecureApplied || forcedPreviewState != null

    val effectiveAnchorEdge = if (isVerticalSidePill) anchorEdge else IslandAnchorEdge.TOP_CENTER
    val outerAlignment = when (effectiveAnchorEdge) {
        IslandAnchorEdge.LEFT_CUTOUT -> Alignment.CenterStart
        IslandAnchorEdge.RIGHT_CUTOUT -> Alignment.CenterEnd
        IslandAnchorEdge.TOP_CENTER -> Alignment.TopCenter
    }
    val anchorTransformOrigin = when (effectiveAnchorEdge) {
        IslandAnchorEdge.LEFT_CUTOUT -> TransformOrigin(0.0f, 0.5f)
        IslandAnchorEdge.RIGHT_CUTOUT -> TransformOrigin(1.0f, 0.5f)
        IslandAnchorEdge.TOP_CENTER -> TransformOrigin(0.5f, 0.0f)
    }
    val haptic = LocalHapticFeedback.current
    val visibleOngoingSystem = if (isLandscapeAlertOnly) {
        emptyList()
    } else {
        filterOngoingSystemForLock(ongoingSystemEvents, isDeviceLocked)
    }
    val orderedSlots = resolveOrderedIslandSlots(
        notification = effectiveNotification,
        liveActivities = liveActivities,
        ongoingSystemEvents = visibleOngoingSystem,
        media = effectiveMedia,
        swappedPrimaryId = swappedPrimarySlotId,
        landscapeAlertOnly = isLandscapeAlertOnly,
    )
    val primarySlot = orderedSlots.firstOrNull()
    val secondarySlot = orderedSlots.getOrNull(1)
    val hasActiveCall = primarySlot is IslandSlot.Call ||
        liveActivities.any { it is LiveActivityState.CallActivity && it.isIncoming }

    val isShowingCharging = charging != null && !effectiveExpanded
    val isShowingUnlock = !isShowingCharging &&
        !isLandscapeAlertOnly &&
        isUnlockAnimating &&
        !isDeviceLocked &&
        !effectiveExpanded
    val isShowingTransientSystem = !isShowingCharging &&
        !isShowingUnlock &&
        !hasActiveCall &&
        effectiveTransientSystem != null &&
        !effectiveExpanded

    val isBlockingBanner = isShowingCharging || isShowingUnlock || isShowingTransientSystem
    val showSplitBubble = config.enableSplitBubble &&
        !isLandscapeAlertOnly &&
        !effectiveExpanded &&
        !isBlockingBanner &&
        secondarySlot != null
    val hasNotifAndMusic = !isLandscapeAlertOnly && effectiveNotification != null && effectiveMedia != null

    val activeLive = when (primarySlot) {
        is IslandSlot.Call -> primarySlot.activity
        is IslandSlot.Live -> primarySlot.activity
        else -> null
    }
    val activeNotif = (primarySlot as? IslandSlot.Notification)?.state
    val activeSystemOngoing = (primarySlot as? IslandSlot.SystemOngoing)?.event
    val activeMedia = (primarySlot as? IslandSlot.Media)?.state
    val visibleIdleWidget = if (!isLandscapeAlertOnly && !isDeviceLocked && (config.enableIdleWidgets || forcedPreviewState == IslandPreviewState.IDLE)) {
        idleWidget ?: IdleWidgetSnapshot("12:00", "Mon, Jan 1", 100, null, false)
    } else {
        null
    }

    val isShowingNotification = !isBlockingBanner && activeNotif != null
    val isShowingLive = !isBlockingBanner && activeLive != null
    val isShowingSystemOngoing = !isBlockingBanner && activeSystemOngoing != null
    val isShowingMedia = !isBlockingBanner && activeMedia != null
    val isShowingIdleWidget = !isBlockingBanner && primarySlot == null && visibleIdleWidget != null
    val hidden = !isBlockingBanner &&
        primarySlot == null &&
        visibleIdleWidget == null &&
        (isLandscapeAlertOnly || (config.hideWhenIdle && forcedPreviewState == null)) &&
        !effectiveExpanded

    val morphState = when {
        hidden -> PillMorphState.HIDDEN
        isShowingCharging -> PillMorphState.COMPACT_CHARGING
        isShowingUnlock -> PillMorphState.COMPACT_UNLOCK
        isShowingTransientSystem -> PillMorphState.COMPACT_SYSTEM_EVENT
        isShowingLive && effectiveExpanded -> PillMorphState.EXPANDED_LIVE
        isShowingLive -> PillMorphState.COMPACT_LIVE
        isShowingNotification && effectiveExpanded -> PillMorphState.EXPANDED_NOTIFICATION
        isShowingNotification -> PillMorphState.COMPACT_NOTIFICATION
        isShowingSystemOngoing && effectiveExpanded -> PillMorphState.EXPANDED_SYSTEM_EVENT
        isShowingSystemOngoing -> PillMorphState.COMPACT_SYSTEM_EVENT
        isShowingMedia && effectiveExpanded -> PillMorphState.EXPANDED_MEDIA
        isShowingMedia -> PillMorphState.COMPACT_MEDIA
        isShowingIdleWidget && effectiveExpanded -> PillMorphState.EXPANDED_IDLE_WIDGET
        isShowingIdleWidget -> PillMorphState.COMPACT_IDLE_WIDGET
        effectiveExpanded -> PillMorphState.EXPANDED_IDLE
        else -> PillMorphState.COMPACT_IDLE
    }

    var cachedCharging by remember { mutableStateOf(charging) }
    if (charging != null) {
        cachedCharging = charging
    }
    LaunchedEffect(charging) {
        if (charging == null && cachedCharging != null) {
            delay(220L)
            cachedCharging = null
        }
    }

    var cachedTransientSystem by remember { mutableStateOf(effectiveTransientSystem) }
    if (effectiveTransientSystem != null) {
        cachedTransientSystem = effectiveTransientSystem
    }
    LaunchedEffect(effectiveTransientSystem) {
        if (effectiveTransientSystem == null && cachedTransientSystem != null) {
            delay(220L)
            cachedTransientSystem = null
        }
    }

    var imagePreviewExpanded by remember(activeNotif?.key) { mutableStateOf(false) }
    LaunchedEffect(imagePreviewExpanded, effectiveExpanded, activeNotif?.key) {
        onImagePreviewExpandedChanged(effectiveExpanded && imagePreviewExpanded)
    }
    val replyActiveForCurrent = !isDeviceLocked &&
        activeNotif != null &&
        activeReplyTarget?.notificationKey == activeNotif.key

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentAlignment = outerAlignment,
    ) {
        val screenWidthDp = maxWidth
        val portraitScreenWidthDp = if (portraitFullWidthDp > 0) {
            portraitFullWidthDp
        } else {
            LocalConfiguration.current.screenWidthDp
        }
        val resolvedCustom = config.customConfig.resolveEffective(portraitScreenWidthDp)

        val effIdleWidth = resolvedCustom.idleWidthDp.dp
        val effIdleHeight = resolvedCustom.idleHeightDp.dp
        val effCompactWidth = resolvedCustom.compactWidthDp.dp
        val effVolumeWidth = resolvedCustom.volumeWidthDp.dp

        val configScreenWidthDp = portraitScreenWidthDp.dp
        val fullLandscapeWidthDp = when {
            landscapeScreenWidthDp > 0 -> landscapeScreenWidthDp.dp
            else -> maxOf(screenWidthDp, configScreenWidthDp)
        }
        val maxLandscapeCardIntDp = landscapeMaxCardWidthDp(fullLandscapeWidthDp.value.roundToInt())
        val expandedWidth = if (isLandscape) {
            minOf(LANDSCAPE_MAX_CARD_WIDTH_DP.dp, fullLandscapeWidthDp * 0.58f)
                .coerceAtMost(screenWidthDp)
                .coerceAtLeast(minOf(220.dp, screenWidthDp))
        } else {
            portraitExpandedWidthDp(config, portraitScreenWidthDp).dp
        }
        val chargingWidth = 256.dp.coerceAtMost((screenWidthDp - 28.dp).coerceAtLeast(160.dp))

        val isVerticalIdle = isVerticalSidePill &&
            !isShowingCharging &&
            !isShowingUnlock &&
            !isShowingTransientSystem &&
            primarySlot == null &&
            !isShowingIdleWidget

        val collapsedWidth = if (isVerticalSidePill) {
            VERTICAL_PILL_WIDTH_DP.dp
        } else {
            when {
                isShowingCharging || (hidden && cachedCharging != null) -> chargingWidth
                isShowingUnlock -> UNLOCK_PILL_WIDTH_DP.dp
                isShowingTransientSystem -> effectiveTransientSystem?.let {
                    if (it is SystemEventState.VolumeEvent) effVolumeWidth else effCompactWidth
                } ?: effIdleWidth
                primarySlot != null -> horizontalCollapsedWidthDp(
                    slot = primarySlot,
                    config = config,
                    isDeviceLocked = isDeviceLocked,
                    isLandscape = isLandscape,
                    maxLandscapeWidthDp = maxLandscapeCardIntDp,
                    portraitScreenWidthDp = portraitScreenWidthDp,
                ).dp
                isShowingIdleWidget -> if (isLandscape) minOf(effIdleWidth, maxLandscapeCardIntDp.dp) else effIdleWidth
                hidden && cachedTransientSystem != null -> effIdleWidth
                else -> if (isLandscape) minOf(effIdleWidth, maxLandscapeCardIntDp.dp) else effIdleWidth
            }
        }
        val collapsedHeight = if (isVerticalSidePill) {
            if (isVerticalIdle) VERTICAL_IDLE_HEIGHT_DP.dp else VERTICAL_ACTIVE_HEIGHT_DP.dp
        } else {
            when {
                isShowingCharging || (hidden && cachedCharging != null) -> maxOf(effIdleHeight, 34.dp)
                isShowingUnlock -> UNLOCK_PILL_HEIGHT_DP.dp
                isShowingTransientSystem -> maxOf(effIdleHeight, 30.dp)
                primarySlot != null -> horizontalCollapsedHeightDp(
                    slot = primarySlot,
                    config = config,
                    isLandscape = isLandscape,
                    portraitScreenWidthDp = portraitScreenWidthDp,
                ).dp
                isShowingIdleWidget -> if (isLandscape) 36.dp else effIdleHeight
                else -> if (isLandscape) LANDSCAPE_IDLE_HEIGHT_DP.dp else effIdleHeight
            }
        }

        val expandedHeight = resolveExpandedCardHeightDp(
            primarySlot = primarySlot,
            hasIdleWidget = isShowingIdleWidget,
            config = config,
            isDeviceLocked = isDeviceLocked,
            isLandscape = isLandscape,
            expandedPositionMode = expandedPositionMode,
            portraitScreenWidthDp = portraitScreenWidthDp,
            imagePreviewExpanded = imagePreviewExpanded,
            replyActiveForCurrent = replyActiveForCurrent,
            hasNotifAndMusic = hasNotifAndMusic,
            forcedPreviewState = forcedPreviewState,
        ).dp
        val expandedCorner = 42.dp

        val canCycleIdleModes = isShowingIdleWidget && IdleWidgetTracker.resolveEnabledModes(config).size > 1
        val canSwipeHoriz = orderedSlots.size >= 2 ||
            (activeNotif?.groupCount ?: 1) > 1 ||
            canCycleIdleModes

        val animSpeed = config.animationSpeed
        val expandWidthSpec = remember(animSpeed) { IslandMotion.expandWidthDpSpring(animSpeed) }
        val expandHeightSpec = remember(animSpeed) { IslandMotion.expandHeightDpSpring(animSpeed) }
        val expandCornerSpec = remember(animSpeed) { IslandMotion.expandCornerDpSpring(animSpeed) }
        val collapseWidthSpec = remember(animSpeed) { IslandMotion.collapseWidthDpSpring(animSpeed) }
        val collapseHeightSpec = remember(animSpeed) { IslandMotion.collapseHeightDpSpring(animSpeed) }
        val collapseCornerSpec = remember(animSpeed) { IslandMotion.collapseCornerDpSpring(animSpeed) }
        val collapseFloatSpec = remember(animSpeed) { IslandMotion.collapseFloatSpring(animSpeed) }
        val revealFloatSpec = remember(animSpeed) { IslandMotion.revealFloatSpring(animSpeed) }
        val slideOffsetSpec = remember(animSpeed) { IslandMotion.revealIntOffsetSpring(animSpeed) }
        val metaballSpec = remember(animSpeed) { IslandMotion.metaballSpring(animSpeed) }
        val pulseSpec = remember(animSpeed) { IslandMotion.pulseSpring(animSpeed) }

        val pulseScaleX = remember { Animatable(1f) }
        val pulseScaleY = remember { Animatable(1f) }
        val currentNotifSeq = if (isShowingNotification && activeNotif != null) activeNotif.alertSequenceId else -1L
        var lastSeenNotifSeq by remember { mutableLongStateOf(-1L) }
        LaunchedEffect(currentNotifSeq) {
            val prevSeq = lastSeenNotifSeq
            lastSeenNotifSeq = currentNotifSeq
            if (currentNotifSeq > 0L && prevSeq > 0L && currentNotifSeq > prevSeq) {
                coroutineScope {
                    launch {
                        pulseScaleX.animateTo(
                            targetValue = 1.045f,
                            animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
                        )
                        pulseScaleX.animateTo(1f, animationSpec = pulseSpec)
                    }
                    launch {
                        pulseScaleY.animateTo(
                            targetValue = 1.055f,
                            animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
                        )
                        pulseScaleY.animateTo(1f, animationSpec = pulseSpec)
                    }
                }
            } else if (pulseScaleX.value != 1f || pulseScaleY.value != 1f) {
                coroutineScope {
                    launch { pulseScaleX.animateTo(1f, animationSpec = pulseSpec) }
                    launch { pulseScaleY.animateTo(1f, animationSpec = pulseSpec) }
                }
            }
        }

        val pressScaleXState = animateFloatAsState(
            targetValue = if (touchPhysics.isPressed && !effectiveExpanded) 1.045f else 1f,
            animationSpec = IslandMotion.jellySpring,
            label = "jellyScaleX",
        )
        val pressScaleYState = animateFloatAsState(
            targetValue = if (touchPhysics.isPressed && !effectiveExpanded) 1.075f else 1f,
            animationSpec = IslandMotion.jellySpring,
            label = "jellyScaleY",
        )
        val pullXState = animateFloatAsState(
            targetValue = if (!effectiveExpanded) touchPhysics.dragX else 0f,
            animationSpec = IslandMotion.jellySpring,
            label = "jellyPullX",
        )
        val pullYState = animateFloatAsState(
            targetValue = if (!effectiveExpanded) touchPhysics.dragY else 0f,
            animationSpec = IslandMotion.jellySpring,
            label = "jellyPullY",
        )

        var retainedSecondarySlot by remember { mutableStateOf(secondarySlot) }
        if (showSplitBubble) {
            retainedSecondarySlot = secondarySlot
        }
        var allowSplitSeparation by remember { mutableStateOf(showSplitBubble) }
        var prevExpandedForSplit by remember { mutableStateOf(effectiveExpanded) }
        LaunchedEffect(effectiveExpanded, showSplitBubble) {
            val collapsingFromExpanded = prevExpandedForSplit && !effectiveExpanded
            prevExpandedForSplit = effectiveExpanded
            if (!showSplitBubble) {
                allowSplitSeparation = false
            } else if (collapsingFromExpanded) {
                allowSplitSeparation = false
                delay(160L)
                allowSplitSeparation = true
            } else {
                allowSplitSeparation = true
            }
        }
        val separationState = animateFloatAsState(
            targetValue = if (showSplitBubble && allowSplitSeparation) 1f else 0f,
            animationSpec = metaballSpec,
            label = "metaballSeparation",
        )
        LaunchedEffect(showSplitBubble) {
            if (!showSplitBubble && retainedSecondarySlot != null) {
                snapshotFlow { separationState.value }.first { it <= 0.01f }
                retainedSecondarySlot = null
            }
        }

        val isSideAnchored = effectiveAnchorEdge != IslandAnchorEdge.TOP_CENTER
        val effectiveOffsetX = if (isLandscape) 0 else (config.offsetX + resolvedCustom.offsetXDp.roundToInt())
        val effectiveOffsetY = if (isLandscape) 0 else (config.offsetY + resolvedCustom.offsetYDp.roundToInt())

        if (effectiveExpanded) {
            val backdropInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = backdropInteraction,
                        indication = null,
                        onClick = onCollapse,
                    ),
            )
        }

        val containerModifier = if (isSideAnchored) {
            if (!effectiveExpanded && anchorCornerOffsetYDp != 0) {
                Modifier.offset { IntOffset(0, anchorCornerOffsetYDp.dp.roundToPx()) }
            } else {
                Modifier
            }
        } else {
            Modifier
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = containerModifier,
                contentAlignment = if (isSideAnchored) outerAlignment else Alignment.Center,
            ) {
                val compactTarget: CompactSlotSnapshot = when {
                    isShowingCharging -> cachedCharging?.let { CompactSlotSnapshot.Charging(it) }
                        ?: CompactSlotSnapshot.Idle
                    isShowingUnlock -> CompactSlotSnapshot.Unlock
                    isShowingTransientSystem -> effectiveTransientSystem?.let {
                        CompactSlotSnapshot.TransientSystem(it)
                    } ?: CompactSlotSnapshot.Idle
                    primarySlot != null -> CompactSlotSnapshot.Slot(primarySlot)
                    isShowingIdleWidget -> visibleIdleWidget?.let {
                        CompactSlotSnapshot.IdleWidget(it, idleWidgetMode)
                    } ?: CompactSlotSnapshot.Idle
                    else -> CompactSlotSnapshot.Idle
                }

                val liveExpandedTarget: ExpandedSlotSnapshot = when {
                    primarySlot != null -> ExpandedSlotSnapshot.Slot(primarySlot)
                    visibleIdleWidget != null -> ExpandedSlotSnapshot.IdleWidget(visibleIdleWidget)
                    else -> ExpandedSlotSnapshot.Idle
                }
                var retainedExpandedTarget by remember { mutableStateOf(liveExpandedTarget) }
                var retainedExpandedHeight by remember { mutableStateOf(expandedHeight) }
                var retainedExpandedCorner by remember { mutableStateOf(expandedCorner) }
                if (effectiveExpanded) {
                    retainedExpandedTarget = liveExpandedTarget
                    retainedExpandedHeight = expandedHeight
                    retainedExpandedCorner = expandedCorner
                }
                LaunchedEffect(effectiveExpanded) {
                    if (!effectiveExpanded) {
                        delay(220L)
                        if (!effectiveExpanded) {
                            retainedExpandedTarget = ExpandedSlotSnapshot.Idle
                        }
                    }
                }
                val effectiveExpandedTarget = if (effectiveExpanded) liveExpandedTarget else retainedExpandedTarget
                val effectiveExpandedHeight = if (effectiveExpanded) expandedHeight else retainedExpandedHeight
                val effectiveExpandedCorner = if (effectiveExpanded) expandedCorner else retainedExpandedCorner

                val customCornerDp = resolvedCustom.cornerRadiusDp.dp
                val autoCorner = resolvedCustom.autoCornerRadius
                val useOnCameraTopPadding = isOnCameraPortraitExpanded(isLandscape, expandedPositionMode)

                val expandedContentProgress by animateFloatAsState(
                    targetValue = if (effectiveExpanded) 1f else 0f,
                    animationSpec = if (effectiveExpanded) {
                        tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing)
                    } else {
                        tween(durationMillis = 180, easing = FastOutLinearInEasing)
                    },
                    label = "expandedContentCrossFade",
                )
                val collapsedContentProgress by animateFloatAsState(
                    targetValue = if (effectiveExpanded) 0f else 1f,
                    animationSpec = if (effectiveExpanded) {
                        tween(durationMillis = 180, easing = FastOutLinearInEasing)
                    } else {
                        tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing)
                    },
                    label = "collapsedContentCrossFade",
                )

                val renderMainPill: @Composable () -> Unit = {
                    GlassPill(
                        morphState = morphState,
                        collapsedWidth = collapsedWidth,
                        collapsedHeight = collapsedHeight,
                        expandedWidth = expandedWidth,
                        expandedHeight = effectiveExpandedHeight,
                        expandedCornerRadius = if (autoCorner) effectiveExpandedCorner else customCornerDp,
                        customCornerRadiusDp = customCornerDp,
                        autoCornerRadius = autoCorner,
                        collapsedShiftXDp = collapsedShiftXDp,
                        collapsedShiftYDp = collapsedShiftYDp,
                        expandedShiftXDp = expandedShiftXDp,
                        expandedShiftYDp = expandedShiftYDp,
                        applySlotOpticalGraphics = false,
                        isVerticalSidePill = isVerticalSidePill,
                        anchorEdge = effectiveAnchorEdge,
                        displayRotation = displayRotation,
                        landscapePositionMode = landscapePositionMode,
                        onCollapseAnimationSettled = onCollapseAnimationSettled,
                        canSwipeHorizontal = canSwipeHoriz,
                        modifier = Modifier.graphicsLayer {
                            transformOrigin = anchorTransformOrigin
                            scaleX = pulseScaleX.value
                            scaleY = pulseScaleY.value
                    },
                    expandWidthDpSpec = expandWidthSpec,
                    expandHeightDpSpec = expandHeightSpec,
                    expandCornerDpSpec = expandCornerSpec,
                    collapseWidthDpSpec = collapseWidthSpec,
                    collapseHeightDpSpec = collapseHeightSpec,
                    collapseCornerDpSpec = collapseCornerSpec,
                    collapseFloatSpec = collapseFloatSpec,
                    revealFloatSpec = revealFloatSpec,
                    pressScaleXProvider = { pressScaleXState.value },
                    pressScaleYProvider = { pressScaleYState.value },
                    pullXProvider = { pullXState.value },
                    pullYProvider = { pullYState.value },
                    contentTransformOrigin = anchorTransformOrigin,
                    onClick = {
                        when (morphState) {
                            PillMorphState.COMPACT_CHARGING,
                            PillMorphState.COMPACT_UNLOCK,
                            -> Unit
                            PillMorphState.COMPACT_SYSTEM_EVENT -> if (isShowingSystemOngoing) {
                                onToggleExpanded()
                            }
                            PillMorphState.EXPANDED_NOTIFICATION -> if (!isDeviceLocked && !replyActiveForCurrent) {
                                onOpenNotification()
                            }
                            PillMorphState.EXPANDED_LIVE -> if (!isDeviceLocked) {
                                activeLive?.let(onOpenLiveActivity)
                            }
                            PillMorphState.EXPANDED_IDLE_WIDGET,
                            PillMorphState.EXPANDED_SYSTEM_EVENT,
                            -> onCollapse()
                            else -> onToggleExpanded()
                        }
                    },
                    onSwipeUp = {
                        if (morphState == PillMorphState.EXPANDED_NOTIFICATION && !isDeviceLocked) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismissNotification()
                        } else {
                            onCollapse()
                        }
                    },
                    onSwipeDown = {
                        if (!isDeviceLocked) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenNotificationShade()
                        }
                    },
                    onHorizontalSwipe = onHorizontalSwipe,
                    collapsedContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = collapsedContentProgress.coerceIn(0f, 1f)
                                    alpha = p
                                    val s = 0.88f + 0.12f * p
                                    scaleX = s
                                    scaleY = s
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isVerticalSidePill) {
                                VerticalBezelPillContent(
                                    target = compactTarget,
                                    isScreenOn = isScreenOn,
                                    isDeviceLocked = isDeviceLocked,
                                    staticWaveform = config.staticWaveform,
                                )
                            } else {
                                AnimatedContent(
                                    targetState = compactTarget,
                                    contentKey = { it.contentKey },
                                    transitionSpec = {
                                        val dir = if (slideDirection >= 0) 1 else -1
                                        val enterTransition = if (targetState is CompactSlotSnapshot.Idle) {
                                            fadeIn(tween(durationMillis = 180, easing = FastOutSlowInEasing))
                                        } else {
                                            fadeIn(
                                                tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing),
                                            ) + scaleIn(
                                                tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing),
                                                initialScale = 0.88f,
                                                transformOrigin = anchorTransformOrigin,
                                            )
                                        }
                                        val exitTransition = if (targetState is CompactSlotSnapshot.Idle) {
                                            fadeOut(
                                                tween(durationMillis = 180, easing = FastOutLinearInEasing),
                                            ) + scaleOut(
                                                tween(durationMillis = 180, easing = FastOutLinearInEasing),
                                                targetScale = 0.88f,
                                                transformOrigin = anchorTransformOrigin,
                                            )
                                        } else {
                                            fadeOut(
                                                tween(durationMillis = 180, easing = FastOutLinearInEasing),
                                            ) + scaleOut(
                                                tween(durationMillis = 180, easing = FastOutLinearInEasing),
                                                targetScale = 0.88f,
                                            )
                                        }
                                        if (initialState !is CompactSlotSnapshot.Idle &&
                                            targetState !is CompactSlotSnapshot.Idle &&
                                            initialState.contentKey != targetState.contentKey
                                        ) {
                                            (enterTransition + slideInHorizontally(slideOffsetSpec) { w -> -dir * (w / 3) }) togetherWith
                                                (exitTransition + slideOutHorizontally(slideOffsetSpec) { w -> dir * (w / 3) })
                                        } else {
                                            enterTransition togetherWith exitTransition
                                        }
                                    },
                                    label = "compactSlotSlide",
                                ) { target ->
                                    when (target) {
                                        is CompactSlotSnapshot.Charging -> ChargingPillContent(state = target.state)
                                        CompactSlotSnapshot.Unlock -> UnlockAnimationPillContent()
                                        is CompactSlotSnapshot.TransientSystem -> CollapsedSystemEventPill(event = target.event)
                                        is CompactSlotSnapshot.Slot -> when (val slot = target.slot) {
                                            is IslandSlot.Call -> CollapsedLiveActivityPill(
                                                activity = slot.activity,
                                                isScreenOn = isScreenOn,
                                                isDeviceLocked = isDeviceLocked,
                                            )
                                            is IslandSlot.Live -> CollapsedLiveActivityPill(
                                                activity = slot.activity,
                                                isScreenOn = isScreenOn,
                                                isDeviceLocked = isDeviceLocked,
                                            )
                                            is IslandSlot.SystemOngoing -> CollapsedSystemEventPill(
                                                event = slot.event,
                                            )
                                            is IslandSlot.Notification -> NotificationCrossGlide(
                                                notification = slot.state,
                                            ) { notifItem, animateInitialReveal ->
                                                CollapsedNotificationBody(
                                                    notification = notifItem,
                                                    isDeviceLocked = isDeviceLocked,
                                                    renderSensitiveText = renderSensitiveText,
                                                    animateInitialReveal = animateInitialReveal,
                                                )
                                            }
                                            is IslandSlot.Media -> CollapsedMediaBody(
                                                media = slot.state,
                                                isScreenOn = isScreenOn,
                                                staticWaveform = config.staticWaveform,
                                            )
                                        }
                                        is CompactSlotSnapshot.IdleWidget -> CollapsedIdleWidgetPill(
                                            snapshot = target.snapshot,
                                            mode = target.mode,
                                            config = config,
                                        )
                                        CompactSlotSnapshot.Idle -> Unit
                                    }
                                }
                            }
                        }
                    },
                    expandedContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = expandedContentProgress.coerceIn(0f, 1f)
                                    alpha = p
                                    transformOrigin = anchorTransformOrigin
                                    val s = 0.88f + 0.12f * p
                                    scaleX = s
                                    scaleY = s
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedContent(
                                targetState = effectiveExpandedTarget,
                                contentKey = { it.contentKey },
                                transitionSpec = {
                                    val dir = if (slideDirection >= 0) 1 else -1
                                    (fadeIn(tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing)) +
                                        scaleIn(tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing), initialScale = 0.88f) +
                                        slideInHorizontally(slideOffsetSpec) { w -> -dir * (w / 3) }) togetherWith
                                        (fadeOut(tween(durationMillis = 180, easing = FastOutLinearInEasing)) +
                                            scaleOut(
                                                tween(durationMillis = 180, easing = FastOutLinearInEasing),
                                                targetScale = 0.88f,
                                                transformOrigin = TransformOrigin(0.5f, 0.0f),
                                            ) +
                                            slideOutHorizontally(slideOffsetSpec) { w -> dir * (w / 3) })
                                },
                                label = "expandedTabSlide",
                            ) { target ->
                                when (target) {
                                    is ExpandedSlotSnapshot.Slot -> when (val slot = target.slot) {
                                        is IslandSlot.Call -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(top = if (useOnCameraTopPadding) 12.dp else 0.dp),
                                        ) {
                                            ExpandedLiveActivityCard(
                                                activity = slot.activity,
                                                isScreenOn = isScreenOn,
                                                isDeviceLocked = isDeviceLocked,
                                                onAction = onTriggerLiveAction,
                                                onOpen = { onOpenLiveActivity(slot.activity) },
                                                onCollapse = onCollapse,
                                            )
                                        }

                                        is IslandSlot.Live -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(top = if (useOnCameraTopPadding) 12.dp else 0.dp),
                                        ) {
                                            ExpandedLiveActivityCard(
                                                activity = slot.activity,
                                                isScreenOn = isScreenOn,
                                                isDeviceLocked = isDeviceLocked,
                                                onAction = onTriggerLiveAction,
                                                onOpen = { onOpenLiveActivity(slot.activity) },
                                                onCollapse = onCollapse,
                                            )
                                        }

                                        is IslandSlot.SystemOngoing -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(top = if (useOnCameraTopPadding) 12.dp else 0.dp),
                                        ) {
                                            ExpandedSystemEventCard(
                                                event = slot.event,
                                                isDeviceLocked = isDeviceLocked,
                                                onTurnTorchOff = onToggleTorchOff,
                                                onCollapse = onCollapse,
                                            )
                                        }

                                        is IslandSlot.Notification -> NotificationCrossGlide(
                                            notification = slot.state,
                                        ) { notifItem, animateInitialReveal ->
                                            val itemReplyActive = !isDeviceLocked &&
                                                activeReplyTarget?.notificationKey == notifItem.key
                                            ExpandedNotificationBody(
                                                notification = notifItem,
                                                isDeviceLocked = isDeviceLocked,
                                                renderSensitiveText = renderSensitiveText,
                                                topContentPadding = if (useOnCameraTopPadding) 24.dp else 13.dp,
                                                lockedTopContentPadding = if (useOnCameraTopPadding) 24.dp else 14.dp,
                                                imagePreviewExpanded = imagePreviewExpanded,
                                                onToggleImagePreview = { imagePreviewExpanded = !imagePreviewExpanded },
                                                replyActive = itemReplyActive,
                                                replyDraft = if (isDeviceLocked) "" else drafts[notifItem.key].orEmpty(),
                                                showPageDots = hasNotifAndMusic && liveActivities.isEmpty(),
                                                animationSpeed = animSpeed,
                                                animateInitialReveal = animateInitialReveal,
                                                onSelectTab = onSelectTab,
                                                onOpen = onOpenNotification,
                                                onSelectGrouped = onSelectGroupedNotification,
                                                onTriggerAction = { action ->
                                                    onTriggerNotificationAction(notifItem.key, action)
                                                },
                                                onUpdateDraft = { text ->
                                                    onUpdateReplyDraft(notifItem.key, text)
                                                },
                                                onSendReply = onSendReply,
                                                onCancelReply = onCancelReply,
                                            )
                                        }

                                        is IslandSlot.Media -> ExpandedMediaBody(
                                            media = slot.state,
                                            expanded = expanded,
                                            isScreenOn = isScreenOn,
                                            isDeviceLocked = isDeviceLocked,
                                            staticWaveform = config.staticWaveform,
                                            topContentPadding = if (useOnCameraTopPadding) 24.dp else 16.dp,
                                            showPageDots = hasNotifAndMusic && liveActivities.isEmpty(),
                                            onSelectTab = onSelectTab,
                                            onSeek = onSeek,
                                            onOpenPlayer = onOpenPlayer,
                                            onSkipPrevious = onSkipPrevious,
                                            onTogglePlayPause = onTogglePlayPause,
                                            onSkipNext = onSkipNext,
                                        )
                                    }

                                    is ExpandedSlotSnapshot.IdleWidget -> Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = if (useOnCameraTopPadding) 12.dp else 0.dp),
                                    ) {
                                        ExpandedIdleWidgetCard(
                                            snapshot = target.snapshot,
                                            config = config,
                                        )
                                    }

                                    ExpandedSlotSnapshot.Idle -> ExpandedIdleBody(
                                        topContentPadding = if (useOnCameraTopPadding) 24.dp else 0.dp,
                                    )
                                }
                            }
                        }
                    },
                )
            }

            val bubbleSlot = retainedSecondarySlot
            val density = LocalDensity.current
            val bubbleSizePx = with(density) { SPLIT_BUBBLE_SIZE_DP.dp.roundToPx() }
            val gapPx = with(density) { SPLIT_BUBBLE_GAP_DP.dp.roundToPx() }
            val bubbleRadiusPx = bubbleSizePx * 0.5f
            val mainWidthPxState = remember { mutableFloatStateOf(0f) }
            val mainHeightPxState = remember { mutableFloatStateOf(0f) }
            val bubbleCenterXPxState = remember { mutableFloatStateOf(0f) }
            val bubbleCenterYPxState = remember { mutableFloatStateOf(0f) }

            // Always keep GlassPill in the same Layout slot so outer pill spring momentum is never destroyed.
            Layout(
                content = {
                    Box {
                        renderMainPill()
                    }
                    if (bubbleSlot != null) {
                        MetaballBridge(
                            separationProvider = { separationState.value },
                            mainRightXProvider = { mainWidthPxState.floatValue },
                            mainRadiusPxProvider = {
                                if (isVerticalSidePill) {
                                    mainWidthPxState.floatValue * 0.5f
                                } else {
                                    mainHeightPxState.floatValue * 0.5f
                                }
                            },
                            bubbleCenterXProvider = { bubbleCenterXPxState.floatValue },
                            bubbleRadiusPxProvider = { bubbleRadiusPx },
                            isVertical = isVerticalSidePill,
                            mainBottomYProvider = { mainHeightPxState.floatValue },
                            bubbleCenterYProvider = { bubbleCenterYPxState.floatValue },
                        )
                        CompanionSplitBubble(
                            slot = bubbleSlot,
                            isDeviceLocked = isDeviceLocked,
                            separationProvider = { separationState.value },
                            pullXProvider = { pullXState.value * 0.3f },
                            pullYProvider = { pullYState.value * 0.3f },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwapSplitBubble()
                            },
                        )
                    }
                },
            ) { measurables, constraints ->
                val pillPlaceable = measurables[0].measure(
                    constraints.copy(minWidth = 0, minHeight = 0),
                )
                val pillW = pillPlaceable.width
                val pillH = pillPlaceable.height
                mainWidthPxState.floatValue = pillW.toFloat()
                mainHeightPxState.floatValue = pillH.toFloat()

                if (measurables.size < 3) {
                    layout(pillW, pillH) {
                        pillPlaceable.placeRelative(0, 0)
                    }
                } else if (isVerticalSidePill) {
                    val sep = separationState.value
                    val extraPy = ((gapPx + bubbleSizePx) * sep).roundToInt().coerceAtLeast(0)
                    val totalW = maxOf(pillW, bubbleSizePx)
                    val totalH = (pillH + extraPy).coerceAtLeast(pillH)

                    val bubbleY = pillH - bubbleSizePx + (bubbleSizePx + gapPx) * sep
                    bubbleCenterYPxState.floatValue = bubbleY + bubbleRadiusPx

                    val bridgePlaceable = measurables[1].measure(Constraints.fixed(totalW, totalH))
                    val bubblePlaceable = measurables[2].measure(Constraints.fixed(bubbleSizePx, bubbleSizePx))

                    layout(totalW, totalH) {
                        bridgePlaceable.placeRelative(0, 0)
                        bubblePlaceable.placeRelative(
                            x = (totalW - bubbleSizePx) / 2,
                            y = bubbleY.roundToInt(),
                        )
                        pillPlaceable.placeRelative(
                            x = (totalW - pillW) / 2,
                            y = 0,
                        )
                    }
                } else {
                    val sep = separationState.value
                    val extraPx = ((gapPx + bubbleSizePx) * sep).roundToInt().coerceAtLeast(0)
                    val totalW = (pillW + extraPx).coerceAtLeast(pillW)
                    val totalH = maxOf(pillH, bubbleSizePx)

                    val bubbleX = pillW - bubbleSizePx + (bubbleSizePx + gapPx) * sep
                    bubbleCenterXPxState.floatValue = bubbleX + bubbleRadiusPx

                    val bridgePlaceable = measurables[1].measure(Constraints.fixed(totalW, totalH))
                    val bubblePlaceable = measurables[2].measure(Constraints.fixed(bubbleSizePx, bubbleSizePx))

                    layout(totalW, totalH) {
                        bridgePlaceable.placeRelative(0, 0)
                        bubblePlaceable.placeRelative(
                            x = bubbleX.roundToInt(),
                            y = (totalH - bubbleSizePx) / 2,
                        )
                        pillPlaceable.placeRelative(
                            x = 0,
                            y = (totalH - pillH) / 2,
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
private fun NotificationCrossGlide(
    notification: IslandNotificationState,
    content: @Composable (notification: IslandNotificationState, animateInitialReveal: Boolean) -> Unit,
) {
    var hasRenderedFirst by remember { mutableStateOf(false) }
    val glidePx = with(LocalDensity.current) { 10.dp.roundToPx() }
    AnimatedContent(
        targetState = notification,
        contentKey = { "${it.alertSequenceId}|${it.key}" },
        transitionSpec = {
            val enter = slideInVertically(
                animationSpec = tween(durationMillis = 280, delayMillis = 65, easing = FastOutSlowInEasing),
                initialOffsetY = { glidePx },
            ) + scaleIn(
                animationSpec = tween(durationMillis = 280, delayMillis = 65, easing = FastOutSlowInEasing),
                initialScale = 0.86f,
            ) + fadeIn(
                animationSpec = tween(durationMillis = 280, delayMillis = 65, easing = FastOutSlowInEasing),
            )
            val exit = slideOutVertically(
                animationSpec = tween(durationMillis = 140, easing = FastOutLinearInEasing),
                targetOffsetY = { -glidePx },
            ) + scaleOut(
                animationSpec = tween(durationMillis = 140, easing = FastOutLinearInEasing),
                targetScale = 0.92f,
            ) + fadeOut(
                animationSpec = tween(durationMillis = 140, easing = FastOutLinearInEasing),
            )
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "notificationCrossGlide",
    ) { item ->
        val animateInitialReveal = remember(item.alertSequenceId, item.key) { !hasRenderedFirst }
        LaunchedEffect(Unit) {
            hasRenderedFirst = true
        }
        content(item, animateInitialReveal)
    }
}

@Composable
private fun CompanionSplitBubble(
    slot: IslandSlot,
    isDeviceLocked: Boolean,
    separationProvider: () -> Float,
    pullXProvider: () -> Float,
    pullYProvider: () -> Float,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(SPLIT_BUBBLE_SIZE_DP.dp)
            .graphicsLayer {
                val sep = separationProvider()
                val clamped = sep.coerceIn(0f, 1f)
                val scale = 0.80f + 0.20f * clamped
                scaleX = scale
                scaleY = scale
                alpha = (clamped * 5f).coerceIn(0f, 1f)
                translationX = pullXProvider()
                translationY = pullYProvider()
                clip = true
                shape = CircleShape
            }
            .background(Color.Black)
            .border(0.5.dp, Color.White.copy(alpha = 0.04f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (slot) {
            is IslandSlot.Call -> SplitBubbleLiveIcon(slot.activity, isDeviceLocked)
            is IslandSlot.Live -> SplitBubbleLiveIcon(slot.activity, isDeviceLocked)
            is IslandSlot.SystemOngoing -> SplitBubbleSystemEventIcon(slot.event)
            is IslandSlot.Notification -> RoundedImageThumb(
                bitmap = slot.state.appIcon,
                size = 20.dp,
                cornerRadius = 6.dp,
            )
            is IslandSlot.Media -> RoundedImageThumb(
                bitmap = slot.state.albumArt,
                size = 22.dp,
                cornerRadius = 6.dp,
            )
        }
    }
}

@Composable
private fun CollapsedNotificationBody(
    notification: IslandNotificationState,
    isDeviceLocked: Boolean,
    renderSensitiveText: Boolean = true,
    animateInitialReveal: Boolean = true,
) {
    val revealKey = remember(notification.key, notification.groupCount, isDeviceLocked) {
        "${notification.key}|${notification.groupCount}|$isDeviceLocked"
    }
    val iconScale = if (animateInitialReveal) {
        rememberElasticIconPop(key = "${notification.key}|$isDeviceLocked").value
    } else {
        1f
    }
    val textReveal = if (animateInitialReveal) {
        rememberDelayedRevealProgress(key = revealKey, delayMs = 40L).value
    } else {
        1f
    }
    val shiftPx = with(LocalDensity.current) { 6.dp.toPx() }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isDeviceLocked) {
            RoundedImageThumb(
                bitmap = notification.appIcon,
                size = 20.dp,
                cornerRadius = 6.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (notification.isMessaging) "New message" else "New alert",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    alpha = textReveal
                    translationY = (1f - textReveal) * shiftPx
                },
            )
            return@Row
        }

        RoundedImageThumb(
            bitmap = notification.appIcon,
            size = 22.dp,
            cornerRadius = 6.dp,
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    alpha = textReveal
                    translationY = (1f - textReveal) * shiftPx
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (notification.isOtp) {
                Text(
                    text = notification.appName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = OtpBadgeColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "Sensitive Alert ••••",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OtpBadgeColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            } else {
                Text(
                    text = if (renderSensitiveText) notification.title else "",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (notification.text.isNotBlank()) {
                    Text(
                        text = if (renderSensitiveText) notification.text else "",
                        fontSize = 12.sp,
                        color = MutedBodyColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (notification.groupCount > 1) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "+${notification.groupCount - 1}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedNotificationBody(
    notification: IslandNotificationState,
    isDeviceLocked: Boolean,
    renderSensitiveText: Boolean = true,
    topContentPadding: Dp = 13.dp,
    lockedTopContentPadding: Dp = 14.dp,
    imagePreviewExpanded: Boolean,
    onToggleImagePreview: () -> Unit,
    replyActive: Boolean,
    replyDraft: String,
    showPageDots: Boolean,
    animationSpeed: String,
    animateInitialReveal: Boolean = true,
    onSelectTab: (IslandTab) -> Unit,
    onOpen: () -> Unit,
    onSelectGrouped: (Int) -> Unit,
    onTriggerAction: (IslandNotificationAction) -> Unit,
    onUpdateDraft: (String) -> Unit,
    onSendReply: () -> Unit,
    onCancelReply: (Boolean) -> Unit,
) {
    val iconScale = if (animateInitialReveal) {
        rememberElasticIconPop(key = "${notification.key}|$isDeviceLocked").value
    } else {
        1f
    }
    val textReveal = if (animateInitialReveal) {
        rememberDelayedRevealProgress(
            key = "${notification.key}|${notification.groupCount}|$isDeviceLocked",
            delayMs = 40L,
        ).value
    } else {
        1f
    }
    val shiftPx = with(LocalDensity.current) { 6.dp.toPx() }

    if (isDeviceLocked) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 18.dp, top = lockedTopContentPadding, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundedImageThumb(
                bitmap = notification.appIcon,
                size = 40.dp,
                cornerRadius = 11.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        alpha = textReveal
                        translationY = (1f - textReveal) * shiftPx
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (notification.isMessaging) {
                        "New message from ${notification.appName}"
                    } else {
                        "New notification from ${notification.appName}"
                    },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Unlock device to view content",
                    fontSize = 12.5.sp,
                    color = MutedBodyColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    val revealSpec = remember(animationSpeed) { IslandMotion.revealFloatSpring(animationSpeed) }
    val collapseSpec = remember(animationSpeed) { IslandMotion.collapseFloatSpring(animationSpeed) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = topContentPadding, bottom = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (notification.groupCount > 1) {
            GroupedNotificationSwitcher(
                notification = notification,
                onSelectGrouped = onSelectGrouped,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundedImageThumb(
                bitmap = notification.appIcon,
                size = 40.dp,
                cornerRadius = 11.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        alpha = textReveal
                        translationY = (1f - textReveal) * shiftPx
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (renderSensitiveText) notification.title else "",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (notification.text.isNotBlank()) {
                    Text(
                        text = if (renderSensitiveText) notification.text else "",
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        color = MutedBodyColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (notification.picture != null && !imagePreviewExpanded) {
                Image(
                    bitmap = notification.picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggleImagePreview),
                )
            } else if (notification.contentIntent != null && !replyActive) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpen),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "Open",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = notification.picture != null && imagePreviewExpanded,
            enter = fadeIn(revealSpec) + expandVertically(),
            exit = fadeOut(collapseSpec) + shrinkVertically(),
        ) {
            notification.picture?.let { picture ->
                Image(
                    bitmap = picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onToggleImagePreview),
                )
            }
        }

        if (replyActive) {
            InlineReplyRow(
                notificationKey = notification.key,
                draft = replyDraft,
                onUpdateDraft = onUpdateDraft,
                onSend = onSendReply,
                onCancel = { onCancelReply(true) },
            )
        } else if (notification.actions.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                notification.actions.forEach { action ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onTriggerAction(action) },
                        shape = RoundedCornerShape(14.dp),
                        color = ActionChipBg,
                    ) {
                        Box(
                            modifier = Modifier
                                .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = action.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (showPageDots) {
            TabIndicatorDots(activeTab = IslandTab.NOTIFICATION, onSelectTab = onSelectTab)
        }
    }
}

@Composable
private fun GroupedNotificationSwitcher(
    notification: IslandNotificationState,
    onSelectGrouped: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${notification.appName} • ${notification.selectedIndex + 1}/${notification.groupCount}",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MutedArtistColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            notification.groupedItems.forEachIndexed { index, _ ->
                val selected = index == notification.selectedIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                        )
                        .clickable { onSelectGrouped(index) }
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color.Black else Color.White,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineReplyRow(
    notificationKey: String,
    draft: String,
    onUpdateDraft: (String) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(notificationKey) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Back && event.type == KeyEventType.KeyUp) {
                    onCancel()
                    true
                } else {
                    false
                }
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ReplyInputBg)
                .border(0.5.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (draft.isEmpty()) {
                Text(
                    text = "Reply...",
                    fontSize = 13.sp,
                    color = MutedArtistColor,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = onUpdateDraft,
                singleLine = true,
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 13.sp,
                ),
                cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draft.isNotBlank()) onSend()
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }

        val canSend = draft.isNotBlank()
        Surface(
            modifier = Modifier
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(enabled = canSend, onClick = onSend),
            shape = RoundedCornerShape(18.dp),
            color = if (canSend) Color.White else Color.White.copy(alpha = 0.14f),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Send",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (canSend) Color.Black else MutedArtistColor,
                    maxLines = 1,
                )
            }
        }

        Surface(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onCancel),
            shape = CircleShape,
            color = ActionChipBg,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "✕",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CollapsedMediaBody(
    media: IslandMediaState,
    isScreenOn: Boolean,
    staticWaveform: Boolean,
) {
    val activeTint by animateColorAsState(
        targetValue = Color(media.accentColorArgb),
        animationSpec = tween(durationMillis = IslandMicroSpecs.ACCENT_TINT_MS),
        label = "collapsedMediaTint",
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundedImageThumb(
            bitmap = media.albumArt,
            size = 22.dp,
            cornerRadius = 6.dp,
        )
        Spacer(modifier = Modifier.weight(1f))
        AudioWaveform(
            isPlaying = media.isPlaying,
            isScreenOn = isScreenOn,
            staticWaveform = staticWaveform,
            color = activeTint,
            isExpanded = false,
        )
    }
}

@Composable
private fun ExpandedMediaBody(
    media: IslandMediaState,
    expanded: Boolean,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
    staticWaveform: Boolean,
    topContentPadding: Dp = 16.dp,
    showPageDots: Boolean,
    onSelectTab: (IslandTab) -> Unit,
    onSeek: (Long) -> Unit,
    onOpenPlayer: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
) {
    val activeTint by animateColorAsState(
        targetValue = Color(media.accentColorArgb),
        animationSpec = tween(durationMillis = IslandMicroSpecs.ACCENT_TINT_MS),
        label = "expandedMediaTint",
    )
    val artScale by animateFloatAsState(
        targetValue = if (media.isPlaying) {
            IslandMicroSpecs.ART_PLAYING_SCALE
        } else {
            IslandMicroSpecs.ART_PAUSED_SCALE
        },
        animationSpec = IslandMicroSpecs.artBreatheSpring,
        label = "albumArtBreathe",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 18.dp, end = 18.dp, top = topContentPadding, bottom = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundedImageThumb(
                bitmap = media.albumArt,
                size = 56.dp,
                cornerRadius = 14.dp,
                onClick = if (isDeviceLocked) null else onOpenPlayer,
                modifier = Modifier.graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                },
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = media.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (media.artist.isNotBlank()) {
                    Text(
                        text = media.artist,
                        fontSize = 13.5.sp,
                        color = MutedArtistColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AudioWaveform(
                isPlaying = media.isPlaying,
                isScreenOn = isScreenOn,
                staticWaveform = staticWaveform,
                color = activeTint,
                isExpanded = expanded,
            )
        }

        MediaScrubber(
            durationMs = media.durationMs,
            positionMs = media.positionMs,
            lastUpdateTimeMs = media.lastUpdateTimeMs,
            playbackSpeed = media.playbackSpeed,
            isPlaying = media.isPlaying,
            isExpanded = expanded,
            isScreenOn = isScreenOn,
            onSeek = onSeek,
            accentColor = activeTint,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BouncyIconButton(
                onClick = onSkipPrevious,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape),
            ) {
                SkipIcon(forward = false)
            }
            BouncyIconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape),
            ) {
                PlayPauseIcon(isPlaying = media.isPlaying)
            }
            BouncyIconButton(
                onClick = onSkipNext,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape),
            ) {
                SkipIcon(forward = true)
            }
        }

        if (showPageDots) {
            TabIndicatorDots(activeTab = IslandTab.MUSIC, onSelectTab = onSelectTab)
        }
    }
}

@Composable
private fun TabIndicatorDots(
    activeTab: IslandTab,
    onSelectTab: (IslandTab) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabDot(active = activeTab == IslandTab.MUSIC, onClick = { onSelectTab(IslandTab.MUSIC) })
        TabDot(
            active = activeTab == IslandTab.NOTIFICATION,
            onClick = { onSelectTab(IslandTab.NOTIFICATION) },
        )
    }
}

@Composable
private fun TabDot(
    active: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(width = 22.dp, height = 14.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = if (active) 12.dp else 4.dp, height = 4.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.White.copy(alpha = 0.28f)),
        )
    }
}

@Composable
private fun ExpandedIdleBody(
    topContentPadding: Dp = 0.dp,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = topContentPadding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "GlassUI Island Ready",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            color = Color.White,
            maxLines = 1,
        )
        Text(
            text = "100% offline • Tap outside to close",
            fontSize = 12.sp,
            color = MutedArtistColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun RoundedImageThumb(
    bitmap: ImageBitmap?,
    size: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val baseModifier = modifier
        .size(size)
        .clip(shape)
        .border(0.5.dp, Color.White.copy(alpha = 0.14f), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = baseModifier,
        )
    } else {
        Box(
            modifier = baseModifier.background(ArtFallbackBrush),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(size * 0.45f)) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.72f),
                    radius = this.size.minDimension * 0.24f,
                    center = Offset(this.size.width * 0.38f, this.size.height * 0.72f),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.72f),
                    start = Offset(this.size.width * 0.56f, this.size.height * 0.70f),
                    end = Offset(this.size.width * 0.56f, this.size.height * 0.18f),
                    strokeWidth = this.size.minDimension * 0.14f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun SkipIcon(forward: Boolean) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val barW = w * 0.14f
        val barX = if (forward) w - barW else 0f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(barX, h * 0.16f),
            size = Size(barW, h * 0.68f),
            cornerRadius = CornerRadius(barW / 2f),
        )
        val path = Path().apply {
            if (forward) {
                moveTo(w * 0.16f, h * 0.16f)
                lineTo(w * 0.74f, h * 0.5f)
                lineTo(w * 0.16f, h * 0.84f)
            } else {
                moveTo(w * 0.84f, h * 0.16f)
                lineTo(w * 0.26f, h * 0.5f)
                lineTo(w * 0.84f, h * 0.84f)
            }
            close()
        }
        drawPath(path = path, color = Color.White)
    }
}

@Composable
private fun PlayPauseIcon(isPlaying: Boolean) {
    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            (fadeIn(tween(160, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.75f, animationSpec = tween(170, easing = FastOutSlowInEasing)))
                .togetherWith(
                    fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                        scaleOut(targetScale = 0.75f, animationSpec = tween(110)),
                )
                .using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.Center,
        label = "playPauseFlip",
    ) { playing ->
        Canvas(modifier = Modifier.size(26.dp)) {
            val w = size.width
            val h = size.height
            if (playing) {
                val barW = w * 0.22f
                val corner = CornerRadius(barW / 2f)
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.20f, h * 0.14f),
                    size = Size(barW, h * 0.72f),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.58f, h * 0.14f),
                    size = Size(barW, h * 0.72f),
                    cornerRadius = corner,
                )
            } else {
                val path = Path().apply {
                    moveTo(w * 0.26f, h * 0.12f)
                    lineTo(w * 0.84f, h * 0.5f)
                    lineTo(w * 0.26f, h * 0.88f)
                    close()
                }
                drawPath(path = path, color = Color.White)
            }
        }
    }
}

@Composable
private fun VerticalBezelPillContent(
    target: CompactSlotSnapshot,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
    staticWaveform: Boolean,
) {
    when (target) {
        is CompactSlotSnapshot.Idle -> Box(modifier = Modifier.fillMaxSize())

        is CompactSlotSnapshot.Unlock -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            VerticalActiveDot(color = Color(0xFF30D158), size = 10.dp)
        }

        is CompactSlotSnapshot.Charging -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            VerticalBoltGlyph(color = Color(0xFF30D158), size = 16.dp)
            Text(
                text = "${target.state.level}%",
                style = TextStyle(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF30D158),
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }

        is CompactSlotSnapshot.TransientSystem -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            val accent = verticalAccentForSystemEvent(target.event)
            VerticalMicroBadge(
                text = verticalSystemLabel(target.event),
                color = accent,
            )
            VerticalActiveDot(color = accent)
        }

        is CompactSlotSnapshot.IdleWidget -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = target.snapshot.timeText,
                style = TextStyle(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Text(
                text = "${target.snapshot.batteryPercent}%",
                style = TextStyle(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF30D158),
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }

        is CompactSlotSnapshot.Slot -> Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            when (val slot = target.slot) {
                is IslandSlot.Media -> {
                    val activeTint by animateColorAsState(
                        targetValue = Color(slot.state.accentColorArgb),
                        animationSpec = tween(durationMillis = IslandMicroSpecs.ACCENT_TINT_MS),
                        label = "verticalMediaTint",
                    )
                    RoundedImageThumb(
                        bitmap = slot.state.albumArt,
                        size = 24.dp,
                        cornerRadius = 7.dp,
                    )
                    MiniVerticalBezelWaveform(
                        isPlaying = slot.state.isPlaying,
                        isScreenOn = isScreenOn,
                        staticWaveform = staticWaveform,
                        color = activeTint,
                    )
                }

                is IslandSlot.Call -> {
                    SplitBubbleLiveIcon(slot.activity, isDeviceLocked)
                    VerticalActiveDot(color = Color(0xFF30D158), size = 8.dp)
                }

                is IslandSlot.Live -> {
                    SplitBubbleLiveIcon(slot.activity, isDeviceLocked)
                    val (label, dotColor) = when (val activity = slot.activity) {
                        is LiveActivityState.TimerActivity -> {
                            (if (activity.isPaused) "II" else "TMR") to Color(0xFFFF9F0A)
                        }
                        is LiveActivityState.DownloadActivity -> "DL" to Color(0xFF0A84FF)
                        is LiveActivityState.NavigationActivity -> "NAV" to Color(0xFF30D158)
                        is LiveActivityState.RideDeliveryActivity -> "ETA" to Color(0xFF30D158)
                        is LiveActivityState.CallActivity -> "ON" to Color(0xFF30D158)
                    }
                    VerticalMicroBadge(text = label, color = dotColor)
                }

                is IslandSlot.SystemOngoing -> {
                    SplitBubbleSystemEventIcon(slot.event)
                    VerticalActiveDot(color = verticalAccentForSystemEvent(slot.event))
                }

                is IslandSlot.Notification -> {
                    RoundedImageThumb(
                        bitmap = slot.state.appIcon,
                        size = 22.dp,
                        cornerRadius = 7.dp,
                    )
                    VerticalActiveDot(color = Color(0xFF0A84FF))
                }
            }
        }
    }
}

@Composable
private fun MiniVerticalBezelWaveform(
    isPlaying: Boolean,
    isScreenOn: Boolean,
    staticWaveform: Boolean,
    color: Color,
) {
    val animate = isPlaying && isScreenOn && !staticWaveform
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, isScreenOn, staticWaveform) {
        if (!isPlaying || !isScreenOn || staticWaveform) return@LaunchedEffect
        while (isActive) {
            delay(45L)
            phase = (phase + 0.14f) % 628.3185f
        }
    }

    Canvas(modifier = Modifier.size(width = 18.dp, height = 14.dp)) {
        val barCount = 4
        val barWidth = size.width / (barCount * 2f - 1f)
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
        val env = floatArrayOf(0.76f, 1.0f, 0.92f, 0.72f)
        val rest = floatArrayOf(0.26f, 0.42f, 0.36f, 0.24f)
        val offsets = floatArrayOf(0.0f, 1.35f, 2.75f, 4.10f)
        val freqs = floatArrayOf(0.95f, 1.25f, 1.15f, 0.85f)

        for (i in 0 until barCount) {
            val hNorm = if (animate) {
                val wave = (sin(phase * freqs[i] + offsets[i]) + 1f) * 0.5f
                (0.20f + 0.80f * wave.coerceIn(0f, 1f)) * env[i]
            } else {
                rest[i]
            }
            val barH = size.height * hNorm
            drawRoundRect(
                color = color,
                topLeft = Offset(x = i * barWidth * 2f, y = (size.height - barH) * 0.5f),
                size = Size(width = barWidth, height = barH),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
private fun VerticalActiveDot(
    color: Color,
    size: Dp = 7.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun VerticalMicroBadge(
    text: String,
    color: Color,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.20f),
    ) {
        Text(
            text = text,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun VerticalBoltGlyph(
    color: Color,
    size: Dp,
) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bolt = Path().apply {
            moveTo(w * 0.56f, h * 0.08f)
            lineTo(w * 0.22f, h * 0.54f)
            lineTo(w * 0.48f, h * 0.54f)
            lineTo(w * 0.42f, h * 0.92f)
            lineTo(w * 0.78f, h * 0.44f)
            lineTo(w * 0.52f, h * 0.44f)
            close()
        }
        drawPath(path = bolt, color = color)
    }
}

private fun verticalAccentForSystemEvent(event: SystemEventState): Color = when (event) {
    is SystemEventState.AudioDeviceEvent -> if (event.isConnected) Color(0xFF0A84FF) else Color(0xFF98989D)
    is SystemEventState.LowBatteryEvent -> Color(0xFFFF453A)
    is SystemEventState.BatterySaverEvent -> if (event.enabled) Color(0xFFFF9F0A) else Color(0xFF98989D)
    is SystemEventState.DndEvent -> if (event.enabled) Color(0xFFBF5AF2) else Color(0xFF98989D)
    is SystemEventState.FlashlightEvent -> Color(0xFFFFD60A)
    is SystemEventState.VolumeEvent -> if (event.isMuted || event.currentVolume <= 0) Color(0xFF98989D) else Color(0xFF0A84FF)
    is SystemEventState.SystemBadgeEvent -> when (event.type) {
        SystemBadgeType.SCREEN_RECORDING,
        SystemBadgeType.AUDIO_RECORDING,
        -> Color(0xFFFF453A)
        SystemBadgeType.HOTSPOT -> Color(0xFF30D158)
        SystemBadgeType.VPN -> Color(0xFF0A84FF)
    }
}

private fun verticalSystemLabel(event: SystemEventState): String = when (event) {
    is SystemEventState.AudioDeviceEvent -> if (event.isBluetooth) "BT" else "AUD"
    is SystemEventState.LowBatteryEvent -> "${event.level}%"
    is SystemEventState.BatterySaverEvent -> "SAV"
    is SystemEventState.DndEvent -> "DND"
    is SystemEventState.FlashlightEvent -> "TOR"
    is SystemEventState.VolumeEvent -> "VOL"
    is SystemEventState.SystemBadgeEvent -> when (event.type) {
        SystemBadgeType.SCREEN_RECORDING -> "REC"
        SystemBadgeType.AUDIO_RECORDING -> "MIC"
        SystemBadgeType.HOTSPOT -> "NET"
        SystemBadgeType.VPN -> "VPN"
    }
}

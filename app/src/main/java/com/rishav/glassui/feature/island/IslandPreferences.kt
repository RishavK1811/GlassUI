package com.rishav.glassui.feature.island

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class IslandPreviewState {
    NONE,
    IDLE,
    COMPACT,
    EXPANDED,
    VOLUME,
}

@Immutable
data class ResolvedIslandCustomConfig(
    val sizeMode: String,
    val idleWidthDp: Float,
    val idleHeightDp: Float,
    val compactWidthDp: Float,
    val expandedWidthDp: Float,
    val expandedHeightDp: Float,
    val volumeWidthDp: Float,
    val cornerRadiusDp: Float,
    val autoCornerRadius: Boolean,
    val offsetXDp: Float,
    val offsetYDp: Float,
)

@Immutable
data class IslandCustomConfig(
    val sizeMode: String = SIZE_MODE_IOS_DEFAULT,
    val idleWidthDp: Float = DEFAULT_IDLE_WIDTH_DP,
    val idleHeightDp: Float = DEFAULT_IDLE_HEIGHT_DP,
    val compactWidthDp: Float = DEFAULT_COMPACT_WIDTH_DP,
    val expandedWidthDp: Float = DEFAULT_EXPANDED_WIDTH_DP,
    val expandedHeightDp: Float = DEFAULT_EXPANDED_HEIGHT_DP,
    val volumeWidthDp: Float = DEFAULT_VOLUME_WIDTH_DP,
    val cornerRadiusDp: Float = DEFAULT_CORNER_RADIUS_DP,
    val autoCornerRadius: Boolean = DEFAULT_AUTO_CORNER_RADIUS,
    val offsetXDp: Float = DEFAULT_OFFSET_X_DP,
    val offsetYDp: Float = DEFAULT_OFFSET_Y_DP,
) {
    companion object {
        const val SIZE_MODE_IOS_DEFAULT = "IOS_DEFAULT"
        const val SIZE_MODE_SLIM = "SLIM"
        const val SIZE_MODE_CUSTOM = "CUSTOM"

        const val DEFAULT_IDLE_WIDTH_DP = 124f
        const val DEFAULT_IDLE_HEIGHT_DP = 36f
        const val DEFAULT_COMPACT_WIDTH_DP = 196f
        const val DEFAULT_EXPANDED_WIDTH_DP = 356f
        const val DEFAULT_EXPANDED_HEIGHT_DP = 164f
        const val DEFAULT_VOLUME_WIDTH_DP = 214f
        const val DEFAULT_CORNER_RADIUS_DP = 18f
        const val DEFAULT_AUTO_CORNER_RADIUS = true
        const val DEFAULT_OFFSET_X_DP = 0f
        const val DEFAULT_OFFSET_Y_DP = 0f

        val SIZE_MODE_OPTIONS = listOf(
            SIZE_MODE_IOS_DEFAULT,
            SIZE_MODE_SLIM,
            SIZE_MODE_CUSTOM,
        )

        val IDLE_WIDTH_RANGE = 90f..220f
        val IDLE_HEIGHT_RANGE = 24f..56f
        val COMPACT_WIDTH_RANGE = 150f..300f
        val EXPANDED_WIDTH_RANGE = 260f..380f
        val EXPANDED_HEIGHT_RANGE = 110f..240f
        val VOLUME_WIDTH_RANGE = 160f..280f
        val CORNER_RADIUS_RANGE = 8f..44f
        val OFFSET_X_RANGE = -60f..60f
        val OFFSET_Y_RANGE = -20f..60f
    }

    fun resolveEffective(portraitScreenWidthDp: Int = 390): ResolvedIslandCustomConfig {
        val maxExpW = (portraitScreenWidthDp - 16).toFloat().coerceAtLeast(240f)
        return when (sizeMode) {
            SIZE_MODE_SLIM -> ResolvedIslandCustomConfig(
                sizeMode = sizeMode,
                idleWidthDp = 112f,
                idleHeightDp = 30f,
                compactWidthDp = 180f,
                expandedWidthDp = minOf(330f, maxExpW),
                expandedHeightDp = 140f,
                volumeWidthDp = 180f,
                cornerRadiusDp = 15f,
                autoCornerRadius = true,
                offsetXDp = offsetXDp,
                offsetYDp = offsetYDp,
            )
            SIZE_MODE_CUSTOM -> {
                val effHeight = idleHeightDp.coerceIn(IDLE_HEIGHT_RANGE)
                val effCorner = if (autoCornerRadius) effHeight / 2f else cornerRadiusDp.coerceIn(CORNER_RADIUS_RANGE)
                ResolvedIslandCustomConfig(
                    sizeMode = sizeMode,
                    idleWidthDp = idleWidthDp.coerceIn(IDLE_WIDTH_RANGE),
                    idleHeightDp = effHeight,
                    compactWidthDp = compactWidthDp.coerceIn(COMPACT_WIDTH_RANGE),
                    expandedWidthDp = expandedWidthDp.coerceIn(EXPANDED_WIDTH_RANGE).coerceAtMost(maxExpW),
                    expandedHeightDp = expandedHeightDp.coerceIn(EXPANDED_HEIGHT_RANGE),
                    volumeWidthDp = volumeWidthDp.coerceIn(VOLUME_WIDTH_RANGE),
                    cornerRadiusDp = effCorner,
                    autoCornerRadius = autoCornerRadius,
                    offsetXDp = offsetXDp.coerceIn(OFFSET_X_RANGE),
                    offsetYDp = offsetYDp.coerceIn(OFFSET_Y_RANGE),
                )
            }
            else -> ResolvedIslandCustomConfig(
                sizeMode = SIZE_MODE_IOS_DEFAULT,
                idleWidthDp = DEFAULT_IDLE_WIDTH_DP,
                idleHeightDp = DEFAULT_IDLE_HEIGHT_DP,
                compactWidthDp = DEFAULT_COMPACT_WIDTH_DP,
                expandedWidthDp = minOf(DEFAULT_EXPANDED_WIDTH_DP, maxExpW),
                expandedHeightDp = DEFAULT_EXPANDED_HEIGHT_DP,
                volumeWidthDp = DEFAULT_VOLUME_WIDTH_DP,
                cornerRadiusDp = DEFAULT_CORNER_RADIUS_DP,
                autoCornerRadius = true,
                offsetXDp = 0f,
                offsetYDp = 0f,
            )
        }
    }
}

@Immutable
data class IslandConfig(
    val offsetX: Int = DEFAULT_OFFSET_X,
    val offsetY: Int = DEFAULT_OFFSET_Y,
    val pillWidth: Int = DEFAULT_PILL_WIDTH,
    val pillHeight: Int = DEFAULT_PILL_HEIGHT,
    val hideWhenIdle: Boolean = DEFAULT_HIDE_WHEN_IDLE,
    val invertSwipe: Boolean = DEFAULT_INVERT_SWIPE,
    val hideCompletelyOnLockScreen: Boolean = DEFAULT_HIDE_COMPLETELY_ON_LOCK_SCREEN,
    val staticWaveform: Boolean = DEFAULT_STATIC_WAVEFORM,
    val animationSpeed: String = DEFAULT_ANIMATION_SPEED,
    val landscapeBehavior: String = DEFAULT_LANDSCAPE_BEHAVIOR,
    val hideInLandscape: Boolean = DEFAULT_HIDE_IN_LANDSCAPE,
    val allowAlertsInLandscape: Boolean = DEFAULT_ALLOW_ALERTS_IN_LANDSCAPE,
    val enableCalls: Boolean = DEFAULT_ENABLE_CALLS,
    val enableTimers: Boolean = DEFAULT_ENABLE_TIMERS,
    val enableRidesDelivery: Boolean = DEFAULT_ENABLE_RIDES_DELIVERY,
    val enableNavigation: Boolean = DEFAULT_ENABLE_NAVIGATION,
    val enableDownloads: Boolean = DEFAULT_ENABLE_DOWNLOADS,
    val enableSplitBubble: Boolean = DEFAULT_ENABLE_SPLIT_BUBBLE,
    val enableAudioEvents: Boolean = DEFAULT_ENABLE_AUDIO_EVENTS,
    val enableBatteryEvents: Boolean = DEFAULT_ENABLE_BATTERY_EVENTS,
    val enableFlashlightEvent: Boolean = DEFAULT_ENABLE_FLASHLIGHT_EVENT,
    val enableSystemBadges: Boolean = DEFAULT_ENABLE_SYSTEM_BADGES,
    val enableUnlockAnimation: Boolean = DEFAULT_ENABLE_UNLOCK_ANIMATION,
    val enableIdleWidgets: Boolean = DEFAULT_ENABLE_IDLE_WIDGETS,
    val enableIdleClock: Boolean = DEFAULT_ENABLE_IDLE_CLOCK,
    val enableIdleBattery: Boolean = DEFAULT_ENABLE_IDLE_BATTERY,
    val enableIdleAlarm: Boolean = DEFAULT_ENABLE_IDLE_ALARM,
    val customConfig: IslandCustomConfig = IslandCustomConfig(),
) {
    companion object {
        const val DEFAULT_OFFSET_X = 0
        const val DEFAULT_OFFSET_Y = 8
        const val DEFAULT_PILL_WIDTH = 120
        const val DEFAULT_PILL_HEIGHT = 34
        const val DEFAULT_HIDE_WHEN_IDLE = true
        const val DEFAULT_INVERT_SWIPE = false
        const val DEFAULT_HIDE_COMPLETELY_ON_LOCK_SCREEN = false
        const val DEFAULT_STATIC_WAVEFORM = false
        const val ANIMATION_SPEED_SNAPPY = "Snappy"
        const val ANIMATION_SPEED_BALANCED = "Balanced"
        const val ANIMATION_SPEED_FLUID = "Fluid"
        const val DEFAULT_ANIMATION_SPEED = ANIMATION_SPEED_BALANCED
        const val LANDSCAPE_FOLLOW_CAMERA = "Follow Camera"
        const val LANDSCAPE_TOP_CENTER = "Top Center"
        const val LANDSCAPE_HIDE = "Hide"
        const val DEFAULT_LANDSCAPE_BEHAVIOR = LANDSCAPE_FOLLOW_CAMERA
        const val DEFAULT_HIDE_IN_LANDSCAPE = false
        const val DEFAULT_ALLOW_ALERTS_IN_LANDSCAPE = true
        const val DEFAULT_ENABLE_CALLS = true
        const val DEFAULT_ENABLE_TIMERS = true
        const val DEFAULT_ENABLE_RIDES_DELIVERY = true
        const val DEFAULT_ENABLE_NAVIGATION = true
        const val DEFAULT_ENABLE_DOWNLOADS = true
        const val DEFAULT_ENABLE_SPLIT_BUBBLE = true
        const val DEFAULT_ENABLE_AUDIO_EVENTS = true
        const val DEFAULT_ENABLE_BATTERY_EVENTS = true
        const val DEFAULT_ENABLE_FLASHLIGHT_EVENT = true
        const val DEFAULT_ENABLE_SYSTEM_BADGES = true
        const val DEFAULT_ENABLE_UNLOCK_ANIMATION = true
        const val DEFAULT_ENABLE_IDLE_WIDGETS = false
        const val DEFAULT_ENABLE_IDLE_CLOCK = true
        const val DEFAULT_ENABLE_IDLE_BATTERY = true
        const val DEFAULT_ENABLE_IDLE_ALARM = true

        val ANIMATION_SPEED_OPTIONS = listOf(
            ANIMATION_SPEED_SNAPPY,
            ANIMATION_SPEED_BALANCED,
            ANIMATION_SPEED_FLUID,
        )

        val LANDSCAPE_BEHAVIOR_OPTIONS = listOf(
            LANDSCAPE_FOLLOW_CAMERA,
            LANDSCAPE_TOP_CENTER,
            LANDSCAPE_HIDE,
        )

        val OFFSET_X_RANGE = -120..120
        val OFFSET_Y_RANGE = 0..80
        val PILL_WIDTH_RANGE = 72..220
        val PILL_HEIGHT_RANGE = 24..56
    }
}

class IslandPreferences private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<IslandConfig> = _config.asStateFlow()

    private val _blockedPackages = MutableStateFlow(readBlockedPackages())
    val blockedPackages: StateFlow<Set<String>> = _blockedPackages.asStateFlow()

    private val _forcedPreviewState = MutableStateFlow<IslandPreviewState?>(null)
    val forcedPreviewState: StateFlow<IslandPreviewState?> = _forcedPreviewState.asStateFlow()

    private val _expandedPositionMode = MutableStateFlow(readExpandedPositionMode())
    val expandedPositionMode: StateFlow<String> = _expandedPositionMode.asStateFlow()

    private val _expandedOffsetXDp = MutableStateFlow(readExpandedOffsetXDp())
    val expandedOffsetXDp: StateFlow<Float> = _expandedOffsetXDp.asStateFlow()

    private val _expandedOffsetYDp = MutableStateFlow(readExpandedOffsetYDp())
    val expandedOffsetYDp: StateFlow<Float> = _expandedOffsetYDp.asStateFlow()

    private val _landscapePositionMode = MutableStateFlow(readLandscapePositionMode())
    val landscapePositionMode: StateFlow<String> = _landscapePositionMode.asStateFlow()

    private val _previewExpandedOverride = MutableStateFlow(false)
    val previewExpandedOverride: StateFlow<Boolean> = _previewExpandedOverride.asStateFlow()

    fun setForcedPreviewState(state: IslandPreviewState?) {
        _forcedPreviewState.value = state
    }

    fun setPreviewExpandedOverride(enabled: Boolean) {
        _previewExpandedOverride.value = enabled
    }

    fun setLandscapePositionMode(mode: String) {
        val validMode = if (mode == LANDSCAPE_POSITION_TOP) LANDSCAPE_POSITION_TOP else LANDSCAPE_POSITION_CAMERA
        if (_landscapePositionMode.value != validMode) {
            _landscapePositionMode.value = validMode
            prefs.edit { putString(KEY_LANDSCAPE_POSITION_MODE, validMode) }
        }
        val targetBehavior = if (validMode == LANDSCAPE_POSITION_TOP) {
            IslandConfig.LANDSCAPE_TOP_CENTER
        } else {
            IslandConfig.LANDSCAPE_FOLLOW_CAMERA
        }
        if (_config.value.landscapeBehavior != targetBehavior) {
            update(landscapeBehavior = targetBehavior)
        }
    }

    fun setExpandedPositionMode(mode: String) {
        val validMode = if (mode in EXPANDED_POSITION_MODE_OPTIONS) mode else DEFAULT_EXPANDED_POSITION_MODE
        if (_expandedPositionMode.value == validMode) return
        _expandedPositionMode.value = validMode
        prefs.edit { putString(KEY_EXPANDED_POSITION_MODE, validMode) }
    }

    fun setExpandedOffsetX(dp: Float) {
        val clamped = dp.coerceIn(EXPANDED_OFFSET_X_RANGE)
        if (_expandedOffsetXDp.value == clamped) return
        _expandedOffsetXDp.value = clamped
        prefs.edit { putFloat(KEY_EXPANDED_OFFSET_X_DP, clamped) }
    }

    fun setExpandedOffsetY(dp: Float) {
        val clamped = dp.coerceIn(EXPANDED_OFFSET_Y_RANGE)
        if (_expandedOffsetYDp.value == clamped) return
        _expandedOffsetYDp.value = clamped
        prefs.edit { putFloat(KEY_EXPANDED_OFFSET_Y_DP, clamped) }
    }

    fun resetExpandedPosition() {
        setExpandedPositionMode(DEFAULT_EXPANDED_POSITION_MODE)
        setExpandedOffsetX(DEFAULT_EXPANDED_OFFSET_X_DP)
        setExpandedOffsetY(DEFAULT_EXPANDED_OFFSET_Y_DP)
    }

    fun updateCustomConfig(
        sizeMode: String = _config.value.customConfig.sizeMode,
        idleWidthDp: Float = _config.value.customConfig.idleWidthDp,
        idleHeightDp: Float = _config.value.customConfig.idleHeightDp,
        compactWidthDp: Float = _config.value.customConfig.compactWidthDp,
        expandedWidthDp: Float = _config.value.customConfig.expandedWidthDp,
        expandedHeightDp: Float = _config.value.customConfig.expandedHeightDp,
        volumeWidthDp: Float = _config.value.customConfig.volumeWidthDp,
        cornerRadiusDp: Float = _config.value.customConfig.cornerRadiusDp,
        autoCornerRadius: Boolean = _config.value.customConfig.autoCornerRadius,
        offsetXDp: Float = _config.value.customConfig.offsetXDp,
        offsetYDp: Float = _config.value.customConfig.offsetYDp,
    ) {
        val newCustom = IslandCustomConfig(
            sizeMode = sizeMode,
            idleWidthDp = idleWidthDp,
            idleHeightDp = idleHeightDp,
            compactWidthDp = compactWidthDp,
            expandedWidthDp = expandedWidthDp,
            expandedHeightDp = expandedHeightDp,
            volumeWidthDp = volumeWidthDp,
            cornerRadiusDp = cornerRadiusDp,
            autoCornerRadius = autoCornerRadius,
            offsetXDp = offsetXDp,
            offsetYDp = offsetYDp,
        )
        if (newCustom == _config.value.customConfig) return
        val next = _config.value.copy(customConfig = newCustom)
        _config.value = next
        writeConfig(next)
    }

    fun resetToIosDefault() {
        val resetCustom = IslandCustomConfig()
        val next = _config.value.copy(
            offsetX = IslandConfig.DEFAULT_OFFSET_X,
            offsetY = IslandConfig.DEFAULT_OFFSET_Y,
            pillWidth = IslandConfig.DEFAULT_PILL_WIDTH,
            pillHeight = IslandConfig.DEFAULT_PILL_HEIGHT,
            customConfig = resetCustom,
        )
        if (next == _config.value) return
        _config.value = next
        writeConfig(next)
    }

    fun update(
        offsetX: Int = _config.value.offsetX,
        offsetY: Int = _config.value.offsetY,
        pillWidth: Int = _config.value.pillWidth,
        pillHeight: Int = _config.value.pillHeight,
        hideWhenIdle: Boolean = _config.value.hideWhenIdle,
        invertSwipe: Boolean = _config.value.invertSwipe,
        hideCompletelyOnLockScreen: Boolean = _config.value.hideCompletelyOnLockScreen,
        staticWaveform: Boolean = _config.value.staticWaveform,
        animationSpeed: String = _config.value.animationSpeed,
        landscapeBehavior: String = _config.value.landscapeBehavior,
        hideInLandscape: Boolean = _config.value.hideInLandscape,
        allowAlertsInLandscape: Boolean = _config.value.allowAlertsInLandscape,
        enableCalls: Boolean = _config.value.enableCalls,
        enableTimers: Boolean = _config.value.enableTimers,
        enableRidesDelivery: Boolean = _config.value.enableRidesDelivery,
        enableNavigation: Boolean = _config.value.enableNavigation,
        enableDownloads: Boolean = _config.value.enableDownloads,
        enableSplitBubble: Boolean = _config.value.enableSplitBubble,
        enableAudioEvents: Boolean = _config.value.enableAudioEvents,
        enableBatteryEvents: Boolean = _config.value.enableBatteryEvents,
        enableFlashlightEvent: Boolean = _config.value.enableFlashlightEvent,
        enableSystemBadges: Boolean = _config.value.enableSystemBadges,
        enableUnlockAnimation: Boolean = _config.value.enableUnlockAnimation,
        enableIdleWidgets: Boolean = _config.value.enableIdleWidgets,
        enableIdleClock: Boolean = _config.value.enableIdleClock,
        enableIdleBattery: Boolean = _config.value.enableIdleBattery,
        enableIdleAlarm: Boolean = _config.value.enableIdleAlarm,
    ) {
        val resolvedLandscapeBehavior = when {
            landscapeBehavior != _config.value.landscapeBehavior -> normalizeLandscapeBehavior(landscapeBehavior)
            hideInLandscape != _config.value.hideInLandscape -> {
                if (hideInLandscape) IslandConfig.LANDSCAPE_HIDE else IslandConfig.LANDSCAPE_FOLLOW_CAMERA
            }
            else -> normalizeLandscapeBehavior(landscapeBehavior)
        }
        val next = _config.value.copy(
            offsetX = offsetX.coerceIn(IslandConfig.OFFSET_X_RANGE),
            offsetY = offsetY.coerceIn(IslandConfig.OFFSET_Y_RANGE),
            pillWidth = pillWidth.coerceIn(IslandConfig.PILL_WIDTH_RANGE),
            pillHeight = pillHeight.coerceIn(IslandConfig.PILL_HEIGHT_RANGE),
            hideWhenIdle = hideWhenIdle,
            invertSwipe = invertSwipe,
            hideCompletelyOnLockScreen = hideCompletelyOnLockScreen,
            staticWaveform = staticWaveform,
            animationSpeed = normalizeAnimationSpeed(animationSpeed),
            landscapeBehavior = resolvedLandscapeBehavior,
            hideInLandscape = resolvedLandscapeBehavior == IslandConfig.LANDSCAPE_HIDE,
            allowAlertsInLandscape = allowAlertsInLandscape,
            enableCalls = enableCalls,
            enableTimers = enableTimers,
            enableRidesDelivery = enableRidesDelivery,
            enableNavigation = enableNavigation,
            enableDownloads = enableDownloads,
            enableSplitBubble = enableSplitBubble,
            enableAudioEvents = enableAudioEvents,
            enableBatteryEvents = enableBatteryEvents,
            enableFlashlightEvent = enableFlashlightEvent,
            enableSystemBadges = enableSystemBadges,
            enableUnlockAnimation = enableUnlockAnimation,
            enableIdleWidgets = enableIdleWidgets,
            enableIdleClock = enableIdleClock,
            enableIdleBattery = enableIdleBattery,
            enableIdleAlarm = enableIdleAlarm,
        )
        if (next == _config.value) return
        _config.value = next
        writeConfig(next)
    }

    fun reset() {
        resetToIosDefault()
    }

    fun toggleBlockedPackage(packageName: String) {
        if (packageName.isBlank()) return
        val current = _blockedPackages.value
        val next = if (packageName in current) current - packageName else current + packageName
        updateBlockedPackages(next)
    }

    fun addBlockedPackages(packages: Set<String>) {
        if (packages.isEmpty()) return
        val current = _blockedPackages.value
        val next = current + packages.filter { it.isNotBlank() }
        if (next == current) return
        updateBlockedPackages(next)
    }

    fun clearBlockedPackages() {
        if (_blockedPackages.value.isEmpty()) return
        updateBlockedPackages(emptySet())
    }

    var hideSystemPopups: Boolean
        get() = prefs.getBoolean(
            KEY_HIDE_SYSTEM_POPUPS,
            prefs.getBoolean(KEY_SUPPRESSED_HEADS_UP, true),
        )
        set(value) {
            prefs.edit {
                putBoolean(KEY_HIDE_SYSTEM_POPUPS, value)
                putBoolean(KEY_SUPPRESSED_HEADS_UP, value)
            }
        }

    private fun writeConfig(config: IslandConfig) {
        prefs.edit {
            putInt(KEY_OFFSET_X, config.offsetX)
            putInt(KEY_OFFSET_Y, config.offsetY)
            putInt(KEY_PILL_WIDTH, config.pillWidth)
            putInt(KEY_PILL_HEIGHT, config.pillHeight)
            putBoolean(KEY_HIDE_WHEN_IDLE, config.hideWhenIdle)
            putBoolean(KEY_INVERT_SWIPE, config.invertSwipe)
            putBoolean(KEY_HIDE_COMPLETELY_ON_LOCK_SCREEN, config.hideCompletelyOnLockScreen)
            putBoolean(KEY_STATIC_WAVEFORM, config.staticWaveform)
            putString(KEY_ANIMATION_SPEED, config.animationSpeed)
            putString(KEY_LANDSCAPE_BEHAVIOR, config.landscapeBehavior)
            putBoolean(KEY_HIDE_IN_LANDSCAPE, config.hideInLandscape)
            putBoolean(KEY_ALLOW_ALERTS_IN_LANDSCAPE, config.allowAlertsInLandscape)
            putBoolean(KEY_ENABLE_CALLS, config.enableCalls)
            putBoolean(KEY_ENABLE_TIMERS, config.enableTimers)
            putBoolean(KEY_ENABLE_RIDES_DELIVERY, config.enableRidesDelivery)
            putBoolean(KEY_ENABLE_NAVIGATION, config.enableNavigation)
            putBoolean(KEY_ENABLE_DOWNLOADS, config.enableDownloads)
            putBoolean(KEY_ENABLE_SPLIT_BUBBLE, config.enableSplitBubble)
            putBoolean(KEY_ENABLE_AUDIO_EVENTS, config.enableAudioEvents)
            putBoolean(KEY_ENABLE_BATTERY_EVENTS, config.enableBatteryEvents)
            putBoolean(KEY_ENABLE_FLASHLIGHT_EVENT, config.enableFlashlightEvent)
            putBoolean(KEY_ENABLE_SYSTEM_BADGES, config.enableSystemBadges)
            putBoolean(KEY_ENABLE_UNLOCK_ANIMATION, config.enableUnlockAnimation)
            putBoolean(KEY_ENABLE_IDLE_WIDGETS, config.enableIdleWidgets)
            putBoolean(KEY_ENABLE_IDLE_CLOCK, config.enableIdleClock)
            putBoolean(KEY_ENABLE_IDLE_BATTERY, config.enableIdleBattery)
            putBoolean(KEY_ENABLE_IDLE_ALARM, config.enableIdleAlarm)

            putString(KEY_CUSTOM_SIZE_MODE, config.customConfig.sizeMode)
            putFloat(KEY_CUSTOM_IDLE_WIDTH, config.customConfig.idleWidthDp)
            putFloat(KEY_CUSTOM_IDLE_HEIGHT, config.customConfig.idleHeightDp)
            putFloat(KEY_CUSTOM_COMPACT_WIDTH, config.customConfig.compactWidthDp)
            putFloat(KEY_CUSTOM_EXPANDED_WIDTH, config.customConfig.expandedWidthDp)
            putFloat(KEY_CUSTOM_EXPANDED_HEIGHT, config.customConfig.expandedHeightDp)
            putFloat(KEY_CUSTOM_VOLUME_WIDTH, config.customConfig.volumeWidthDp)
            putFloat(KEY_CUSTOM_CORNER_RADIUS, config.customConfig.cornerRadiusDp)
            putBoolean(KEY_CUSTOM_AUTO_CORNER, config.customConfig.autoCornerRadius)
            putFloat(KEY_CUSTOM_OFFSET_X, config.customConfig.offsetXDp)
            putFloat(KEY_CUSTOM_OFFSET_Y, config.customConfig.offsetYDp)
        }
    }

    private fun updateBlockedPackages(packages: Set<String>) {
        val copy = packages.toSet()
        _blockedPackages.value = copy
        prefs.edit { putStringSet(KEY_BLOCKED_PACKAGES, copy) }
    }

    private fun readBlockedPackages(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED_PACKAGES, null)?.toSet() ?: emptySet()

    private fun readConfig(): IslandConfig {
        val savedLandscapeBehavior = normalizeLandscapeBehavior(
            prefs.getString(KEY_LANDSCAPE_BEHAVIOR, IslandConfig.DEFAULT_LANDSCAPE_BEHAVIOR),
        )
        val customConfig = IslandCustomConfig(
            sizeMode = prefs.getString(KEY_CUSTOM_SIZE_MODE, IslandCustomConfig.SIZE_MODE_IOS_DEFAULT)
                ?: IslandCustomConfig.SIZE_MODE_IOS_DEFAULT,
            idleWidthDp = prefs.getFloat(KEY_CUSTOM_IDLE_WIDTH, IslandCustomConfig.DEFAULT_IDLE_WIDTH_DP),
            idleHeightDp = prefs.getFloat(KEY_CUSTOM_IDLE_HEIGHT, IslandCustomConfig.DEFAULT_IDLE_HEIGHT_DP),
            compactWidthDp = prefs.getFloat(KEY_CUSTOM_COMPACT_WIDTH, IslandCustomConfig.DEFAULT_COMPACT_WIDTH_DP),
            expandedWidthDp = prefs.getFloat(KEY_CUSTOM_EXPANDED_WIDTH, IslandCustomConfig.DEFAULT_EXPANDED_WIDTH_DP),
            expandedHeightDp = prefs.getFloat(KEY_CUSTOM_EXPANDED_HEIGHT, IslandCustomConfig.DEFAULT_EXPANDED_HEIGHT_DP),
            volumeWidthDp = prefs.getFloat(KEY_CUSTOM_VOLUME_WIDTH, IslandCustomConfig.DEFAULT_VOLUME_WIDTH_DP),
            cornerRadiusDp = prefs.getFloat(KEY_CUSTOM_CORNER_RADIUS, IslandCustomConfig.DEFAULT_CORNER_RADIUS_DP),
            autoCornerRadius = prefs.getBoolean(KEY_CUSTOM_AUTO_CORNER, IslandCustomConfig.DEFAULT_AUTO_CORNER_RADIUS),
            offsetXDp = prefs.getFloat(KEY_CUSTOM_OFFSET_X, IslandCustomConfig.DEFAULT_OFFSET_X_DP),
            offsetYDp = prefs.getFloat(KEY_CUSTOM_OFFSET_Y, IslandCustomConfig.DEFAULT_OFFSET_Y_DP),
        )
        return IslandConfig(
            offsetX = prefs.getInt(KEY_OFFSET_X, IslandConfig.DEFAULT_OFFSET_X)
                .coerceIn(IslandConfig.OFFSET_X_RANGE),
            offsetY = prefs.getInt(KEY_OFFSET_Y, IslandConfig.DEFAULT_OFFSET_Y)
                .coerceIn(IslandConfig.OFFSET_Y_RANGE),
            pillWidth = prefs.getInt(KEY_PILL_WIDTH, IslandConfig.DEFAULT_PILL_WIDTH)
                .coerceIn(IslandConfig.PILL_WIDTH_RANGE),
            pillHeight = prefs.getInt(KEY_PILL_HEIGHT, IslandConfig.DEFAULT_PILL_HEIGHT)
                .coerceIn(IslandConfig.PILL_HEIGHT_RANGE),
            hideWhenIdle = prefs.getBoolean(KEY_HIDE_WHEN_IDLE, IslandConfig.DEFAULT_HIDE_WHEN_IDLE),
            invertSwipe = prefs.getBoolean(KEY_INVERT_SWIPE, IslandConfig.DEFAULT_INVERT_SWIPE),
            hideCompletelyOnLockScreen = prefs.getBoolean(
                KEY_HIDE_COMPLETELY_ON_LOCK_SCREEN,
                IslandConfig.DEFAULT_HIDE_COMPLETELY_ON_LOCK_SCREEN,
            ),
            staticWaveform = prefs.getBoolean(KEY_STATIC_WAVEFORM, IslandConfig.DEFAULT_STATIC_WAVEFORM),
            animationSpeed = normalizeAnimationSpeed(
                prefs.getString(KEY_ANIMATION_SPEED, IslandConfig.DEFAULT_ANIMATION_SPEED),
            ),
            landscapeBehavior = savedLandscapeBehavior,
            hideInLandscape = savedLandscapeBehavior == IslandConfig.LANDSCAPE_HIDE,
            allowAlertsInLandscape = prefs.getBoolean(
                KEY_ALLOW_ALERTS_IN_LANDSCAPE,
                IslandConfig.DEFAULT_ALLOW_ALERTS_IN_LANDSCAPE,
            ),
            enableCalls = prefs.getBoolean(KEY_ENABLE_CALLS, IslandConfig.DEFAULT_ENABLE_CALLS),
            enableTimers = prefs.getBoolean(KEY_ENABLE_TIMERS, IslandConfig.DEFAULT_ENABLE_TIMERS),
            enableRidesDelivery = prefs.getBoolean(KEY_ENABLE_RIDES_DELIVERY, IslandConfig.DEFAULT_ENABLE_RIDES_DELIVERY),
            enableNavigation = prefs.getBoolean(KEY_ENABLE_NAVIGATION, IslandConfig.DEFAULT_ENABLE_NAVIGATION),
            enableDownloads = prefs.getBoolean(KEY_ENABLE_DOWNLOADS, IslandConfig.DEFAULT_ENABLE_DOWNLOADS),
            enableSplitBubble = prefs.getBoolean(KEY_ENABLE_SPLIT_BUBBLE, IslandConfig.DEFAULT_ENABLE_SPLIT_BUBBLE),
            enableAudioEvents = prefs.getBoolean(KEY_ENABLE_AUDIO_EVENTS, IslandConfig.DEFAULT_ENABLE_AUDIO_EVENTS),
            enableBatteryEvents = prefs.getBoolean(KEY_ENABLE_BATTERY_EVENTS, IslandConfig.DEFAULT_ENABLE_BATTERY_EVENTS),
            enableFlashlightEvent = prefs.getBoolean(
                KEY_ENABLE_FLASHLIGHT_EVENT,
                IslandConfig.DEFAULT_ENABLE_FLASHLIGHT_EVENT,
            ),
            enableSystemBadges = prefs.getBoolean(KEY_ENABLE_SYSTEM_BADGES, IslandConfig.DEFAULT_ENABLE_SYSTEM_BADGES),
            enableUnlockAnimation = prefs.getBoolean(
                KEY_ENABLE_UNLOCK_ANIMATION,
                IslandConfig.DEFAULT_ENABLE_UNLOCK_ANIMATION,
            ),
            enableIdleWidgets = prefs.getBoolean(KEY_ENABLE_IDLE_WIDGETS, IslandConfig.DEFAULT_ENABLE_IDLE_WIDGETS),
            enableIdleClock = prefs.getBoolean(KEY_ENABLE_IDLE_CLOCK, IslandConfig.DEFAULT_ENABLE_IDLE_CLOCK),
            enableIdleBattery = prefs.getBoolean(KEY_ENABLE_IDLE_BATTERY, IslandConfig.DEFAULT_ENABLE_IDLE_BATTERY),
            enableIdleAlarm = prefs.getBoolean(KEY_ENABLE_IDLE_ALARM, IslandConfig.DEFAULT_ENABLE_IDLE_ALARM),
            customConfig = customConfig,
        )
    }

    private fun normalizeLandscapeBehavior(behavior: String?): String =
        if (behavior in IslandConfig.LANDSCAPE_BEHAVIOR_OPTIONS) {
            behavior!!
        } else {
            IslandConfig.DEFAULT_LANDSCAPE_BEHAVIOR
        }

    private fun normalizeAnimationSpeed(speed: String?): String =
        if (speed in IslandConfig.ANIMATION_SPEED_OPTIONS) {
            speed!!
        } else {
            IslandConfig.DEFAULT_ANIMATION_SPEED
        }

    private fun readExpandedPositionMode(): String {
        val raw = prefs.getString(KEY_EXPANDED_POSITION_MODE, DEFAULT_EXPANDED_POSITION_MODE)
        return if (raw in EXPANDED_POSITION_MODE_OPTIONS) raw!! else DEFAULT_EXPANDED_POSITION_MODE
    }

    private fun readExpandedOffsetXDp(): Float =
        prefs.getFloat(KEY_EXPANDED_OFFSET_X_DP, DEFAULT_EXPANDED_OFFSET_X_DP)
            .coerceIn(EXPANDED_OFFSET_X_RANGE)

    private fun readExpandedOffsetYDp(): Float =
        prefs.getFloat(KEY_EXPANDED_OFFSET_Y_DP, DEFAULT_EXPANDED_OFFSET_Y_DP)
            .coerceIn(EXPANDED_OFFSET_Y_RANGE)

    private fun readLandscapePositionMode(): String {
        val raw = prefs.getString(KEY_LANDSCAPE_POSITION_MODE, null)
        if (raw != null) {
            return if (raw == LANDSCAPE_POSITION_TOP) LANDSCAPE_POSITION_TOP else LANDSCAPE_POSITION_CAMERA
        }
        return if (readConfig().landscapeBehavior == IslandConfig.LANDSCAPE_TOP_CENTER) {
            LANDSCAPE_POSITION_TOP
        } else {
            LANDSCAPE_POSITION_CAMERA
        }
    }

    companion object {
        const val LANDSCAPE_POSITION_CAMERA = "CAMERA"
        const val LANDSCAPE_POSITION_TOP = "TOP"
        const val DEFAULT_LANDSCAPE_POSITION_MODE = LANDSCAPE_POSITION_CAMERA
        private const val KEY_LANDSCAPE_POSITION_MODE = "landscape_position_mode"
        const val EXPANDED_POSITION_MODE_ON_CAMERA = "ON_CAMERA"
        const val EXPANDED_POSITION_MODE_BELOW_CAMERA = "BELOW_CAMERA"
        const val EXPANDED_POSITION_MODE_CUSTOM = "CUSTOM"
        const val DEFAULT_EXPANDED_POSITION_MODE = EXPANDED_POSITION_MODE_ON_CAMERA
        const val DEFAULT_EXPANDED_OFFSET_X_DP = 0f
        const val DEFAULT_EXPANDED_OFFSET_Y_DP = 28f
        val EXPANDED_OFFSET_X_RANGE = -60f..60f
        val EXPANDED_OFFSET_Y_RANGE = -20f..120f
        val EXPANDED_POSITION_MODE_OPTIONS = listOf(
            EXPANDED_POSITION_MODE_ON_CAMERA,
            EXPANDED_POSITION_MODE_BELOW_CAMERA,
            EXPANDED_POSITION_MODE_CUSTOM,
        )

        private const val KEY_EXPANDED_POSITION_MODE = "expanded_position_mode"
        private const val KEY_EXPANDED_OFFSET_X_DP = "expanded_offset_x_dp"
        private const val KEY_EXPANDED_OFFSET_Y_DP = "expanded_offset_y_dp"

        private const val PREFS_NAME = "glass_island_prefs"
        private const val KEY_OFFSET_X = "offset_x"
        private const val KEY_OFFSET_Y = "offset_y"
        private const val KEY_PILL_WIDTH = "pill_width"
        private const val KEY_PILL_HEIGHT = "pill_height"
        private const val KEY_HIDE_WHEN_IDLE = "hide_when_idle"
        private const val KEY_INVERT_SWIPE = "invert_swipe"
        private const val KEY_HIDE_COMPLETELY_ON_LOCK_SCREEN = "hide_completely_on_lock_screen"
        private const val KEY_STATIC_WAVEFORM = "static_waveform"
        private const val KEY_ANIMATION_SPEED = "animation_speed"
        private const val KEY_LANDSCAPE_BEHAVIOR = "landscape_behavior"
        private const val KEY_HIDE_IN_LANDSCAPE = "hide_in_landscape"
        private const val KEY_ALLOW_ALERTS_IN_LANDSCAPE = "allow_alerts_in_landscape"
        private const val KEY_ENABLE_CALLS = "enable_calls"
        private const val KEY_ENABLE_TIMERS = "enable_timers"
        private const val KEY_ENABLE_RIDES_DELIVERY = "enable_rides_delivery"
        private const val KEY_ENABLE_NAVIGATION = "enable_navigation"
        private const val KEY_ENABLE_DOWNLOADS = "enable_downloads"
        private const val KEY_ENABLE_SPLIT_BUBBLE = "enable_split_bubble"
        private const val KEY_ENABLE_AUDIO_EVENTS = "enable_audio_events"
        private const val KEY_ENABLE_BATTERY_EVENTS = "enable_battery_events"
        private const val KEY_ENABLE_FLASHLIGHT_EVENT = "enable_flashlight_event"
        private const val KEY_ENABLE_SYSTEM_BADGES = "enable_system_badges"
        private const val KEY_ENABLE_UNLOCK_ANIMATION = "enable_unlock_animation"
        private const val KEY_ENABLE_IDLE_WIDGETS = "enable_idle_widgets"
        private const val KEY_ENABLE_IDLE_CLOCK = "enable_idle_clock"
        private const val KEY_ENABLE_IDLE_BATTERY = "enable_idle_battery"
        private const val KEY_ENABLE_IDLE_ALARM = "enable_idle_alarm"
        private const val KEY_BLOCKED_PACKAGES = "blocked_packages"
        private const val KEY_HIDE_SYSTEM_POPUPS = "hide_system_popups"
        private const val KEY_SUPPRESSED_HEADS_UP = "suppressed_heads_up"

        private const val KEY_CUSTOM_SIZE_MODE = "custom_size_mode"
        private const val KEY_CUSTOM_IDLE_WIDTH = "custom_idle_width"
        private const val KEY_CUSTOM_IDLE_HEIGHT = "custom_idle_height"
        private const val KEY_CUSTOM_COMPACT_WIDTH = "custom_compact_width"
        private const val KEY_CUSTOM_EXPANDED_WIDTH = "custom_expanded_width"
        private const val KEY_CUSTOM_EXPANDED_HEIGHT = "custom_expanded_height"
        private const val KEY_CUSTOM_VOLUME_WIDTH = "custom_volume_width"
        private const val KEY_CUSTOM_CORNER_RADIUS = "custom_corner_radius"
        private const val KEY_CUSTOM_AUTO_CORNER = "custom_auto_corner"
        private const val KEY_CUSTOM_OFFSET_X = "custom_offset_x"
        private const val KEY_CUSTOM_OFFSET_Y = "custom_offset_y"

        val DEFAULT_FINANCE_PACKAGES: Set<String> = setOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.dreamplug.androidapp",
            "com.sbi.lotusintouch",
            "com.sbi.SBIFreedomPlus",
            "com.snapwork.hdfc",
            "com.csam.icici.bank.imobile",
            "com.axis.mobile",
            "com.msf.kbank.mobile",
            "com.mobikwik_new",
            "com.freecharge.android",
            "com.google.android.apps.authenticator2",
            "com.azure.authenticator",
        )

        private val FINANCE_KEYWORDS = listOf("bank", "upi", "pay", "wallet", "auth")

        fun isFinancePackage(packageName: String): Boolean {
            if (packageName in DEFAULT_FINANCE_PACKAGES) return true
            val lower = packageName.lowercase()
            return FINANCE_KEYWORDS.any { keyword -> keyword in lower }
        }

        @Volatile
        private var instance: IslandPreferences? = null

        fun getInstance(context: Context): IslandPreferences =
            instance ?: synchronized(this) {
                instance ?: IslandPreferences(context).also { instance = it }
            }
    }
}

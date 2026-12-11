package com.rishav.glassui.feature.island

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.TypedValue
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface as MaterialSurface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.rishav.glassui.core.system.SystemPopupController
import com.rishav.glassui.feature.widgets.LockScreenWidgetStrip
import com.rishav.glassui.feature.widgets.LockWidgetSnapshot
import com.rishav.glassui.feature.widgets.WidgetPrefs
import com.rishav.glassui.feature.widgets.readLockWidgetSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class IslandAnchorEdge { TOP_CENTER, LEFT_CUTOUT, RIGHT_CUTOUT }

data class IslandAnchorState(
    val edge: IslandAnchorEdge = IslandAnchorEdge.TOP_CENTER,
    val isLandscape: Boolean = false,
    val anchorX: Int = 0,
    val anchorY: Int = 0,
    val cutoutWidthPx: Int = 0,
    val cutoutHeightPx: Int = 0,
    val screenWidthPx: Int = 0,
    val screenHeightPx: Int = 0,
)

class IslandOverlayService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var visualView: ComposeView? = null
    private var visualParams: WindowManager.LayoutParams? = null
    private var cachedVisualWindow: CachedWindowState? = null
    private var visualWindowWidthPx: Int = WindowManager.LayoutParams.MATCH_PARENT
    private var visualWindowHeightPx: Int = 0
    private var touchView: View? = null
    private var touchParams: WindowManager.LayoutParams? = null
    private var cachedTouchWindow: CachedWindowState? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var lockWidgetView: ComposeView? = null
    private var lockWidgetParams: WindowManager.LayoutParams? = null
    private var cachedLockWindow: CachedWindowState? = null
    private var lockWidgetOwner: LockOverlayLifecycleOwner? = null
    private var lockWidgetReceiver: BroadcastReceiver? = null
    private var lockWidgetObserverJob: Job? = null
    private var lockGuardJob: Job? = null
    private var firstLockAttachRunnable: Runnable? = null
    private var retryLockAttachRunnable: Runnable? = null
    private var awaitingScreenOnAttachDelay = false
    private var isBouncerActive = false
    private val lockWidgetSnapshotState = MutableStateFlow(LockWidgetSnapshot())
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val powerManager by lazy { getSystemService(PowerManager::class.java) }
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var lastRotation = -1
    private var lastOrientation = -1
    private var lastAppliedRotation: Int = -1
    private var lastAppliedCutoutSignature: String = ""
    private var lastAccessibilityPkg: String? = null
    private var lastAccessibilityCls: String? = null
    private val anchorState = MutableStateFlow(IslandAnchorState())
    private val windowGeometryState = MutableStateFlow(WindowGeometrySpec())
    private val isSettlingToVerticalState = MutableStateFlow(false)
    private val isWindowSecureAppliedState = MutableStateFlow(false)
    private val imagePreviewExpandedState = MutableStateFlow(false)
    private var isCollapsing = false
    private var collapseFallbackJob: Job? = null
    private var verticalSettleJob: Job? = null
    private var lastLandscapeHorizontalCard = false
    private var mediaTracker: MediaSessionTracker? = null
    private var notificationTracker: NotificationTracker? = null
    private var liveActivityTracker: LiveActivityTracker? = null
    private var chargingTracker: ChargingTracker? = null
    private var systemEventTracker: SystemEventTracker? = null
    private var idleWidgetTracker: IdleWidgetTracker? = null

    private val expandedState = MutableStateFlow(false)
    private val activeTabState = MutableStateFlow(IslandTab.MUSIC)
    private val swappedPrimarySlotIdState = MutableStateFlow<String?>(null)
    private val slideDirectionState = MutableStateFlow(1)
    private val isScreenOnState = MutableStateFlow(true)
    private val isDeviceLocked = MutableStateFlow(true)
    private val isLandscapeState = MutableStateFlow(false)
    private val isUnlockAnimatingState = MutableStateFlow(false)
    private val displayRotationState = MutableStateFlow(Surface.ROTATION_0)
    private val touchPhysics = MutableStateFlow(IslandTouchPhysics())
    private val keyguardManager by lazy { getSystemService(KeyguardManager::class.java) }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var screenReceiver: BroadcastReceiver? = null
    private var overlayObserverJob: Job? = null
    private var unlockCheckJob: Job? = null
    private var unlockAnimJob: Job? = null
    private var unlockAnimationPlayedThisSession = false
    private var sleepJob: Job? = null
    private var isOverlayAwake = false
    private var userPresentReceived = false
    private var peekJob: Job? = null
    private var userInteractedWithNotification = false
    private var lastNotificationKey: String? = null
    private var lastAlertEpoch: Long = -1L
    private var lastAlertSequenceId: Long = -1L
    private var lastHasIncomingCall = false

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        displayManager = getSystemService(DisplayManager::class.java)
        val initialRotation = resolveDisplayRotation()
        displayRotationState.value = initialRotation
        lastRotation = initialRotation
        isScreenOnState.value = getSystemService(PowerManager::class.java)?.isInteractive == true
        isDeviceLocked.value = isCurrentlyLocked()
        val initialAnchor = resolveIslandAnchor(rotation = initialRotation)
        isLandscapeState.value = initialAnchor.isLandscape
        anchorState.value = initialAnchor
        lastOrientation = resources.configuration.orientation
        registerScreenReceiver()
        registerLockWidgetReceiver()
        val initialConfig = IslandPreferences.getInstance(applicationContext).config.value
        val initiallySuspended = !isScreenOnState.value ||
            (isDeviceLocked.value && initialConfig.hideCompletelyOnLockScreen)
        val media = MediaSessionTracker(
            context = applicationContext,
            listenerComponent = ComponentName(this, IslandNotificationListener::class.java),
        )
        media.setDeviceLocked(isDeviceLocked.value)
        media.setSuspended(initiallySuspended)
        val liveActivities = LiveActivityTracker(applicationContext)
        val notifications = NotificationTracker(applicationContext)
        val charging = ChargingTracker(applicationContext)
        val systemEvents = SystemEventTracker(applicationContext)
        val idleWidgets = IdleWidgetTracker(applicationContext).apply {
            updateDeviceState(
                screenOn = isScreenOnState.value,
                unlocked = !isDeviceLocked.value,
            )
        }
        mediaTracker = media
        liveActivityTracker = liveActivities
        notificationTracker = notifications
        chargingTracker = charging
        systemEventTracker = systemEvents
        idleWidgetTracker = idleWidgets

        IslandNotificationListener.bindTrackers(
            onConnectionChanged = { connected ->
                if (connected) media.start() else media.refreshSessions()
            },
            systemEventTracker = systemEvents,
            liveActivityTracker = liveActivities,
            notificationTracker = notifications,
            mediaTracker = media,
        )
        if (!initiallySuspended) {
            media.start()
        }
        charging.start()
        systemEvents.start()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        SystemPopupController.syncOnServiceStart(
            context = this,
            prefs = IslandPreferences.getInstance(applicationContext),
        )
        registerScreenReceiver()
        registerLockWidgetReceiver()
        registerDisplayListener()
        attachOverlay()
        syncLockWidgetWindow(forceLayoutUpdate = true)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handleDisplayOrConfigChange(newConfig)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        if (ev.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = ev.packageName?.toString().orEmpty()
        val cls = ev.className?.toString().orEmpty()

        if (pkg == lastAccessibilityPkg && cls == lastAccessibilityCls) return
        lastAccessibilityPkg = pkg
        lastAccessibilityCls = cls

        if (lockWidgetView == null && !isBouncerActive && !WidgetPrefs.isLockWidgetsEnabled(applicationContext)) return

        if (lockWidgetView != null &&
            (keyguardManager?.isKeyguardLocked != true || powerManager?.isInteractive != true)
        ) {
            isBouncerActive = false
            detachLockWidgetImmediately()
            return
        }

        if (pkg.isNotEmpty() && pkg != SYSTEM_UI_PACKAGE && pkg != packageName) {
            if (isBouncerActive) {
                isBouncerActive = false
            }
            if (lockWidgetView != null) {
                detachLockWidgetImmediately()
            }
            return
        }

        if (pkg == SYSTEM_UI_PACKAGE) {
            if (isCredentialBouncerClass(cls)) {
                isBouncerActive = true
                detachLockWidgetImmediately()
            } else if (isNormalLockScreenClass(cls)) {
                isBouncerActive = false
                if (lockWidgetView == null && canShowLockWidgetsNow()) {
                    attachLockWidget()
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        val ev = event ?: return false
        if (ev.action == KeyEvent.ACTION_DOWN) {
            when (ev.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    systemEventTracker?.onHardwareVolumeKey(isUp = true)
                    return false
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    systemEventTracker?.onHardwareVolumeKey(isUp = false)
                    return false
                }
            }
        }
        return false
    }

    override fun onUnbind(intent: Intent?): Boolean {
        SystemPopupController.restoreIfAccessibilityDisabled(
            context = this,
            prefs = IslandPreferences.getInstance(applicationContext),
        )
        detachOverlay()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        SystemPopupController.restoreIfAccessibilityDisabled(
            context = this,
            prefs = IslandPreferences.getInstance(applicationContext),
        )
        screenReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        screenReceiver = null
        unregisterDisplayListener()
        verticalSettleJob?.cancel()
        verticalSettleJob = null
        lockWidgetReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        lockWidgetReceiver = null
        unlockCheckJob?.cancel()
        unlockCheckJob = null
        unlockAnimJob?.cancel()
        unlockAnimJob = null
        detachLockWidgetImmediately()
        IslandNotificationListener.unbindTrackers()
        detachOverlay()
        systemEventTracker?.stop()
        systemEventTracker = null
        idleWidgetTracker?.stop()
        idleWidgetTracker = null
        liveActivityTracker?.stop()
        liveActivityTracker = null
        notificationTracker?.stop()
        notificationTracker = null
        chargingTracker?.stop()
        chargingTracker = null
        mediaTracker?.stop()
        mediaTracker = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isCurrentlyLocked(): Boolean {
        val km = keyguardManager ?: return true
        return km.isKeyguardLocked || km.isDeviceLocked
    }

    private fun resolveDisplayRotation(): Int {
        val dm = displayManager ?: getSystemService(DisplayManager::class.java).also {
            displayManager = it
        }
        return dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            ?: runCatching { display?.rotation }.getOrNull()
            ?: Surface.ROTATION_0
    }

    private fun registerDisplayListener() {
        if (displayListener != null) return
        val dm = displayManager ?: getSystemService(DisplayManager::class.java)?.also {
            displayManager = it
        } ?: return
        val defaultDisplay = dm.getDisplay(Display.DEFAULT_DISPLAY)
        lastAppliedRotation = defaultDisplay?.rotation ?: resolveDisplayRotation()
        lastAppliedCutoutSignature = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            defaultDisplay?.cutout?.boundingRects?.toString().orEmpty()
        } else ""
        lastRotation = lastAppliedRotation
        lastOrientation = resources.configuration.orientation

        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId != Display.DEFAULT_DISPLAY) return
                val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY) ?: return
                val currentRotation = display.rotation
                val currentCutoutSig = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    display.cutout?.boundingRects?.toString().orEmpty()
                } else ""

                if (currentRotation == lastAppliedRotation && currentCutoutSig == lastAppliedCutoutSignature) {
                    return
                }
                lastAppliedRotation = currentRotation
                lastAppliedCutoutSignature = currentCutoutSig

                handleDisplayOrConfigChange()
            }
        }
        displayListener = listener
        dm.registerDisplayListener(listener, mainHandler)
    }

    private fun unregisterDisplayListener() {
        val listener = displayListener ?: return
        displayListener = null
        runCatching { displayManager?.unregisterDisplayListener(listener) }
    }

    private fun handleDisplayOrConfigChange(newConfig: Configuration = resources.configuration) {
        val currentRotation = resolveDisplayRotation()
        displayRotationState.value = currentRotation
        val currentOrientation = newConfig.orientation
        val config = IslandPreferences.getInstance(applicationContext).config.value
        val nextAnchor = resolveIslandAnchor(
            config = config,
            rotation = currentRotation,
            configuration = newConfig,
        )
        if (currentRotation == lastRotation &&
            currentOrientation == lastOrientation &&
            anchorState.value == nextAnchor
        ) {
            return
        }
        lastRotation = currentRotation
        lastOrientation = currentOrientation

        val orientationChanged = isLandscapeState.value != nextAnchor.isLandscape
        val anchorChanged = anchorState.value != nextAnchor
        isLandscapeState.value = nextAnchor.isLandscape
        anchorState.value = nextAnchor
        visualWindowWidthPx = resolveDisplayWidthPx()

        if (nextAnchor.isLandscape &&
            config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE &&
            (orientationChanged || anchorChanged)
        ) {
            unlockAnimJob?.cancel()
            unlockAnimJob = null
            isUnlockAnimatingState.value = false
            setExpanded(false, syncNow = false)
        }
        if (orientationChanged || anchorChanged) {
            collapseFallbackJob?.cancel()
            collapseFallbackJob = null
            isCollapsing = false
            syncOverlayFromCurrentState(forceLayoutUpdate = true)
        }
    }

    private fun resolveIslandAnchor(
        config: IslandConfig = IslandPreferences.getInstance(applicationContext).config.value,
        rotation: Int = resolveDisplayRotation(),
        configuration: Configuration = resources.configuration,
    ): IslandAnchorState {
        val wm = windowManager ?: getSystemService(WindowManager::class.java)
        val metrics = wm?.currentWindowMetrics
        val bounds = metrics?.bounds
        val screenW = bounds?.width()?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val screenH = bounds?.height()?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val cutout = metrics?.windowInsets?.displayCutout
        val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            rotation == Surface.ROTATION_90 ||
            rotation == Surface.ROTATION_270

        if (!isLandscape) {
            return IslandAnchorState(
                edge = IslandAnchorEdge.TOP_CENTER,
                isLandscape = false,
                anchorX = 0,
                anchorY = 0,
                cutoutWidthPx = 0,
                cutoutHeightPx = 0,
                screenWidthPx = screenW,
                screenHeightPx = screenH,
            )
        }

        if (config.landscapeBehavior == IslandConfig.LANDSCAPE_TOP_CENTER) {
            return IslandAnchorState(
                edge = IslandAnchorEdge.TOP_CENTER,
                isLandscape = true,
                anchorX = 0,
                anchorY = dpToPx(LANDSCAPE_TOP_OFFSET_DP),
                cutoutWidthPx = 0,
                cutoutHeightPx = 0,
                screenWidthPx = screenW,
                screenHeightPx = screenH,
            )
        }

        val leftRect = cutout?.boundingRectLeft?.takeIf { !it.isEmpty }
        val rightRect = cutout?.boundingRectRight?.takeIf { !it.isEmpty }
        val allRects = cutout?.boundingRects.orEmpty()
        val leftCandidate = leftRect
            ?: allRects.firstOrNull { !it.isEmpty && it.centerX() < screenW / 2 }
        val rightCandidate = rightRect
            ?: allRects.firstOrNull { !it.isEmpty && it.centerX() >= screenW / 2 }

        val marginPx = dpToPx(8)

        return when {
            leftCandidate != null -> IslandAnchorState(
                edge = IslandAnchorEdge.LEFT_CUTOUT,
                isLandscape = true,
                anchorX = (leftCandidate.right + marginPx).coerceAtLeast(marginPx),
                anchorY = leftCandidate.centerY(),
                cutoutWidthPx = leftCandidate.width().coerceAtLeast(0),
                cutoutHeightPx = leftCandidate.height().coerceAtLeast(0),
                screenWidthPx = screenW,
                screenHeightPx = screenH,
            )

            rightCandidate != null -> IslandAnchorState(
                edge = IslandAnchorEdge.RIGHT_CUTOUT,
                isLandscape = true,
                anchorX = (screenW - rightCandidate.left + marginPx).coerceAtLeast(marginPx),
                anchorY = rightCandidate.centerY(),
                cutoutWidthPx = rightCandidate.width().coerceAtLeast(0),
                cutoutHeightPx = rightCandidate.height().coerceAtLeast(0),
                screenWidthPx = screenW,
                screenHeightPx = screenH,
            )

            rotation == Surface.ROTATION_270 -> IslandAnchorState(
                edge = IslandAnchorEdge.RIGHT_CUTOUT,
                isLandscape = true,
                anchorX = dpToPx(48) + marginPx,
                anchorY = screenH / 2,
                cutoutWidthPx = 0,
                cutoutHeightPx = 0,
                screenWidthPx = screenW,
                screenHeightPx = screenH,
            )

            else -> IslandAnchorState(
                edge = IslandAnchorEdge.LEFT_CUTOUT,
                isLandscape = true,
                anchorX = dpToPx(48) + marginPx,
                anchorY = screenH / 2,
                cutoutWidthPx = 0,
                cutoutHeightPx = 0,
                screenWidthPx = screenW,
                screenHeightPx = screenH,
            )
        }
    }

    private fun resolveWindowGravity(edge: IslandAnchorEdge): Int =
        Gravity.TOP or Gravity.START

    private fun computeCenteredWindowX(
        windowWidthPx: Int,
        screenWidthPx: Int = resolveDisplayWidthPx(),
        cutoutCenterX: Int = screenWidthPx / 2,
        activeOffsetXPx: Int = 0,
        anchorEdge: IslandAnchorEdge = IslandAnchorEdge.TOP_CENTER,
        anchorXPx: Int = 0,
    ): Int = when (anchorEdge) {
        IslandAnchorEdge.LEFT_CUTOUT -> anchorXPx
        IslandAnchorEdge.RIGHT_CUTOUT -> (screenWidthPx - anchorXPx - windowWidthPx).coerceAtLeast(0)
        IslandAnchorEdge.TOP_CENTER -> {
            val centerX = cutoutCenterX + activeOffsetXPx
            (centerX - (windowWidthPx / 2f)).roundToInt()
        }
    }

    private fun resolveWindowGeometry(
        config: IslandConfig,
        anchor: IslandAnchorState,
        expanded: Boolean,
        isScreenOn: Boolean,
        isLocked: Boolean,
        isUnlockAnimating: Boolean,
        hasCharging: Boolean,
        transientSystem: SystemEventState?,
        ongoingSystem: List<SystemEventState>,
        notification: IslandNotificationState?,
        liveActivities: List<LiveActivityState>,
        media: IslandMediaState?,
        idleWidget: IdleWidgetSnapshot?,
        swappedPrimaryId: String?,
        settlingToVertical: Boolean,
        expandedPositionMode: String = IslandPreferences.DEFAULT_EXPANDED_POSITION_MODE,
        expandedOffsetXDp: Float = IslandPreferences.DEFAULT_EXPANDED_OFFSET_X_DP,
        expandedOffsetYDp: Float = IslandPreferences.DEFAULT_EXPANDED_OFFSET_Y_DP,
        previewExpandedOverride: Boolean = false,
        imagePreviewExpanded: Boolean = false,
        replyActive: Boolean = false,
    ): WindowGeometrySpec {
        val allowLockDisplay = !isLocked || !config.hideCompletelyOnLockScreen
        val effectiveExpanded = expanded || previewExpandedOverride
        val landscapeBlocked = anchor.isLandscape && config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE
        val orderedSlots = if (allowLockDisplay && !landscapeBlocked) {
            resolveOrderedIslandSlots(
                notification = notification,
                liveActivities = liveActivities,
                ongoingSystemEvents = ongoingSystem,
                media = media,
                swappedPrimaryId = swappedPrimaryId,
                landscapeAlertOnly = false,
            )
        } else {
            emptyList()
        }
        val primarySlot = orderedSlots.firstOrNull()
        val hasIncomingCall = allowLockDisplay && liveActivities.any {
            it is LiveActivityState.CallActivity && it.isIncoming
        }
        val hasActiveCall = primarySlot is IslandSlot.Call || hasIncomingCall
        val showCharging = hasCharging && !expanded && !landscapeBlocked
        val showUnlock = !isLocked && isUnlockAnimating && !expanded && !showCharging && !landscapeBlocked
        val showTransient = !showCharging && !showUnlock && !hasActiveCall && transientSystem != null && !expanded && !landscapeBlocked
        val visibleIdleWidget = if (!isLocked && !landscapeBlocked && config.enableIdleWidgets) {
            idleWidget
        } else {
            null
        }
        val hasTouchIdleWidget = primarySlot == null && visibleIdleWidget != null

        val isNotificationActive = allowLockDisplay &&
            !landscapeBlocked &&
            !showCharging &&
            !showUnlock &&
            !showTransient &&
            primarySlot is IslandSlot.Notification
        val isIncomingCallActive = allowLockDisplay &&
            !landscapeBlocked &&
            (hasIncomingCall || (primarySlot is IslandSlot.Call && primarySlot.activity.isIncoming))
        val isPresentingHorizontalCard = isNotificationActive || expanded || isIncomingCallActive

        val isFollowCameraLandscape = anchor.isLandscape &&
            !landscapeBlocked &&
            config.landscapeBehavior == IslandConfig.LANDSCAPE_FOLLOW_CAMERA
        val isVerticalSidePill = isFollowCameraLandscape
        val effectiveEdge = if (isVerticalSidePill) anchor.edge else IslandAnchorEdge.TOP_CENTER
        val gravity = resolveWindowGravity(effectiveEdge)

        val screenW = if (anchor.screenWidthPx > 0) anchor.screenWidthPx else resolveDisplayWidthPx()
        val screenH = if (anchor.screenHeightPx > 0) anchor.screenHeightPx else resolveDisplayHeightPx()
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val screenWidthDp = (screenW / density).roundToInt()
        val maxLandscapeCardDp = landscapeMaxCardWidthDp(screenWidthDp)

        val hidden = !isScreenOn || !allowLockDisplay || landscapeBlocked ||
            (isLocked && primarySlot == null) ||
            (!hasCharging && !showUnlock && transientSystem == null && primarySlot == null && visibleIdleWidget == null && config.hideWhenIdle)
        val touchHidden = expanded || hidden || showCharging || showUnlock || (showTransient && transientSystem !is SystemEventState.VolumeEvent)
        val showSplit = !touchHidden && config.enableSplitBubble && orderedSlots.size >= 2

        val pillWidthDp: Int
        val pillHeightDp: Int
        if (isVerticalSidePill) {
            val isVerticalIdle = !showCharging &&
                !showUnlock &&
                !showTransient &&
                primarySlot == null &&
                visibleIdleWidget == null
            val baseW = VERTICAL_PILL_WIDTH_DP
            val baseH = if (isVerticalIdle) VERTICAL_IDLE_HEIGHT_DP else VERTICAL_ACTIVE_HEIGHT_DP
            pillWidthDp = if (showSplit) maxOf(baseW, SPLIT_BUBBLE_SIZE_DP) else baseW
            pillHeightDp = if (showSplit) baseH + SPLIT_BUBBLE_GAP_DP + SPLIT_BUBBLE_SIZE_DP else baseH
        } else {
            val primaryWidthDp = when {
                primarySlot != null -> horizontalCollapsedWidthDp(
                    slot = primarySlot,
                    config = config,
                    isDeviceLocked = isLocked,
                    isLandscape = anchor.isLandscape,
                    maxLandscapeWidthDp = maxLandscapeCardDp,
                )
                hasTouchIdleWidget -> {
                    val base = compactIdleWidgetWidthDp(config)
                    if (anchor.isLandscape) minOf(base, maxLandscapeCardDp) else base
                }
                else -> if (anchor.isLandscape) LANDSCAPE_IDLE_WIDTH_DP else config.pillWidth
            }
            pillWidthDp = if (showSplit) {
                primaryWidthDp + SPLIT_BUBBLE_GAP_DP + SPLIT_BUBBLE_SIZE_DP
            } else {
                primaryWidthDp
            }
            pillHeightDp = when {
                primarySlot != null -> horizontalCollapsedHeightDp(primarySlot, config, anchor.isLandscape)
                hasTouchIdleWidget -> if (anchor.isLandscape) 36 else maxOf(config.pillHeight, 38)
                else -> if (anchor.isLandscape) LANDSCAPE_IDLE_HEIGHT_DP else config.pillHeight
            }
        }

        val touchVisibility = if (touchHidden) View.GONE else View.VISIBLE
        val touchFlags = if (touchHidden) TOUCH_HIDDEN_FLAGS else TOUCH_ACTIVE_FLAGS

        val wm = windowManager ?: getSystemService(WindowManager::class.java)
        val metrics = wm?.currentWindowMetrics
        val cutout = metrics?.windowInsets?.displayCutout
            ?: visualView?.rootWindowInsets?.displayCutout
            ?: displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.cutout
        val cutoutTopRect = cutout?.boundingRectTop?.takeIf { !it.isEmpty }
            ?: if (!anchor.isLandscape) {
                cutout?.boundingRects?.firstOrNull { !it.isEmpty && it.centerY() < screenH / 2 }
            } else {
                null
            }

        val resolvedCustom = config.customConfig.resolveEffective(screenWidthDp)
        val userOffsetYPx = dpToPx((config.offsetY + resolvedCustom.offsetYDp).roundToInt())
        val activeOffsetXPx = if (anchor.isLandscape) 0 else dpToPx((config.offsetX + resolvedCustom.offsetXDp).roundToInt())
        val cutoutCenterX = cutoutTopRect?.takeIf { !it.isEmpty }?.centerX() ?: (screenW / 2)

        val forcedPreview = IslandPreferences.getInstance(applicationContext).forcedPreviewState.value
        val isExpandedNow = effectiveExpanded || forcedPreview == IslandPreviewState.EXPANDED

        val chargingWidthDp = 256f.coerceAtMost((screenWidthDp.toFloat() - 28f).coerceAtLeast(160f))
        val actualCollapsedWidthDp: Float
        val actualCollapsedHeightDp: Float
        if (isVerticalSidePill) {
            actualCollapsedWidthDp = pillWidthDp.toFloat()
            actualCollapsedHeightDp = pillHeightDp.toFloat()
        } else {
            actualCollapsedWidthDp = when {
                showCharging -> chargingWidthDp
                showUnlock -> UNLOCK_PILL_WIDTH_DP.toFloat()
                showTransient || forcedPreview == IslandPreviewState.VOLUME -> {
                    if (forcedPreview == IslandPreviewState.VOLUME || transientSystem is SystemEventState.VolumeEvent) {
                        resolvedCustom.volumeWidthDp
                    } else {
                        resolvedCustom.compactWidthDp
                    }
                }
                forcedPreview == IslandPreviewState.COMPACT -> compactNotificationWidthDp(
                    isOtp = false,
                    groupCount = 1,
                    isDeviceLocked = false,
                    config = config,
                    portraitScreenWidthDp = screenWidthDp,
                ).toFloat()
                primarySlot != null -> {
                    val baseW = horizontalCollapsedWidthDp(
                        slot = primarySlot,
                        config = config,
                        isDeviceLocked = isLocked,
                        isLandscape = anchor.isLandscape,
                        maxLandscapeWidthDp = maxLandscapeCardDp,
                        portraitScreenWidthDp = screenWidthDp,
                    )
                    if (showSplit) (baseW + SPLIT_BUBBLE_GAP_DP + SPLIT_BUBBLE_SIZE_DP).toFloat() else baseW.toFloat()
                }
                hasTouchIdleWidget -> {
                    val base = if (anchor.isLandscape) {
                        minOf(resolvedCustom.idleWidthDp, maxLandscapeCardDp.toFloat())
                    } else {
                        resolvedCustom.idleWidthDp
                    }
                    if (showSplit) base + SPLIT_BUBBLE_GAP_DP + SPLIT_BUBBLE_SIZE_DP else base
                }
                else -> if (anchor.isLandscape) {
                    minOf(resolvedCustom.idleWidthDp, maxLandscapeCardDp.toFloat())
                } else {
                    resolvedCustom.idleWidthDp
                }
            }
            actualCollapsedHeightDp = when {
                showCharging -> maxOf(resolvedCustom.idleHeightDp, 34f)
                showUnlock -> UNLOCK_PILL_HEIGHT_DP.toFloat()
                showTransient || forcedPreview == IslandPreviewState.VOLUME -> maxOf(resolvedCustom.idleHeightDp, 30f)
                forcedPreview == IslandPreviewState.COMPACT -> maxOf(resolvedCustom.idleHeightDp, 34f)
                primarySlot != null -> horizontalCollapsedHeightDp(
                    slot = primarySlot,
                    config = config,
                    isLandscape = anchor.isLandscape,
                    portraitScreenWidthDp = screenWidthDp,
                ).toFloat()
                hasTouchIdleWidget -> if (anchor.isLandscape) 36f else resolvedCustom.idleHeightDp
                else -> if (anchor.isLandscape) LANDSCAPE_IDLE_HEIGHT_DP.toFloat() else resolvedCustom.idleHeightDp
            }
        }

        val hasNotifAndMusic = notification != null && media != null
        val expandedCardWidthDp = if (anchor.isLandscape) {
            LANDSCAPE_MAX_CARD_WIDTH_DP.toFloat()
        } else {
            portraitExpandedWidthDp(config, screenWidthDp).toFloat()
        }
        val expandedCardHeightDp = resolveExpandedCardHeightDp(
            primarySlot = primarySlot,
            hasIdleWidget = visibleIdleWidget != null,
            config = config,
            isDeviceLocked = isLocked,
            isLandscape = anchor.isLandscape,
            expandedPositionMode = expandedPositionMode,
            portraitScreenWidthDp = screenWidthDp,
            imagePreviewExpanded = imagePreviewExpanded,
            replyActiveForCurrent = replyActive,
            hasNotifAndMusic = hasNotifAndMusic,
            forcedPreviewState = forcedPreview,
        ).toFloat()

        val pillHeightPx = dpToPx(actualCollapsedHeightDp.roundToInt())
        val compactTopPx = if (cutoutTopRect != null && !cutoutTopRect.isEmpty) {
            ((cutoutTopRect.centerY() - pillHeightPx / 2) + userOffsetYPx).coerceAtLeast(0)
        } else {
            (dpToPx(11) + userOffsetYPx).coerceAtLeast(0)
        }
        val onCameraTopPx = if (cutoutTopRect != null && !cutoutTopRect.isEmpty) {
            ((cutoutTopRect.top - dpToPx(5)).coerceAtLeast(dpToPx(4)) + userOffsetYPx).coerceAtLeast(dpToPx(4))
        } else {
            (dpToPx(11) + userOffsetYPx).coerceAtLeast(dpToPx(4))
        }
        val belowCameraTopPx = if (cutoutTopRect != null && !cutoutTopRect.isEmpty) {
            (cutoutTopRect.bottom + dpToPx(8) + userOffsetYPx).coerceAtLeast(dpToPx(4))
        } else {
            (dpToPx(36) + userOffsetYPx).coerceAtLeast(dpToPx(4))
        }
        val targetExpandedTopPx = when (expandedPositionMode) {
            IslandPreferences.EXPANDED_POSITION_MODE_BELOW_CAMERA -> belowCameraTopPx
            IslandPreferences.EXPANDED_POSITION_MODE_CUSTOM -> {
                (onCameraTopPx + dpToPx(expandedOffsetYDp.coerceIn(-20f, 120f).roundToInt()))
                    .coerceAtLeast(dpToPx(4))
            }
            else -> onCameraTopPx
        }

        val topBreathingPx = dpToPx(8)
        val minPossibleTopPx = when (expandedPositionMode) {
            IslandPreferences.EXPANDED_POSITION_MODE_CUSTOM -> (dpToPx(4) + userOffsetYPx).coerceAtLeast(0)
            else -> minOf(
                compactTopPx,
                if (cutoutTopRect != null && !cutoutTopRect.isEmpty) {
                    ((cutoutTopRect.centerY() - dpToPx(22)) + userOffsetYPx).coerceAtLeast(0)
                } else {
                    (dpToPx(11) + userOffsetYPx).coerceAtLeast(0)
                },
                onCameraTopPx,
            )
        }
        val effOffsetY = if (anchor.isLandscape) {
            0
        } else {
            (minPossibleTopPx - topBreathingPx).coerceAtLeast(0)
        }

        val collapsedShiftYDp = if (anchor.isLandscape) {
            0f
        } else {
            ((compactTopPx - effOffsetY) / density).coerceAtLeast(0f)
        }
        val expShiftX = if (!anchor.isLandscape && expandedPositionMode == IslandPreferences.EXPANDED_POSITION_MODE_CUSTOM) {
            expandedOffsetXDp.coerceIn(-60f, 60f)
        } else {
            0f
        }
        val expShiftY = if (anchor.isLandscape) {
            0f
        } else {
            ((targetExpandedTopPx - effOffsetY) / density).coerceAtLeast(0f)
        }

        val activeVisualWDp: Float
        val activeVisualHDp: Float
        when {
            anchor.isLandscape && isExpandedNow -> {
                activeVisualWDp = maxOf(expandedCardWidthDp, resolvedCustom.expandedWidthDp) + 16f
                activeVisualHDp = maxOf(expandedCardHeightDp, resolvedCustom.expandedHeightDp) + 16f
            }
            !anchor.isLandscape && isExpandedNow -> {
                activeVisualWDp = expandedCardWidthDp + 16f + abs(expShiftX) * 2f
                activeVisualHDp = expShiftY + maxOf(expandedCardHeightDp, resolvedCustom.expandedHeightDp) + 12f
            }
            isVerticalSidePill -> {
                activeVisualWDp = maxOf(actualCollapsedWidthDp, resolvedCustom.compactWidthDp) + 16f
                activeVisualHDp = actualCollapsedHeightDp + 12f
            }
            else -> {
                activeVisualWDp = actualCollapsedWidthDp + 16f
                activeVisualHDp = (if (anchor.isLandscape) 0f else collapsedShiftYDp) + maxOf(actualCollapsedHeightDp, 34f) + 12f
            }
        }
        val tightVisualW = toEvenPx(dpToPx(activeVisualWDp.roundToInt()).coerceAtMost(screenW))
        val tightVisualH = toEvenPx(dpToPx(activeVisualHDp.roundToInt()).coerceAtMost(screenH))

        return when {
            !anchor.isLandscape -> {
                val touchW = if (touchHidden) 1 else toEvenPx(dpToPx(actualCollapsedWidthDp.roundToInt()))
                val touchH = if (touchHidden) 1 else toEvenPx(pillHeightPx)
                val visualX = computeCenteredWindowX(
                    windowWidthPx = tightVisualW,
                    screenWidthPx = screenW,
                    cutoutCenterX = cutoutCenterX,
                    activeOffsetXPx = activeOffsetXPx,
                    anchorEdge = IslandAnchorEdge.TOP_CENTER,
                )
                val touchX = if (touchHidden) {
                    0
                } else {
                    computeCenteredWindowX(
                        windowWidthPx = touchW,
                        screenWidthPx = screenW,
                        cutoutCenterX = cutoutCenterX,
                        activeOffsetXPx = activeOffsetXPx,
                        anchorEdge = IslandAnchorEdge.TOP_CENTER,
                    )
                }
                WindowGeometrySpec(
                    gravity = gravity,
                    visualX = visualX,
                    visualY = effOffsetY,
                    visualWidth = tightVisualW,
                    visualHeight = tightVisualH,
                    visualCornerOffsetYDp = 0,
                    touchX = touchX,
                    touchY = if (touchHidden) 0 else compactTopPx,
                    touchWidth = touchW,
                    touchHeight = touchH,
                    touchFlags = touchFlags,
                    touchVisibility = touchVisibility,
                    anchorEdge = effectiveEdge,
                    isLandscape = false,
                    isVerticalSidePill = false,
                    isPresentingHorizontalCard = isPresentingHorizontalCard,
                    landscapeScreenWidthDp = 0,
                    portraitScreenWidthDp = screenWidthDp,
                    screenWidthPx = screenW,
                    cutoutCenterX = cutoutCenterX,
                    activeOffsetXPx = activeOffsetXPx,
                    anchorXPx = 0,
                    expandedPositionMode = expandedPositionMode,
                    collapsedShiftXDp = 0f,
                    collapsedShiftYDp = collapsedShiftYDp,
                    expandedShiftXDp = expShiftX,
                    expandedShiftYDp = expShiftY,
                )
            }

            isVerticalSidePill -> {
                val touchW = if (touchHidden) 1 else tightVisualW
                val touchH = if (touchHidden) 1 else tightVisualH
                val offsetYPx = anchor.anchorY - screenH / 2
                val visualX = computeCenteredWindowX(
                    windowWidthPx = tightVisualW,
                    screenWidthPx = screenW,
                    anchorEdge = effectiveEdge,
                    anchorXPx = anchor.anchorX,
                )
                val touchX = if (touchHidden) {
                    0
                } else {
                    computeCenteredWindowX(
                        windowWidthPx = touchW,
                        screenWidthPx = screenW,
                        anchorEdge = effectiveEdge,
                        anchorXPx = anchor.anchorX,
                    )
                }

                WindowGeometrySpec(
                    gravity = gravity,
                    visualX = visualX,
                    visualY = offsetYPx,
                    visualWidth = tightVisualW,
                    visualHeight = tightVisualH,
                    visualCornerOffsetYDp = 0,
                    touchX = touchX,
                    touchY = if (touchHidden) 0 else offsetYPx,
                    touchWidth = touchW,
                    touchHeight = touchH,
                    touchFlags = touchFlags,
                    touchVisibility = touchVisibility,
                    anchorEdge = effectiveEdge,
                    isLandscape = true,
                    isVerticalSidePill = true,
                    isPresentingHorizontalCard = false,
                    landscapeScreenWidthDp = screenWidthDp,
                    portraitScreenWidthDp = 0,
                    screenWidthPx = screenW,
                    cutoutCenterX = screenW / 2,
                    activeOffsetXPx = 0,
                    anchorXPx = anchor.anchorX,
                    expandedPositionMode = expandedPositionMode,
                    collapsedShiftXDp = 0f,
                    collapsedShiftYDp = 0f,
                    expandedShiftXDp = 0f,
                    expandedShiftYDp = 0f,
                )
            }

            else -> {
                val topMarginPx = dpToPx(LANDSCAPE_TOP_OFFSET_DP)
                val activeLandWDp = if (isExpandedNow) LANDSCAPE_MAX_CARD_WIDTH_DP.toFloat() + 16f else actualCollapsedWidthDp + 16f
                val activeLandHDp = if (isExpandedNow) maxOf(expandedCardHeightDp + 16f, 194f) else maxOf(actualCollapsedHeightDp, 36f) + 12f
                val tightLandW = toEvenPx(dpToPx(activeLandWDp.roundToInt())).coerceAtMost(screenW)
                val tightLandH = toEvenPx(dpToPx(activeLandHDp.roundToInt())).coerceAtMost(screenH)
                val touchW = if (touchHidden) 1 else dpToPx(actualCollapsedWidthDp.roundToInt()).coerceAtMost(screenW)
                val touchH = if (touchHidden) 1 else pillHeightPx
                val visualX = computeCenteredWindowX(
                    windowWidthPx = tightLandW,
                    screenWidthPx = screenW,
                    cutoutCenterX = cutoutCenterX,
                    activeOffsetXPx = 0,
                    anchorEdge = IslandAnchorEdge.TOP_CENTER,
                )
                val touchX = if (touchHidden) {
                    0
                } else {
                    computeCenteredWindowX(
                        windowWidthPx = touchW,
                        screenWidthPx = screenW,
                        cutoutCenterX = cutoutCenterX,
                        activeOffsetXPx = 0,
                        anchorEdge = IslandAnchorEdge.TOP_CENTER,
                    )
                }

                WindowGeometrySpec(
                    gravity = gravity,
                    visualX = visualX,
                    visualY = topMarginPx,
                    visualWidth = tightLandW,
                    visualHeight = tightLandH,
                    visualCornerOffsetYDp = 0,
                    touchX = touchX,
                    touchY = if (touchHidden) 0 else topMarginPx,
                    touchWidth = touchW,
                    touchHeight = touchH,
                    touchFlags = touchFlags,
                    touchVisibility = touchVisibility,
                    anchorEdge = IslandAnchorEdge.TOP_CENTER,
                    isLandscape = true,
                    isVerticalSidePill = false,
                    isPresentingHorizontalCard = isPresentingHorizontalCard,
                    landscapeScreenWidthDp = screenWidthDp,
                    portraitScreenWidthDp = 0,
                    screenWidthPx = screenW,
                    cutoutCenterX = cutoutCenterX,
                    activeOffsetXPx = 0,
                    anchorXPx = 0,
                    expandedPositionMode = expandedPositionMode,
                    collapsedShiftXDp = 0f,
                    collapsedShiftYDp = 0f,
                    expandedShiftXDp = 0f,
                    expandedShiftYDp = 0f,
                )
            }
        }
    }

    private fun resolveDisplayWidthPx(
        wm: WindowManager? = windowManager ?: getSystemService(WindowManager::class.java),
    ): Int {
        val metricsWidth = wm?.currentWindowMetrics?.bounds?.width() ?: 0
        return if (metricsWidth > 0) metricsWidth else resources.displayMetrics.widthPixels
    }

    private fun resolveDisplayHeightPx(
        wm: WindowManager? = windowManager ?: getSystemService(WindowManager::class.java),
    ): Int {
        val metricsHeight = wm?.currentWindowMetrics?.bounds?.height() ?: 0
        return if (metricsHeight > 0) metricsHeight else resources.displayMetrics.heightPixels
    }

    private fun isOverlayInteractive(): Boolean {
        if (!isScreenOnState.value) return false
        val config = IslandPreferences.getInstance(applicationContext).config.value
        if (isLandscapeState.value && config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE) {
            return false
        }
        if (!isDeviceLocked.value) return true
        return !config.hideCompletelyOnLockScreen
    }

    private fun isSensitiveLaunchBlocked(): Boolean =
        !isScreenOnState.value || isDeviceLocked.value || isCurrentlyLocked()

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        userPresentReceived = false
                        isBouncerActive = false
                        unlockAnimationPlayedThisSession = false
                        unlockCheckJob?.cancel()
                        unlockCheckJob = null
                        unlockAnimJob?.cancel()
                        unlockAnimJob = null
                        isUnlockAnimatingState.value = false
                        sleepJob?.cancel()
                        sleepJob = null
                        peekJob?.cancel()
                        peekJob = null
                        isScreenOnState.value = false
                        isDeviceLocked.value = true
                        expandedState.value = false
                        imagePreviewExpandedState.value = false
                        touchPhysics.value = IslandTouchPhysics()
                        swappedPrimarySlotIdState.value = null
                        mediaTracker?.setExpanded(false)
                        mediaTracker?.setDeviceLocked(true)
                        mediaTracker?.setSuspended(true)
                        notificationTracker?.setExpanded(false)
                        notificationTracker?.clearSensitiveOnLock()
                        systemEventTracker?.clearTransientEvent()
                        idleWidgetTracker?.updateDeviceState(screenOn = false, unlocked = false)
                        if (activeTabState.value == IslandTab.NOTIFICATION) {
                            activeTabState.value = IslandTab.MUSIC
                        }
                        cancelPendingLockAttach()
                        detachLockWidgetImmediately()
                        unregisterDisplayListener()
                        unregisterLockWidgetReceiver()
                        verticalSettleJob?.cancel()
                        verticalSettleJob = null
                        isSettlingToVerticalState.value = false
                        lastLandscapeHorizontalCard = false
                        sleepNow()
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        isScreenOnState.value = true
                        isBouncerActive = false
                        registerDisplayListener()
                        if (WidgetPrefs.isLockWidgetsEnabled(applicationContext)) {
                            registerLockWidgetReceiver()
                        }
                        handleDisplayOrConfigChange()
                        val locked = isCurrentlyLocked()
                        if (locked) {
                            userPresentReceived = false
                        }
                        if (!locked && userPresentReceived) {
                            handleDeviceUnlocked(fromUserPresent = true)
                            return
                        }
                        if (locked) {
                            lockWidgetSnapshotState.value = readLockWidgetSnapshot(applicationContext)
                        }
                        idleWidgetTracker?.updateDeviceState(screenOn = true, unlocked = !locked)
                        scheduleScreenOnLockWidgetCheck()
                        applyLockState(locked)
                        if (locked) {
                            launchUnlockRecheck()
                        }
                    }

                    Intent.ACTION_USER_PRESENT -> {
                        userPresentReceived = true
                        isBouncerActive = false
                        unlockCheckJob?.cancel()
                        unlockCheckJob = null
                        isScreenOnState.value = true
                        cancelPendingLockAttach()
                        detachLockWidgetImmediately()
                        handleDeviceUnlocked(fromUserPresent = true)
                    }

                    Intent.ACTION_DATE_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED,
                    -> {
                        if (keyguardManager?.isKeyguardLocked == true &&
                            powerManager?.isInteractive == true &&
                            WidgetPrefs.isLockWidgetsEnabled(applicationContext)
                        ) {
                            lockWidgetSnapshotState.value = readLockWidgetSnapshot(applicationContext)
                            syncOverlayFromCurrentState()
                        }
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        screenReceiver = receiver
    }

    private fun registerLockWidgetReceiver() {
        if (lockWidgetReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == WidgetPrefs.ACTION_LOCK_WIDGETS_UPDATED) {
                    isBouncerActive = false
                    if (keyguardManager?.isKeyguardLocked == true &&
                        powerManager?.isInteractive == true
                    ) {
                        lockWidgetSnapshotState.value = readLockWidgetSnapshot(applicationContext)
                    }
                    syncOverlayFromCurrentState(forceLayoutUpdate = true)
                }
            }
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(WidgetPrefs.ACTION_LOCK_WIDGETS_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        lockWidgetReceiver = receiver
    }

    private fun unregisterLockWidgetReceiver() {
        val receiver = lockWidgetReceiver ?: return
        lockWidgetReceiver = null
        runCatching { unregisterReceiver(receiver) }
    }

    private fun launchUnlockRecheck() {
        unlockCheckJob?.cancel()
        unlockCheckJob = serviceScope.launch {
            delay(UNLOCK_RECHECK_FIRST_MS)
            if (!isScreenOnState.value || userPresentReceived) return@launch
            if (!isCurrentlyLocked()) {
                handleDeviceUnlocked()
                return@launch
            }
            delay(UNLOCK_RECHECK_SECOND_MS - UNLOCK_RECHECK_FIRST_MS)
            if (!isScreenOnState.value || userPresentReceived) return@launch
            if (!isCurrentlyLocked()) {
                handleDeviceUnlocked()
            }
        }
    }

    private fun applyLockState(locked: Boolean) {
        if (!locked) {
            handleDeviceUnlocked(fromUserPresent = false)
            return
        }
        isDeviceLocked.value = true
        val hideCompletely = IslandPreferences.getInstance(applicationContext).config.value.hideCompletelyOnLockScreen
        mediaTracker?.setDeviceLocked(true)
        mediaTracker?.setSuspended(!isScreenOnState.value || hideCompletely)
        idleWidgetTracker?.updateDeviceState(screenOn = isScreenOnState.value, unlocked = false)
        if (hideCompletely) {
            expandedState.value = false
            sleepNow()
            syncLockWidgetWindow()
        } else {
            syncOverlayFromCurrentState()
        }
    }

    private fun handleDeviceUnlocked(fromUserPresent: Boolean = false) {
        val wasLocked = isDeviceLocked.value
        unlockCheckJob?.cancel()
        unlockCheckJob = null
        awaitingScreenOnAttachDelay = false
        isDeviceLocked.value = false
        detachLockWidgetImmediately()
        mediaTracker?.setDeviceLocked(false)
        mediaTracker?.setSuspended(!isScreenOnState.value)
        idleWidgetTracker?.updateDeviceState(screenOn = isScreenOnState.value, unlocked = true)
        if (fromUserPresent || wasLocked) {
            triggerUnlockAnimationIfEligible()
        }
        syncOverlayFromCurrentState()
    }

    private fun triggerUnlockAnimationIfEligible() {
        if (unlockAnimationPlayedThisSession) return
        val config = IslandPreferences.getInstance(applicationContext).config.value
        if (!config.enableUnlockAnimation) return
        if (!isScreenOnState.value) return
        if (isLandscapeState.value && config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE) return
        unlockAnimationPlayedThisSession = true
        unlockAnimJob?.cancel()
        isUnlockAnimatingState.value = true
        unlockAnimJob = serviceScope.launch {
            delay(UNLOCK_ANIMATION_DURATION_MS)
            isUnlockAnimatingState.value = false
            unlockAnimJob = null
        }
    }

    private fun sleepNow(forceLayoutUpdate: Boolean = false) {
        sleepJob?.cancel()
        sleepJob = null
        collapseFallbackJob?.cancel()
        collapseFallbackJob = null
        isCollapsing = false
        isOverlayAwake = false
        val hiddenGeo = windowGeometryState.value.copy(
            touchX = 0,
            touchY = 0,
            touchWidth = 1,
            touchHeight = 1,
            touchFlags = TOUCH_HIDDEN_FLAGS,
            touchVisibility = View.GONE,
        )
        updateTouchLayoutIfChanged(
            geometry = hiddenGeo,
            forceLayoutUpdate = forceLayoutUpdate,
        )
        updateVisualLayoutIfChanged(
            visibility = View.GONE,
            flags = VISUAL_COLLAPSED_FLAGS,
            geometry = hiddenGeo,
            forceLayoutUpdate = forceLayoutUpdate,
        )
        lifecycleOwner?.setSleeping(true)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        if (visualView != null) return

        val wm = getSystemService(WindowManager::class.java) ?: return
        val preferences = IslandPreferences.getInstance(applicationContext)
        val media = mediaTracker ?: MediaSessionTracker(
            context = applicationContext,
            listenerComponent = ComponentName(this, IslandNotificationListener::class.java),
        ).also {
            mediaTracker = it
            it.start()
        }
        val liveActivities = liveActivityTracker ?: LiveActivityTracker(applicationContext).also {
            liveActivityTracker = it
        }
        val notifications = notificationTracker ?: NotificationTracker(applicationContext).also {
            notificationTracker = it
        }
        val charging = chargingTracker ?: ChargingTracker(applicationContext).also {
            chargingTracker = it
            it.start()
        }
        val systemEvents = systemEventTracker ?: SystemEventTracker(applicationContext).also {
            systemEventTracker = it
            it.start()
        }
        val idleWidgets = idleWidgetTracker ?: IdleWidgetTracker(applicationContext).also {
            idleWidgetTracker = it
            it.updateDeviceState(screenOn = isScreenOnState.value, unlocked = !isDeviceLocked.value)
        }

        val owner = OverlayLifecycleOwner().apply { onAttach() }

        val initialConfig = preferences.config.value
        val initialLocked = isDeviceLocked.value
        val allowInitialLockDisplay = !initialLocked || !initialConfig.hideCompletelyOnLockScreen
        val initialVisibleNotif = if (allowInitialLockDisplay) {
            notifications.notificationState.value
        } else {
            null
        }
        val initialLive = if (allowInitialLockDisplay) liveActivities.activities.value else emptyList()
        val initialOngoingSystem = if (allowInitialLockDisplay) {
            filterOngoingSystemForLock(systemEvents.ongoingIndicators.value, initialLocked)
        } else {
            emptyList()
        }
        val initialTransientSystem = if (allowInitialLockDisplay) {
            filterTransientSystemForLock(systemEvents.transientEvent.value, initialLocked)
        } else {
            null
        }
        val initialIdleWidget = if (!initialLocked && initialConfig.enableIdleWidgets) {
            idleWidgets.snapshot.value
        } else {
            null
        }
        val initialHasPrivateLive = initialLive.any { it !is LiveActivityState.TimerActivity }
        val initialHasPrivateSystem = initialOngoingSystem.any { it is SystemEventState.SystemBadgeEvent }
        val initialVisualFlags = computeVisualFlags(
            expanded = false,
            isScreenOn = isScreenOnState.value,
            isLocked = initialLocked,
            hideCompletelyOnLockScreen = initialConfig.hideCompletelyOnLockScreen,
            hasNotification = initialVisibleNotif != null,
            hasPrivateLive = initialHasPrivateLive,
            hasPrivateSystem = initialHasPrivateSystem,
            inlineReplyActive = false,
            hasInteractiveTransient = initialTransientSystem != null,
        )
        val initialMedia = if (allowInitialLockDisplay) media.mediaState.value else null
        val initialUnlockAnimating = !initialLocked && isUnlockAnimatingState.value
        val initialAnchor = resolveIslandAnchor(config = initialConfig)
        isLandscapeState.value = initialAnchor.isLandscape
        anchorState.value = initialAnchor
        val initialGeometry = resolveWindowGeometry(
            config = initialConfig,
            anchor = initialAnchor,
            expanded = false,
            isScreenOn = isScreenOnState.value,
            isLocked = initialLocked,
            isUnlockAnimating = initialUnlockAnimating,
            hasCharging = allowInitialLockDisplay && charging.chargingState.value != null,
            transientSystem = initialTransientSystem,
            ongoingSystem = initialOngoingSystem,
            notification = initialVisibleNotif,
            liveActivities = initialLive,
            media = initialMedia,
            idleWidget = initialIdleWidget,
            swappedPrimaryId = swappedPrimarySlotIdState.value,
            settlingToVertical = false,
        )
        windowGeometryState.value = initialGeometry
        visualWindowWidthPx = initialGeometry.visualWidth
        visualWindowHeightPx = initialGeometry.visualHeight
        val fixedVisualParams = WindowManager.LayoutParams(
            initialGeometry.visualWidth,
            initialGeometry.visualHeight,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            initialVisualFlags or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = initialGeometry.gravity
            x = initialGeometry.visualX
            y = initialGeometry.visualY
            windowAnimations = 0
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                val maxRefreshRate = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.supportedModes?.maxByOrNull { it.refreshRate }?.refreshRate ?: 0f
                if (maxRefreshRate > 0f) {
                    preferredRefreshRate = maxRefreshRate
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val composeVisualView = ComposeView(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
            }
            filterTouchesWhenObscured = true
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE && expandedState.value) {
                    setExpanded(false)
                }
                false
            }
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    MaterialSurface(
                        modifier = Modifier.fillMaxSize(),
                        color = androidx.compose.ui.graphics.Color.Transparent,
                        contentColor = androidx.compose.ui.graphics.Color.White,
                        shadowElevation = 0.dp,
                    ) {
                    val config by preferences.config.collectAsStateWithLifecycle()
                    val forcedPreviewState by preferences.forcedPreviewState.collectAsStateWithLifecycle()
                    val activeMedia by media.mediaState.collectAsStateWithLifecycle()
                    val activeNotification by notifications.notificationState.collectAsStateWithLifecycle()
                    val activeLive by liveActivities.activities.collectAsStateWithLifecycle()
                    val swappedPrimarySlotId by swappedPrimarySlotIdState.collectAsStateWithLifecycle()
                    val activeReplyTarget by notifications.activeReplyTarget.collectAsStateWithLifecycle()
                    val drafts by notifications.drafts.collectAsStateWithLifecycle()
                    val activeCharging by charging.chargingState.collectAsStateWithLifecycle()
                    val isExpanded by expandedState.collectAsStateWithLifecycle()
                    val activeTab by activeTabState.collectAsStateWithLifecycle()
                    val slideDirection by slideDirectionState.collectAsStateWithLifecycle()
                    val isScreenOn by isScreenOnState.collectAsStateWithLifecycle()
                    val deviceLocked by isDeviceLocked.collectAsStateWithLifecycle()
                    val currentGeometry by windowGeometryState.collectAsStateWithLifecycle()
                    val landscape = currentGeometry.isLandscape
                    val isUnlockAnimating by isUnlockAnimatingState.collectAsStateWithLifecycle()
                    val systemTransient by systemEvents.transientEvent.collectAsStateWithLifecycle()
                    val systemOngoing by systemEvents.ongoingIndicators.collectAsStateWithLifecycle()
                    val idleWidgetSnapshot by idleWidgets.snapshot.collectAsStateWithLifecycle()
                    val idleWidgetMode by idleWidgets.activeMode.collectAsStateWithLifecycle()
                    val currentTouchPhysics by touchPhysics.collectAsStateWithLifecycle()
                    val isWindowSecureApplied by isWindowSecureAppliedState.collectAsStateWithLifecycle()

                    val previewExpandedOverride by preferences.previewExpandedOverride.collectAsStateWithLifecycle()
                    val displayRotation by displayRotationState.collectAsStateWithLifecycle()
                    val landscapePositionMode by preferences.landscapePositionMode.collectAsStateWithLifecycle()

                    val showOnCurrentLockState = !deviceLocked || !config.hideCompletelyOnLockScreen
                    val landscapeBlocked = landscape && config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE
                    val landscapeAlertOnly = false
                    val allowContent = showOnCurrentLockState && !landscapeBlocked

                    IslandPillContent(
                        config = config,
                        expanded = (isExpanded || previewExpandedOverride) && allowContent,
                        activeTab = activeTab,
                        slideDirection = slideDirection,
                        isScreenOn = isScreenOn,
                        isDeviceLocked = deviceLocked,
                        isLandscape = landscape,
                        isLandscapeAlertOnly = landscapeAlertOnly,
                        anchorEdge = currentGeometry.anchorEdge,
                        isVerticalSidePill = currentGeometry.isVerticalSidePill,
                        anchorCornerOffsetYDp = currentGeometry.visualCornerOffsetYDp,
                        landscapeScreenWidthDp = currentGeometry.landscapeScreenWidthDp,
                        portraitFullWidthDp = currentGeometry.portraitScreenWidthDp,
                        displayRotation = displayRotation,
                        landscapePositionMode = landscapePositionMode,
                        isUnlockAnimating = isUnlockAnimating && !deviceLocked,
                        touchPhysics = currentTouchPhysics,
                        charging = if (allowContent) activeCharging else null,
                        transientSystemEvent = if (allowContent) systemTransient else null,
                        ongoingSystemEvents = if (allowContent) systemOngoing else emptyList(),
                        notification = if (allowContent) activeNotification else null,
                        liveActivities = if (allowContent) activeLive else emptyList(),
                        media = if (allowContent) activeMedia else null,
                        idleWidget = if (!deviceLocked && allowContent) idleWidgetSnapshot else null,
                        idleWidgetMode = idleWidgetMode,
                        swappedPrimarySlotId = if (allowContent) swappedPrimarySlotId else null,
                        activeReplyTarget = if (deviceLocked || landscapeBlocked) null else activeReplyTarget,
                        drafts = if (deviceLocked || landscapeBlocked) emptyMap() else drafts,
                        forcedPreviewState = forcedPreviewState,
                        isWindowSecureApplied = isWindowSecureApplied,
                        expandedPositionMode = currentGeometry.expandedPositionMode,
                        collapsedShiftXDp = currentGeometry.collapsedShiftXDp.dp,
                        collapsedShiftYDp = currentGeometry.collapsedShiftYDp.dp,
                        expandedShiftXDp = currentGeometry.expandedShiftXDp.dp,
                        expandedShiftYDp = currentGeometry.expandedShiftYDp.dp,
                        onImagePreviewExpandedChanged = { imagePreviewExpandedState.value = it },
                        onCollapseAnimationSettled = ::handleCollapseAnimationSettled,
                        onToggleExpanded = {
                            if (!isOverlayInteractive()) return@IslandPillContent
                            setExpanded(!expandedState.value)
                        },
                        onCollapse = { setExpanded(false) },
                        onSelectTab = ::selectTabDirect,
                        onHorizontalSwipe = ::handleHorizontalSwipe,
                        onSwapSplitBubble = ::swapPrimaryAndSecondary,
                        onToggleTorchOff = {
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            systemEvents.toggleTorchOff(isUnlocked = true)
                        },
                        onTogglePlayPause = {
                            if (!isOverlayInteractive()) return@IslandPillContent
                            media.togglePlayPause()
                        },
                        onSkipNext = {
                            if (!isOverlayInteractive()) return@IslandPillContent
                            media.skipNext()
                        },
                        onSkipPrevious = {
                            if (!isOverlayInteractive()) return@IslandPillContent
                            media.skipPrevious()
                        },
                        onSeek = { positionMs ->
                            if (!isOverlayInteractive()) return@IslandPillContent
                            media.seekTo(positionMs)
                        },
                        onOpenPlayer = {
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            setExpanded(false)
                            media.openPlayerApp()
                        },
                        onOpenNotification = {
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            setExpanded(false)
                            notifications.openNotification()
                        },
                        onDismissNotification = {
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            setExpanded(false)
                            notifications.dismiss()
                        },
                        onOpenNotificationShade = {
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            setExpanded(false)
                            performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                        },
                        onSelectGroupedNotification = { index ->
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            notifications.selectGroupedNotification(index)
                        },
                        onTriggerNotificationAction = { key, action ->
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            notifications.triggerAction(key, action) {
                                setExpanded(false)
                            }
                        },
                        onTriggerLiveAction = { action ->
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            liveActivities.triggerAction(action)
                        },
                        onOpenLiveActivity = { activity ->
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            setExpanded(false)
                            liveActivities.openActivity(activity)
                        },
                        onUpdateReplyDraft = { key, text ->
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            notifications.updateReplyDraft(key, text)
                        },
                        onSendReply = {
                            if (isSensitiveLaunchBlocked()) return@IslandPillContent
                            notifications.sendActiveReply {
                                setExpanded(false)
                            }
                        },
                        onCancelReply = { clearDraft ->
                            notifications.cancelReply(clearDraft = clearDraft)
                            syncOverlayFromCurrentState()
                        },
                    )
                    }
                }
            }
        }

        val compactTouchParams = WindowManager.LayoutParams(
            initialGeometry.touchWidth,
            initialGeometry.touchHeight,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            initialGeometry.touchFlags or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = initialGeometry.gravity
            x = initialGeometry.touchX
            y = initialGeometry.touchY
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val dragThresholdPx = dpToPx(SWIPE_THRESHOLD_DP).toFloat()
        val maxPullXPx = dpToPx(MAX_JELLY_PULL_X_DP).toFloat()
        val maxPullYPx = dpToPx(MAX_JELLY_PULL_Y_DP).toFloat()
        var downX = 0f
        var downY = 0f
        var rawTouchDownX = 0f
        var rawTouchDownY = 0f
        var switchedByFling = false
        val touchGestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean {
                    if (!isOverlayInteractive()) return false
                    downX = e.rawX
                    downY = e.rawY
                    switchedByFling = false
                    return true
                }

                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    if (!isOverlayInteractive()) return false
                    if (isSplitBubbleVisible() && isTapOnSplitBubble(e.x, e.y)) {
                        swapPrimaryAndSecondary()
                        performLightHaptic()
                    } else {
                        setExpanded(true)
                    }
                    return true
                }

                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float,
                ): Boolean {
                    if (!isOverlayInteractive()) return false
                    val dx = e2.rawX - (e1?.rawX ?: downX)
                    val dy = e2.rawY - (e1?.rawY ?: downY)
                    if (abs(dx) > abs(dy) && (abs(dx) > dragThresholdPx || abs(velocityX) > MIN_FLING_PX_S)) {
                        switchedByFling = true
                        handleHorizontalSwipe(dx)
                        return true
                    }
                    if (abs(dy) > abs(dx) && dy < 0f && (abs(dy) > dragThresholdPx || velocityY < -MIN_FLING_PX_S)) {
                        switchedByFling = true
                        dismissActiveNotificationWithHaptic()
                        return true
                    }
                    return false
                }
            },
        )

        val compactTouchView = View(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            filterTouchesWhenObscured = true
            visibility = initialGeometry.touchVisibility
            setOnTouchListener { _, event ->
                if (!isOverlayInteractive()) {
                    touchPhysics.value = IslandTouchPhysics()
                    return@setOnTouchListener false
                }
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        rawTouchDownX = event.rawX
                        rawTouchDownY = event.rawY
                        touchPhysics.value = IslandTouchPhysics(isPressed = true, dragX = 0f, dragY = 0f)
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val rawDx = event.rawX - rawTouchDownX
                        val rawDy = event.rawY - rawTouchDownY
                        touchPhysics.value = IslandTouchPhysics(
                            isPressed = true,
                            dragX = appleRubberBand(rawDx, maxPullXPx),
                            dragY = appleRubberBand(rawDy, maxPullYPx),
                        )
                    }

                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL,
                    -> {
                        touchPhysics.value = IslandTouchPhysics()
                    }
                }
                val handled = touchGestureDetector.onTouchEvent(event)
                if (!handled && event.actionMasked == MotionEvent.ACTION_UP && !switchedByFling) {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > abs(dy) && abs(dx) > dragThresholdPx) {
                        handleHorizontalSwipe(dx)
                        return@setOnTouchListener true
                    }
                    if (abs(dy) > abs(dx) && dy < -dragThresholdPx) {
                        dismissActiveNotificationWithHaptic()
                        return@setOnTouchListener true
                    }
                }
                handled
            }
        }

        val initialShouldRender = computeShouldRender(
            isScreenOn = isScreenOnState.value,
            isDeviceLocked = initialLocked,
            isLandscape = initialAnchor.isLandscape,
            expanded = expandedState.value,
            isUnlockAnimating = initialUnlockAnimating,
            hasCharging = allowInitialLockDisplay && charging.chargingState.value != null,
            hasTransientSystem = initialTransientSystem != null,
            hasOngoingSystem = initialOngoingSystem.isNotEmpty(),
            hasNotification = initialVisibleNotif != null,
            liveActivities = initialLive,
            hasMedia = initialMedia != null,
            hasIdleWidget = initialIdleWidget != null,
            hideWhenIdle = initialConfig.hideWhenIdle,
            hideCompletelyOnLockScreen = initialConfig.hideCompletelyOnLockScreen,
            landscapeBehavior = initialConfig.landscapeBehavior,
        )
        val initialVisualVisibility = if (initialShouldRender) View.VISIBLE else View.GONE
        composeVisualView.visibility = initialVisualVisibility
        if (!initialShouldRender) {
            compactTouchView.visibility = View.GONE
        }

        windowManager = wm
        lifecycleOwner = owner
        visualParams = fixedVisualParams
        visualView = composeVisualView
        touchParams = compactTouchParams
        touchView = compactTouchView

        wm.addView(composeVisualView, fixedVisualParams)
        wm.addView(compactTouchView, compactTouchParams)
        syncOnAttach(composeVisualView)
        syncOnAttach(compactTouchView)

        cachedVisualWindow = CachedWindowState(
            visibility = initialVisualVisibility,
            flags = fixedVisualParams.flags,
            gravity = initialGeometry.gravity,
            x = initialGeometry.visualX,
            y = initialGeometry.visualY,
            width = initialGeometry.visualWidth,
            height = initialGeometry.visualHeight,
        )
        cachedTouchWindow = CachedWindowState(
            visibility = if (initialShouldRender) initialGeometry.touchVisibility else View.GONE,
            flags = initialGeometry.touchFlags,
            gravity = initialGeometry.gravity,
            x = initialGeometry.touchX,
            y = initialGeometry.touchY,
            width = initialGeometry.touchWidth,
            height = initialGeometry.touchHeight,
        )
        isOverlayAwake = initialShouldRender
        if (!initialShouldRender) {
            owner.setSleeping(true)
        }

        verticalSettleJob?.cancel()
        verticalSettleJob = null
        isSettlingToVerticalState.value = false
        lastLandscapeHorizontalCard = false
        lockWidgetObserverJob?.cancel()
        lockWidgetObserverJob = serviceScope.launch {
            WidgetPrefs.getInstance(applicationContext).lockConfig.collect {
                syncOverlayFromCurrentState(forceLayoutUpdate = true)
            }
        }

        overlayObserverJob?.cancel()
        overlayObserverJob = serviceScope.launch {
            val expPosFlow = combine(
                preferences.expandedPositionMode,
                preferences.expandedOffsetXDp,
                preferences.expandedOffsetYDp,
                preferences.previewExpandedOverride,
                imagePreviewExpandedState,
            ) { mode, x, y, preview, imgPreview ->
                ExpandedPosState(mode, x, y, preview, imgPreview)
            }
            val uiFlow = combine(
                preferences.config,
                expandedState,
                swappedPrimarySlotIdState,
                anchorState,
                expPosFlow,
            ) { config, expanded, swappedSlotId, anchor, expPos ->
                WindowUiState(
                    config = config,
                    expanded = expanded || expPos.previewExpandedOverride,
                    swappedPrimarySlotId = swappedSlotId,
                    anchor = anchor,
                    settlingToVertical = isSettlingToVerticalState.value,
                    expandedPositionMode = expPos.mode,
                    expandedOffsetXDp = expPos.x,
                    expandedOffsetYDp = expPos.y,
                    previewExpandedOverride = expPos.previewExpandedOverride,
                    imagePreviewExpanded = expPos.imagePreviewExpanded,
                )
            }
            val notifLiveFlow = combine(
                notifications.notificationState,
                liveActivities.activities,
                notifications.activeReplyTarget,
                isDeviceLocked,
            ) { notification, liveList, replyTarget, locked ->
                NotifLiveState(
                    notification = notification,
                    liveActivities = liveList,
                    inlineReplyActive = !locked && replyTarget != null,
                    isDeviceLocked = locked,
                )
            }
            val mediaChargingScreenFlow = combine(
                media.mediaState,
                charging.chargingState,
                isScreenOnState,
                isUnlockAnimatingState,
            ) { activeMedia, activeCharging, isScreenOn, unlockAnimating ->
                DeviceMediaState(
                    media = activeMedia,
                    hasCharging = activeCharging != null,
                    isScreenOn = isScreenOn,
                    isUnlockAnimating = unlockAnimating,
                )
            }
            val systemIdleFlow = combine(
                systemEvents.transientEvent,
                systemEvents.ongoingIndicators,
                idleWidgets.snapshot,
            ) { sysTransient, sysOngoing, idleSnap ->
                Triple(sysTransient, sysOngoing, idleSnap)
            }
            combine(uiFlow, notifLiveFlow, mediaChargingScreenFlow, systemIdleFlow) { ui, nl, dev, sys ->
                val allowLockDisplay = !nl.isDeviceLocked || !ui.config.hideCompletelyOnLockScreen
                val locked = nl.isDeviceLocked
                OverlaySnapshot(
                    config = ui.config,
                    notification = if (allowLockDisplay) nl.notification else null,
                    liveActivities = if (allowLockDisplay) nl.liveActivities else emptyList(),
                    transientSystem = if (allowLockDisplay) filterTransientSystemForLock(sys.first, locked) else null,
                    ongoingSystem = if (allowLockDisplay) filterOngoingSystemForLock(sys.second, locked) else emptyList(),
                    inlineReplyActive = nl.inlineReplyActive,
                    isDeviceLocked = locked,
                    media = if (allowLockDisplay) dev.media else null,
                    hasCharging = allowLockDisplay && dev.hasCharging,
                    isUnlockAnimating = !locked && dev.isUnlockAnimating,
                    idleWidget = if (!locked && ui.config.enableIdleWidgets) sys.third else null,
                    isScreenOn = dev.isScreenOn,
                    isLandscape = ui.anchor.isLandscape,
                    anchor = ui.anchor,
                    settlingToVertical = ui.settlingToVertical,
                    expanded = ui.expanded,
                    swappedPrimarySlotId = ui.swappedPrimarySlotId,
                    expandedPositionMode = ui.expandedPositionMode,
                    expandedOffsetXDp = ui.expandedOffsetXDp,
                    expandedOffsetYDp = ui.expandedOffsetYDp,
                    previewExpandedOverride = ui.previewExpandedOverride,
                    imagePreviewExpanded = ui.imagePreviewExpanded,
                )
            }.collect { snapshot ->
                applyOverlaySnapshot(snapshot)
            }
        }
    }

    private fun syncOnAttach(view: View) {
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    syncOverlayFromCurrentState()
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            },
        )
    }

    private fun syncOverlayFromCurrentState(forceLayoutUpdate: Boolean = false) {
        if (windowManager == null || visualView == null) return
        val prefs = IslandPreferences.getInstance(applicationContext)
        val config = prefs.config.value
        val currentAnchor = resolveIslandAnchor(config = config)
        isLandscapeState.value = currentAnchor.isLandscape
        if (anchorState.value != currentAnchor) {
            anchorState.value = currentAnchor
        }
        val locked = isDeviceLocked.value
        val allowLockDisplay = !locked || !config.hideCompletelyOnLockScreen
        val notif = if (allowLockDisplay) notificationTracker?.notificationState?.value else null
        val live = if (allowLockDisplay) liveActivityTracker?.activities?.value.orEmpty() else emptyList()
        val sysTransient = if (allowLockDisplay) {
            filterTransientSystemForLock(systemEventTracker?.transientEvent?.value, locked)
        } else {
            null
        }
        val sysOngoing = if (allowLockDisplay) {
            filterOngoingSystemForLock(systemEventTracker?.ongoingIndicators?.value.orEmpty(), locked)
        } else {
            emptyList()
        }
        val media = if (allowLockDisplay) mediaTracker?.mediaState?.value else null
        val idleWidget = if (!locked && config.enableIdleWidgets) idleWidgetTracker?.snapshot?.value else null
        val replyActive = !locked && notificationTracker?.activeReplyTarget?.value != null
        val expMode = prefs.expandedPositionMode.value
        val expX = prefs.expandedOffsetXDp.value
        val expY = prefs.expandedOffsetYDp.value
        val expPreview = prefs.previewExpandedOverride.value
        applyOverlaySnapshot(
            snapshot = OverlaySnapshot(
                config = config,
                notification = notif,
                liveActivities = live,
                transientSystem = sysTransient,
                ongoingSystem = sysOngoing,
                inlineReplyActive = replyActive,
                media = media,
                hasCharging = allowLockDisplay && chargingTracker?.chargingState?.value != null,
                isUnlockAnimating = !locked && isUnlockAnimatingState.value,
                idleWidget = idleWidget,
                isScreenOn = isScreenOnState.value,
                isDeviceLocked = locked,
                isLandscape = currentAnchor.isLandscape,
                anchor = currentAnchor,
                settlingToVertical = isSettlingToVerticalState.value,
                expanded = expandedState.value || expPreview,
                swappedPrimarySlotId = swappedPrimarySlotIdState.value,
                expandedPositionMode = expMode,
                expandedOffsetXDp = expX,
                expandedOffsetYDp = expY,
                previewExpandedOverride = expPreview,
                imagePreviewExpanded = imagePreviewExpandedState.value,
            ),
            forceLayoutUpdate = forceLayoutUpdate,
        )
    }

    private fun applyOverlaySnapshot(
        snapshot: OverlaySnapshot,
        forceLayoutUpdate: Boolean = false,
    ) {
        if (windowManager == null || visualView == null) return
        val currentAnchor = resolveIslandAnchor(config = snapshot.config)
        isLandscapeState.value = currentAnchor.isLandscape
        if (anchorState.value != currentAnchor) {
            anchorState.value = currentAnchor
        }
        val mediaSuspended = !snapshot.isScreenOn ||
            (snapshot.isDeviceLocked && snapshot.config.hideCompletelyOnLockScreen)
        mediaTracker?.setSuspended(mediaSuspended)

        val landscapeAlertOnly = false
        val landscapeBlocked = snapshot.isLandscape &&
            snapshot.config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE

        val hasMedia = snapshot.media != null
        notificationTracker?.setHasActiveMusic(hasMedia && !landscapeAlertOnly)

        val hasIncomingCall = snapshot.liveActivities.any {
            it is LiveActivityState.CallActivity && it.isIncoming
        }
        if (hasIncomingCall && !lastHasIncomingCall) {
            swappedPrimarySlotIdState.value = null
            if (expandedState.value) {
                setExpanded(false, syncNow = false)
            }
        }
        lastHasIncomingCall = hasIncomingCall

        val nextNotif = snapshot.notification
        val nextKey = nextNotif?.key
        if (nextKey == null) {
            if (lastNotificationKey != null) {
                lastNotificationKey = null
                lastAlertEpoch = -1L
                lastAlertSequenceId = -1L
                peekJob?.cancel()
                peekJob = null
                userInteractedWithNotification = false
                if (swappedPrimarySlotIdState.value == "NOTIF") {
                    swappedPrimarySlotIdState.value = null
                }
                if (hasMedia) {
                    slideDirectionState.value = if (snapshot.config.invertSwipe) 1 else -1
                    activeTabState.value = IslandTab.MUSIC
                }
            }
        } else {
            val wasShowingNotification = lastNotificationKey != null
            val epochChanged = nextNotif.alertEpoch != lastAlertEpoch
            val sequenceChanged = nextNotif.alertSequenceId != lastAlertSequenceId
            lastNotificationKey = nextKey
            lastAlertEpoch = nextNotif.alertEpoch
            lastAlertSequenceId = nextNotif.alertSequenceId
            if (epochChanged) {
                userInteractedWithNotification = false
                slideDirectionState.value = if (snapshot.config.invertSwipe) -1 else 1
                val wasOnNotifTab = activeTabState.value == IslandTab.NOTIFICATION
                activeTabState.value = IslandTab.NOTIFICATION
                if (!hasIncomingCall) {
                    swappedPrimarySlotIdState.value = null
                }
                if (expandedState.value && (!wasShowingNotification || !wasOnNotifTab)) {
                    setExpanded(false, syncNow = false)
                }
                scheduleNotificationPeek()
            } else {
                if (sequenceChanged) {
                    scheduleNotificationPeek()
                }
                if (!hasMedia && activeTabState.value != IslandTab.NOTIFICATION) {
                    activeTabState.value = IslandTab.NOTIFICATION
                }
            }
        }

        if (nextNotif == null && hasMedia && activeTabState.value != IslandTab.MUSIC) {
            activeTabState.value = IslandTab.MUSIC
        }

        val activeCallList = snapshot.liveActivities.filterIsInstance<LiveActivityState.CallActivity>()
        val hasExpandableContent = when {
            landscapeBlocked -> false
            landscapeAlertOnly -> nextNotif != null || activeCallList.isNotEmpty()
            else -> nextNotif != null ||
                snapshot.liveActivities.isNotEmpty() ||
                snapshot.ongoingSystem.isNotEmpty() ||
                hasMedia ||
                snapshot.idleWidget != null ||
                !snapshot.config.hideWhenIdle
        }
        if (expandedState.value && !hasExpandableContent) {
            setExpanded(false, syncNow = false)
        }

        val expandedNow = expandedState.value
        val provisionalGeometry = resolveWindowGeometry(
            config = snapshot.config,
            anchor = currentAnchor,
            expanded = expandedNow,
            isScreenOn = snapshot.isScreenOn,
            isLocked = snapshot.isDeviceLocked,
            isUnlockAnimating = snapshot.isUnlockAnimating,
            hasCharging = snapshot.hasCharging,
            transientSystem = snapshot.transientSystem,
            ongoingSystem = snapshot.ongoingSystem,
            notification = nextNotif,
            liveActivities = snapshot.liveActivities,
            media = snapshot.media,
            idleWidget = snapshot.idleWidget,
            swappedPrimaryId = swappedPrimarySlotIdState.value,
            settlingToVertical = snapshot.settlingToVertical,
            expandedPositionMode = snapshot.expandedPositionMode,
            expandedOffsetXDp = snapshot.expandedOffsetXDp,
            expandedOffsetYDp = snapshot.expandedOffsetYDp,
            previewExpandedOverride = snapshot.previewExpandedOverride,
            imagePreviewExpanded = snapshot.imagePreviewExpanded,
            replyActive = snapshot.inlineReplyActive,
        )
        val nowHorizontalInFollowMode = snapshot.isLandscape &&
            snapshot.config.landscapeBehavior == IslandConfig.LANDSCAPE_FOLLOW_CAMERA &&
            provisionalGeometry.isPresentingHorizontalCard
        val transitionedFromHorizontalToVertical = lastLandscapeHorizontalCard &&
            snapshot.isLandscape &&
            snapshot.config.landscapeBehavior == IslandConfig.LANDSCAPE_FOLLOW_CAMERA &&
            !provisionalGeometry.isPresentingHorizontalCard
        if (transitionedFromHorizontalToVertical) {
            isSettlingToVerticalState.value = true
            verticalSettleJob?.cancel()
            verticalSettleJob = serviceScope.launch {
                delay(VERTICAL_SETTLE_DURATION_MS)
                isSettlingToVerticalState.value = false
                verticalSettleJob = null
                syncOverlayFromCurrentState(forceLayoutUpdate = true)
            }
        } else if (!snapshot.isLandscape || nowHorizontalInFollowMode) {
            verticalSettleJob?.cancel()
            verticalSettleJob = null
            if (isSettlingToVerticalState.value) {
                isSettlingToVerticalState.value = false
            }
        }
        lastLandscapeHorizontalCard = nowHorizontalInFollowMode

        val geometry = resolveWindowGeometry(
            config = snapshot.config,
            anchor = currentAnchor,
            expanded = expandedNow,
            isScreenOn = snapshot.isScreenOn,
            isLocked = snapshot.isDeviceLocked,
            isUnlockAnimating = snapshot.isUnlockAnimating,
            hasCharging = snapshot.hasCharging,
            transientSystem = snapshot.transientSystem,
            ongoingSystem = snapshot.ongoingSystem,
            notification = nextNotif,
            liveActivities = snapshot.liveActivities,
            media = snapshot.media,
            idleWidget = snapshot.idleWidget,
            swappedPrimaryId = swappedPrimarySlotIdState.value,
            settlingToVertical = isSettlingToVerticalState.value,
            expandedPositionMode = snapshot.expandedPositionMode,
            expandedOffsetXDp = snapshot.expandedOffsetXDp,
            expandedOffsetYDp = snapshot.expandedOffsetYDp,
            previewExpandedOverride = snapshot.previewExpandedOverride,
            imagePreviewExpanded = snapshot.imagePreviewExpanded,
            replyActive = snapshot.inlineReplyActive,
        )
        val geometryChanged = windowGeometryState.value != geometry
        if (geometryChanged) {
            windowGeometryState.value = geometry
        }

        val shouldRender = computeShouldRender(
            isScreenOn = snapshot.isScreenOn,
            isDeviceLocked = snapshot.isDeviceLocked,
            isLandscape = snapshot.isLandscape,
            expanded = expandedNow,
            isUnlockAnimating = snapshot.isUnlockAnimating,
            hasCharging = snapshot.hasCharging,
            hasTransientSystem = snapshot.transientSystem != null,
            hasOngoingSystem = snapshot.ongoingSystem.isNotEmpty(),
            hasNotification = nextNotif != null,
            liveActivities = snapshot.liveActivities,
            hasMedia = hasMedia,
            hasIdleWidget = snapshot.idleWidget != null,
            hideWhenIdle = snapshot.config.hideWhenIdle,
            hideCompletelyOnLockScreen = snapshot.config.hideCompletelyOnLockScreen,
            landscapeBehavior = snapshot.config.landscapeBehavior,
        )

        val hasPrivateLive = if (landscapeAlertOnly) {
            activeCallList.isNotEmpty()
        } else {
            snapshot.liveActivities.any { it !is LiveActivityState.TimerActivity }
        }
        val hasPrivateSystem = !landscapeAlertOnly &&
            snapshot.ongoingSystem.any { it is SystemEventState.SystemBadgeEvent }

        val forcedPreview = IslandPreferences.getInstance(applicationContext).forcedPreviewState.value
        val isPreviewActive = forcedPreview != null && forcedPreview != IslandPreviewState.NONE

        if (shouldRender) {
            val wakingFromSleep = !isOverlayAwake || visualView?.visibility != View.VISIBLE
            sleepJob?.cancel()
            sleepJob = null
            val wakeFlags = computeVisualFlags(
                expanded = expandedNow,
                isScreenOn = snapshot.isScreenOn,
                isLocked = snapshot.isDeviceLocked,
                hideCompletelyOnLockScreen = snapshot.config.hideCompletelyOnLockScreen,
                hasNotification = nextNotif != null,
                hasPrivateLive = hasPrivateLive,
                hasPrivateSystem = hasPrivateSystem,
                inlineReplyActive = snapshot.inlineReplyActive,
                forcedPreviewActive = isPreviewActive,
                hasInteractiveTransient = snapshot.transientSystem != null,
            )
            // Resume LifecycleRegistry before making visualView visible so Compose collects fresh state first.
            if (!isOverlayAwake) {
                isOverlayAwake = true
                lifecycleOwner?.setSleeping(false)
            }

            val requiresSecure = (wakeFlags and WindowManager.LayoutParams.FLAG_SECURE) != 0
            val currentVisual = cachedVisualWindow
            val currentWinW = currentVisual?.width ?: 0
            val currentWinH = currentVisual?.height ?: 0
            val isShrinking = currentVisual != null &&
                (geometry.visualWidth < currentWinW || geometry.visualHeight < currentWinH)
            val isAnchorOrGravityChanged = currentVisual != null &&
                (currentVisual.gravity != geometry.gravity ||
                    (!isShrinking && (currentVisual.x != geometry.visualX || currentVisual.y != geometry.visualY)))

            if (wakingFromSleep || isAnchorOrGravityChanged) {
                collapseFallbackJob?.cancel()
                collapseFallbackJob = null
                isCollapsing = false
            } else if (!isShrinking && isCollapsing) {
                collapseFallbackJob?.cancel()
                collapseFallbackJob = null
                isCollapsing = false
            } else if (isShrinking) {
                val shouldArmTimer = !isCollapsing || geometryChanged
                isCollapsing = true
                if (shouldArmTimer) {
                    collapseFallbackJob?.cancel()
                    collapseFallbackJob = serviceScope.launch {
                        delay(COLLAPSE_FALLBACK_TIMEOUT_MS)
                        if (isCollapsing) {
                            handleCollapseAnimationSettled()
                        }
                    }
                }
            }

            val lockedGeometry = if (isCollapsing && currentVisual != null) {
                geometry.copy(
                    gravity = currentVisual.gravity,
                    visualX = currentVisual.x,
                    visualY = currentVisual.y,
                    visualWidth = currentVisual.width,
                    visualHeight = currentVisual.height,
                )
            } else {
                geometry
            }
            val effectiveVisualFlags = if (isCollapsing && !requiresSecure && isWindowSecureAppliedState.value) {
                wakeFlags or WindowManager.LayoutParams.FLAG_SECURE
            } else {
                wakeFlags
            }

            if (requiresSecure && !isWindowSecureAppliedState.value) {
                updateVisualLayoutIfChanged(
                    visibility = View.VISIBLE,
                    flags = effectiveVisualFlags,
                    geometry = lockedGeometry,
                    forceLayoutUpdate = true,
                )
                isWindowSecureAppliedState.value = true
            } else if (!requiresSecure && isWindowSecureAppliedState.value) {
                isWindowSecureAppliedState.value = false
                if (!isCollapsing) {
                    updateVisualLayoutIfChanged(
                        visibility = View.VISIBLE,
                        flags = effectiveVisualFlags,
                        geometry = lockedGeometry,
                        forceLayoutUpdate = true,
                    )
                } else if (currentVisual != null && effectiveVisualFlags != currentVisual.flags) {
                    updateVisualLayoutIfChanged(
                        visibility = View.VISIBLE,
                        flags = effectiveVisualFlags,
                        geometry = lockedGeometry,
                        forceLayoutUpdate = true,
                    )
                }
            } else if (isCollapsing) {
                if (currentVisual != null && (effectiveVisualFlags != currentVisual.flags || currentVisual.visibility != View.VISIBLE)) {
                    updateVisualLayoutIfChanged(
                        visibility = View.VISIBLE,
                        flags = effectiveVisualFlags,
                        geometry = lockedGeometry,
                        forceLayoutUpdate = true,
                    )
                }
            } else {
                updateVisualLayoutIfChanged(
                    visibility = View.VISIBLE,
                    flags = effectiveVisualFlags,
                    geometry = lockedGeometry,
                    forceLayoutUpdate = wakingFromSleep || forceLayoutUpdate || geometryChanged,
                )
            }

            updateTouchLayoutIfChanged(
                geometry = geometry,
                forceLayoutUpdate = wakingFromSleep || forceLayoutUpdate || geometryChanged,
            )
            if (wakingFromSleep || forceLayoutUpdate || geometryChanged) {
                visualView?.requestLayout()
                visualView?.invalidate()
            }
        } else if (!snapshot.isScreenOn ||
            (snapshot.isDeviceLocked && snapshot.config.hideCompletelyOnLockScreen) ||
            landscapeBlocked
        ) {
            sleepNow(forceLayoutUpdate = forceLayoutUpdate)
        } else {
            val currentVisual = cachedVisualWindow
            if (isOverlayAwake && currentVisual != null &&
                (geometry.visualWidth < currentVisual.width || geometry.visualHeight < currentVisual.height)
            ) {
                val shouldArmTimer = !isCollapsing || geometryChanged
                isCollapsing = true
                if (shouldArmTimer) {
                    collapseFallbackJob?.cancel()
                    collapseFallbackJob = serviceScope.launch {
                        delay(COLLAPSE_FALLBACK_TIMEOUT_MS)
                        if (isCollapsing) {
                            handleCollapseAnimationSettled()
                        }
                    }
                }
                val lockedGeometry = geometry.copy(
                    gravity = currentVisual.gravity,
                    visualX = currentVisual.x,
                    visualY = currentVisual.y,
                    visualWidth = currentVisual.width,
                    visualHeight = currentVisual.height,
                )
                val safeFlags = if (isWindowSecureAppliedState.value) {
                    VISUAL_COLLAPSED_FLAGS or WindowManager.LayoutParams.FLAG_SECURE
                } else {
                    VISUAL_COLLAPSED_FLAGS
                }
                if (safeFlags != currentVisual.flags) {
                    updateVisualLayoutIfChanged(
                        visibility = View.VISIBLE,
                        flags = safeFlags,
                        geometry = lockedGeometry,
                        forceLayoutUpdate = true,
                    )
                }
            }
            updateTouchLayoutIfChanged(
                geometry = geometry,
                forceLayoutUpdate = forceLayoutUpdate || geometryChanged,
            )
            if (isOverlayAwake && sleepJob?.isActive != true) {
                sleepJob = serviceScope.launch {
                    delay(HIDE_SLEEP_DELAY_MS)
                    sleepNow()
                }
            }
        }

        syncLockWidgetWindow(forceLayoutUpdate = forceLayoutUpdate)
    }

    private fun cancelPendingLockAttach() {
        firstLockAttachRunnable?.let { mainHandler.removeCallbacks(it) }
        firstLockAttachRunnable = null
        cancelPendingLockRetryOnly()
        awaitingScreenOnAttachDelay = false
    }

    private fun cancelPendingLockRetryOnly() {
        retryLockAttachRunnable?.let { mainHandler.removeCallbacks(it) }
        retryLockAttachRunnable = null
    }

    private fun isCredentialBouncerClass(cls: String): Boolean =
        cls.contains("Bouncer", ignoreCase = true) ||
            cls.contains("KeyguardPIN", ignoreCase = true) ||
            cls.contains("KeyguardPassword", ignoreCase = true) ||
            cls.contains("KeyguardPattern", ignoreCase = true) ||
            cls.contains("KeyguardSecurityContainer", ignoreCase = true) ||
            cls.contains("KeyguardSim", ignoreCase = true)

    private fun isNormalLockScreenClass(cls: String): Boolean =
        cls.contains("NotificationShadeWindowView", ignoreCase = true) ||
            cls.contains("StatusBarWindowView", ignoreCase = true) ||
            cls.contains("Keyguard", ignoreCase = true)

    private fun isIncomingCallOrExpandedBannerActive(): Boolean {
        if (expandedState.value) return true
        if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return true
        return liveActivityTracker?.activities?.value.orEmpty().any {
            it is LiveActivityState.CallActivity && it.isIncoming
        }
    }

    private fun scheduleScreenOnLockWidgetCheck() {
        cancelPendingLockAttach()
        awaitingScreenOnAttachDelay = true

        val retryRunnable = Runnable {
            retryLockAttachRunnable = null
            awaitingScreenOnAttachDelay = false
            if (lockWidgetView == null && canShowLockWidgetsNow()) {
                attachLockWidget()
            } else if (!canShowLockWidgetsNow()) {
                detachLockWidgetImmediately()
            }
        }
        val firstRunnable = Runnable {
            firstLockAttachRunnable = null
            awaitingScreenOnAttachDelay = false
            if (canShowLockWidgetsNow()) {
                attachOrUpdateLockWidget(forceLayoutUpdate = true)
                cancelPendingLockRetryOnly()
            } else if (powerManager?.isInteractive != true ||
                keyguardManager?.isKeyguardLocked != true
            ) {
                cancelPendingLockAttach()
                detachLockWidgetImmediately()
            }
        }
        firstLockAttachRunnable = firstRunnable
        retryLockAttachRunnable = retryRunnable
        mainHandler.postDelayed(firstRunnable, SCREEN_ON_LOCK_CHECK_DELAY_MS)
        mainHandler.postDelayed(retryRunnable, SCREEN_ON_LOCK_RETRY_DELAY_MS)
    }

    private fun canShowLockWidgetsNow(): Boolean {
        if (!WidgetPrefs.isLockWidgetsEnabled(this)) return false
        if (!WidgetPrefs.getInstance(applicationContext).lockConfig.value.hasAnyActiveSlot) return false
        if (powerManager?.isInteractive != true) return false
        if (keyguardManager?.isKeyguardLocked != true) return false
        if (isBouncerActive) return false
        if (isIncomingCallOrExpandedBannerActive()) return false
        return true
    }

    private fun syncLockWidgetWindow(forceLayoutUpdate: Boolean = false) {
        if (!canShowLockWidgetsNow()) {
            detachLockWidgetImmediately()
            return
        }
        if (awaitingScreenOnAttachDelay && lockWidgetView == null) {
            return
        }
        attachOrUpdateLockWidget(forceLayoutUpdate = forceLayoutUpdate)
    }

    private fun attachOrUpdateLockWidget(forceLayoutUpdate: Boolean = false) {
        if (!canShowLockWidgetsNow()) {
            detachLockWidgetImmediately()
            return
        }
        val view = lockWidgetView
        val params = lockWidgetParams
        if (view == null || params == null || !view.isAttachedToWindow) {
            attachLockWidget()
            return
        }

        val wm = windowManager ?: getSystemService(WindowManager::class.java) ?: return
        val lockConfig = WidgetPrefs.getInstance(applicationContext).lockConfig.value
        val targetFlags = if (lockConfig.interactivePhotoTap) {
            LOCK_WIDGET_TOUCHABLE_FLAGS
        } else {
            LOCK_WIDGET_PASSTHROUGH_FLAGS
        }
        val targetY = (resolveDisplayHeightPx(wm) * lockConfig.yOffsetPercent).roundToInt()
        cachedLockWindow = updateLockWindowIfChanged(
            wm = wm,
            view = view,
            params = params,
            cache = cachedLockWindow,
            visibility = View.VISIBLE,
            flags = targetFlags,
            y = targetY,
            forceLayoutUpdate = forceLayoutUpdate,
        )
        if (lockGuardJob?.isActive != true) {
            startLockGuardJob()
        }
    }

    private fun attachLockWidget() {
        if (!canShowLockWidgetsNow()) return
        if (lockWidgetView != null) {
            detachLockWidgetImmediately()
        }
        val wm = windowManager ?: getSystemService(WindowManager::class.java) ?: return
        val widgetPrefs = WidgetPrefs.getInstance(applicationContext)
        val lockConfig = widgetPrefs.lockConfig.value
        lockWidgetSnapshotState.value = readLockWidgetSnapshot(applicationContext)

        val owner = LockOverlayLifecycleOwner().apply { onAttach() }
        val initialFlags = if (lockConfig.interactivePhotoTap) {
            LOCK_WIDGET_TOUCHABLE_FLAGS
        } else {
            LOCK_WIDGET_PASSTHROUGH_FLAGS
        }
        val initialY = (resolveDisplayHeightPx(wm) * lockConfig.yOffsetPercent).roundToInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            initialFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = initialY
            windowAnimations = 0
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }

        val composeLockView = ComposeView(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            filterTouchesWhenObscured = true
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            visibility = View.VISIBLE
            setContent {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    val config by widgetPrefs.lockConfig.collectAsStateWithLifecycle()
                    val snapshot by lockWidgetSnapshotState.collectAsStateWithLifecycle()
                    LockScreenWidgetStrip(
                        config = config,
                        snapshot = snapshot,
                        onPhotoTap = {
                            if (config.interactivePhotoTap) {
                                widgetPrefs.cycleNextLockPhoto()
                            }
                        },
                    )
                }
            }
        }

        val added = runCatching {
            wm.addView(composeLockView, params)
        }.isSuccess
        if (!added) {
            runCatching { composeLockView.disposeComposition() }
            runCatching { owner.onDetach() }
            lockWidgetView = null
            lockWidgetOwner = null
            lockWidgetParams = null
            cachedLockWindow = null
            return
        }

        lockWidgetOwner = owner
        lockWidgetParams = params
        lockWidgetView = composeLockView
        cachedLockWindow = CachedWindowState(
            visibility = View.VISIBLE,
            flags = initialFlags,
            x = 0,
            y = initialY,
            width = WindowManager.LayoutParams.WRAP_CONTENT,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
        )
        startLockGuardJob()
    }

    private fun startLockGuardJob() {
        lockGuardJob?.cancel()
        lockGuardJob = serviceScope.launch {
            while (isActive && lockWidgetView != null) {
                if (keyguardManager?.isKeyguardLocked != true || powerManager?.isInteractive != true) {
                    isBouncerActive = false
                    detachLockWidgetImmediately()
                    break
                }
                delay(LOCK_GUARD_POLL_MS)
            }
        }
    }

    private fun updateLockWindowIfChanged(
        wm: WindowManager,
        view: ComposeView,
        params: WindowManager.LayoutParams,
        cache: CachedWindowState?,
        visibility: Int,
        flags: Int,
        y: Int,
        forceLayoutUpdate: Boolean,
    ): CachedWindowState {
        if (view.visibility != visibility) {
            view.visibility = visibility
        }
        val layoutChanged = forceLayoutUpdate ||
            cache == null ||
            cache.flags != flags ||
            cache.y != y
        var applied = !layoutChanged
        if (layoutChanged) {
            params.flags = flags
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.x = 0
            params.y = y
            if (view.isAttachedToWindow) {
                applied = runCatching { wm.updateViewLayout(view, params) }.isSuccess
            }
        }
        val next = cache ?: CachedWindowState(
            visibility = visibility,
            flags = flags,
            x = 0,
            y = y,
            width = WindowManager.LayoutParams.WRAP_CONTENT,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
        )
        next.visibility = visibility
        if (applied) {
            next.flags = flags
            next.y = y
        }
        return next
    }

    private fun detachLockWidgetImmediately() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { detachLockWidgetImmediately() }
            return
        }
        cancelPendingLockAttach()
        lockGuardJob?.cancel()
        lockGuardJob = null

        val wm = windowManager ?: getSystemService(WindowManager::class.java)
        val view = lockWidgetView
        val owner = lockWidgetOwner
        lockWidgetView = null
        lockWidgetOwner = null
        lockWidgetParams = null
        cachedLockWindow = null

        if (view != null) {
            runCatching { view.visibility = View.GONE }
            if (view.isAttachedToWindow) {
                val removedImmediate = runCatching { wm?.removeViewImmediate(view) }.isSuccess
                if (!removedImmediate) {
                    runCatching { wm?.removeView(view) }
                }
            }
            runCatching { view.disposeComposition() }
        }
        owner?.let { runCatching { it.onDetach() } }
    }

    private fun isSplitBubbleVisible(): Boolean {
        if (!isOverlayInteractive() || expandedState.value) return false
        val config = IslandPreferences.getInstance(applicationContext).config.value
        val currentAnchor = resolveIslandAnchor(config = config)
        isLandscapeState.value = currentAnchor.isLandscape
        if (anchorState.value != currentAnchor) {
            anchorState.value = currentAnchor
        }
        val locked = isDeviceLocked.value
        val landscapeBlocked = isLandscapeState.value &&
            config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE
        if (!config.enableSplitBubble || landscapeBlocked || chargingTracker?.chargingState?.value != null) {
            return false
        }
        if (!locked && isUnlockAnimatingState.value) return false
        val ongoingSystem = filterOngoingSystemForLock(
            systemEventTracker?.ongoingIndicators?.value.orEmpty(),
            locked,
        )
        val slots = resolveOrderedIslandSlots(
            notification = notificationTracker?.notificationState?.value,
            liveActivities = liveActivityTracker?.activities?.value.orEmpty(),
            ongoingSystemEvents = ongoingSystem,
            media = mediaTracker?.mediaState?.value,
            swappedPrimaryId = swappedPrimarySlotIdState.value,
        )
        val hasActiveCall = slots.firstOrNull() is IslandSlot.Call
        if (!hasActiveCall && filterTransientSystemForLock(systemEventTracker?.transientEvent?.value, locked) != null) {
            return false
        }
        return slots.size >= 2
    }

    private fun isTapOnSplitBubble(localX: Float, localY: Float): Boolean {
        val view = touchView ?: return false
        if (windowGeometryState.value.isVerticalSidePill) {
            val heightPx = view.height
            if (heightPx <= 0) return false
            val bubbleHitHeightPx = dpToPx(SPLIT_BUBBLE_SIZE_DP + SPLIT_BUBBLE_GAP_DP / 2)
            return localY >= (heightPx - bubbleHitHeightPx)
        }
        val widthPx = view.width
        if (widthPx <= 0) return false
        val bubbleHitWidthPx = dpToPx(SPLIT_BUBBLE_SIZE_DP + SPLIT_BUBBLE_GAP_DP / 2)
        return localX >= (widthPx - bubbleHitWidthPx)
    }

    private fun swapPrimaryAndSecondary() {
        if (!isOverlayInteractive()) return
        val locked = isDeviceLocked.value
        val allowLockDisplay = !locked ||
            !IslandPreferences.getInstance(applicationContext).config.value.hideCompletelyOnLockScreen
        val notif = if (allowLockDisplay) notificationTracker?.notificationState?.value else null
        val live = if (allowLockDisplay) liveActivityTracker?.activities?.value.orEmpty() else emptyList()
        val ongoingSystem = if (allowLockDisplay) {
            filterOngoingSystemForLock(systemEventTracker?.ongoingIndicators?.value.orEmpty(), locked)
        } else {
            emptyList()
        }
        val media = if (allowLockDisplay) mediaTracker?.mediaState?.value else null
        val base = resolveOrderedIslandSlots(
            notification = notif,
            liveActivities = live,
            ongoingSystemEvents = ongoingSystem,
            media = media,
            swappedPrimaryId = null,
        )
        if (base.size < 2) return
        val currentOrdered = resolveOrderedIslandSlots(
            notification = notif,
            liveActivities = live,
            ongoingSystemEvents = ongoingSystem,
            media = media,
            swappedPrimaryId = swappedPrimarySlotIdState.value,
        )
        val secondary = currentOrdered.getOrNull(1) ?: return
        peekJob?.cancel()
        peekJob = null
        userInteractedWithNotification = true
        slideDirectionState.value = 1
        swappedPrimarySlotIdState.value = if (secondary.slotId == base[0].slotId) null else secondary.slotId
        when (secondary) {
            is IslandSlot.Notification -> activeTabState.value = IslandTab.NOTIFICATION
            is IslandSlot.Media -> activeTabState.value = IslandTab.MUSIC
            else -> Unit
        }
    }

    private fun performLightHaptic() {
        val target = if (expandedState.value) visualView else touchView
        (target ?: visualView ?: touchView)?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun dismissActiveNotificationWithHaptic() {
        if (isSensitiveLaunchBlocked()) return
        if (notificationTracker?.notificationState?.value == null) return
        performLightHaptic()
        setExpanded(false, syncNow = false)
        notificationTracker?.dismiss()
    }

    private fun scheduleNotificationPeek() {
        peekJob?.cancel()
        peekJob = serviceScope.launch {
            delay(PEEK_FOCUS_MS)
            if (!expandedState.value &&
                !userInteractedWithNotification &&
                mediaTracker?.mediaState?.value != null
            ) {
                val invert = IslandPreferences.getInstance(applicationContext).config.value.invertSwipe
                slideDirectionState.value = if (invert) 1 else -1
                activeTabState.value = IslandTab.MUSIC
                if (isLandscapeState.value) {
                    swappedPrimarySlotIdState.value = "MEDIA"
                }
            }
        }
    }

    private fun handleHorizontalSwipe(dx: Float) {
        if (!isOverlayInteractive()) return
        val config = IslandPreferences.getInstance(applicationContext).config.value
        if (isLandscapeState.value && config.landscapeBehavior == IslandConfig.LANDSCAPE_HIDE) return
        val invert = config.invertSwipe
        val locked = isDeviceLocked.value
        val allowLockDisplay = !locked || !config.hideCompletelyOnLockScreen
        val media = if (allowLockDisplay) mediaTracker?.mediaState?.value else null
        val activeNotif = if (allowLockDisplay) notificationTracker?.notificationState?.value else null
        val activeLive = if (allowLockDisplay) liveActivityTracker?.activities?.value.orEmpty() else emptyList()
        val activeOngoing = if (allowLockDisplay) {
            filterOngoingSystemForLock(systemEventTracker?.ongoingIndicators?.value.orEmpty(), locked)
        } else {
            emptyList()
        }
        val ordered = resolveOrderedIslandSlots(
            notification = activeNotif,
            liveActivities = activeLive,
            ongoingSystemEvents = activeOngoing,
            media = media,
            swappedPrimaryId = swappedPrimarySlotIdState.value,
            landscapeAlertOnly = false,
        )
        val primary = ordered.firstOrNull()

        if (media != null && activeNotif != null && activeLive.isEmpty() && activeOngoing.isEmpty()) {
            val target = resolveSwipeTarget(dx = dx, invertSwipe = invert)
            if (activeTabState.value != target) {
                switchTab(target = target, slideDir = if (dx > 0f) 1 else -1)
                performLightHaptic()
            } else if (!locked && target == IslandTab.NOTIFICATION && activeNotif.groupCount > 1) {
                val forward = if (invert) dx > 0f else dx < 0f
                notificationTracker?.cycleGroupedNotification(if (forward) 1 else -1)
                performLightHaptic()
            }
            return
        }

        if (!locked && primary is IslandSlot.Notification && primary.state.groupCount > 1 && ordered.size == 1) {
            val forward = if (invert) dx > 0f else dx < 0f
            notificationTracker?.cycleGroupedNotification(if (forward) 1 else -1)
            performLightHaptic()
            return
        }

        if (ordered.size >= 2) {
            swapPrimaryAndSecondary()
            performLightHaptic()
            return
        }

        if (media != null && !expandedState.value) {
            val nextTrack = if (invert) dx > 0f else dx < 0f
            if (nextTrack) {
                mediaTracker?.skipNext()
            } else {
                mediaTracker?.skipPrevious()
            }
            performLightHaptic()
            return
        }

        if (ordered.isEmpty() && !locked && config.enableIdleWidgets && idleWidgetTracker?.snapshot?.value != null) {
            val step = if ((if (invert) -dx else dx) > 0f) 1 else -1
            idleWidgetTracker?.cycleMode(step)
            performLightHaptic()
        }
    }

    private fun selectTabDirect(target: IslandTab) {
        if (!isOverlayInteractive()) return
        val invert = IslandPreferences.getInstance(applicationContext).config.value.invertSwipe
        val naturalDir = if (target == IslandTab.NOTIFICATION) -1 else 1
        val slideDir = if (invert) -naturalDir else naturalDir
        switchTab(target = target, slideDir = slideDir)
    }

    private fun switchTab(target: IslandTab, slideDir: Int) {
        if (!isOverlayInteractive()) return
        val allowLockDisplay = !isDeviceLocked.value ||
            !IslandPreferences.getInstance(applicationContext).config.value.hideCompletelyOnLockScreen
        val hasMusic = allowLockDisplay && mediaTracker?.mediaState?.value != null
        val hasNotification = allowLockDisplay && notificationTracker?.notificationState?.value != null
        when (target) {
            IslandTab.NOTIFICATION -> if (hasNotification) {
                peekJob?.cancel()
                peekJob = null
                userInteractedWithNotification = true
                slideDirectionState.value = slideDir
                activeTabState.value = IslandTab.NOTIFICATION
                swappedPrimarySlotIdState.value = "NOTIF"
            }

            IslandTab.MUSIC -> if (hasMusic) {
                peekJob?.cancel()
                peekJob = null
                slideDirectionState.value = slideDir
                activeTabState.value = IslandTab.MUSIC
                swappedPrimarySlotIdState.value = "MEDIA"
            }
        }
    }

    private fun setExpanded(expanded: Boolean, syncNow: Boolean = true) {
        if (expanded && !isOverlayInteractive()) return
        if (expandedState.value == expanded) return
        if (expanded) {
            peekJob?.cancel()
            peekJob = null
            if (activeTabState.value == IslandTab.NOTIFICATION) {
                userInteractedWithNotification = true
            }
        }
        expandedState.value = expanded
        if (expanded) {
            touchPhysics.value = IslandTouchPhysics()
        } else {
            imagePreviewExpandedState.value = false
        }
        mediaTracker?.setExpanded(expanded)
        val locked = isDeviceLocked.value
        val visibleNotif = if (locked) {
            null
        } else {
            notificationTracker?.notificationState?.value
        }
        val hasNotif = visibleNotif != null
        notificationTracker?.setExpanded(expanded && hasNotif)

        if (!expanded &&
            !locked &&
            activeTabState.value == IslandTab.NOTIFICATION &&
            hasNotif &&
            mediaTracker?.mediaState?.value != null
        ) {
            userInteractedWithNotification = false
            scheduleNotificationPeek()
        }

        if (syncNow) {
            syncOverlayFromCurrentState()
        }
    }

    private fun computeShouldRender(
        isScreenOn: Boolean,
        isDeviceLocked: Boolean,
        isLandscape: Boolean,
        expanded: Boolean,
        isUnlockAnimating: Boolean,
        hasCharging: Boolean,
        hasTransientSystem: Boolean,
        hasOngoingSystem: Boolean,
        hasNotification: Boolean,
        liveActivities: List<LiveActivityState>,
        hasMedia: Boolean,
        hasIdleWidget: Boolean,
        hideWhenIdle: Boolean,
        hideCompletelyOnLockScreen: Boolean,
        landscapeBehavior: String,
    ): Boolean {
        val allowLockDisplay = !isDeviceLocked || !hideCompletelyOnLockScreen
        if (!isScreenOn || !allowLockDisplay) return false
        if (isLandscape && landscapeBehavior == IslandConfig.LANDSCAPE_HIDE) return false
        val hasActiveCall = liveActivities.any { it is LiveActivityState.CallActivity }
        val hasOtherLive = liveActivities.any { it !is LiveActivityState.CallActivity }
        val hasPriorityAlert = expanded ||
            hasCharging ||
            hasNotification ||
            hasActiveCall ||
            hasTransientSystem
        val hasAmbientContent = (!isDeviceLocked && isUnlockAnimating) ||
            hasMedia ||
            hasOtherLive ||
            hasOngoingSystem ||
            (!isDeviceLocked && hasIdleWidget) ||
            !hideWhenIdle
        return hasPriorityAlert || hasAmbientContent
    }

    private fun computeVisualFlags(
        expanded: Boolean,
        isScreenOn: Boolean,
        isLocked: Boolean,
        hideCompletelyOnLockScreen: Boolean,
        hasNotification: Boolean,
        hasPrivateLive: Boolean,
        hasPrivateSystem: Boolean,
        inlineReplyActive: Boolean,
        forcedPreviewActive: Boolean = false,
        hasInteractiveTransient: Boolean = false,
    ): Int {
        val canShow = isScreenOn && (!isLocked || !hideCompletelyOnLockScreen)
        val baseFlags = when {
            expanded && canShow && !isLocked && inlineReplyActive -> VISUAL_REPLY_FLAGS
            expanded && canShow -> VISUAL_EXPANDED_FLAGS
            canShow && (hasInteractiveTransient || forcedPreviewActive) -> VISUAL_INTERACTIVE_COLLAPSED_FLAGS
            else -> VISUAL_COLLAPSED_FLAGS
        }
        val requiresSecure = canShow && (
            hasNotification ||
            hasPrivateLive ||
            hasPrivateSystem ||
            (!isLocked && inlineReplyActive) ||
            forcedPreviewActive
        )
        return if (requiresSecure) {
            baseFlags or WindowManager.LayoutParams.FLAG_SECURE
        } else {
            baseFlags and WindowManager.LayoutParams.FLAG_SECURE.inv()
        }
    }

    private fun handleCollapseAnimationSettled() {
        if (!isCollapsing) return
        collapseFallbackJob?.cancel()
        collapseFallbackJob = null
        isCollapsing = false
        val targetGeom = windowGeometryState.value
        val vView = visualView ?: return
        val vParams = visualParams ?: return
        if (cachedVisualWindow == null) return

        val newWidth = targetGeom.visualWidth
        val newHeight = targetGeom.visualHeight
        val newX = computeCenteredWindowX(
            windowWidthPx = newWidth,
            screenWidthPx = targetGeom.screenWidthPx,
            cutoutCenterX = targetGeom.cutoutCenterX,
            activeOffsetXPx = targetGeom.activeOffsetXPx,
            anchorEdge = targetGeom.anchorEdge,
            anchorXPx = targetGeom.anchorXPx,
        )
        val newY = targetGeom.visualY

        val prefs = IslandPreferences.getInstance(applicationContext)
        val forcedPreview = prefs.forcedPreviewState.value
        val isPreviewActive = forcedPreview != null && forcedPreview != IslandPreviewState.NONE
        val locked = isDeviceLocked.value
        val allowLockDisplay = !locked || !prefs.config.value.hideCompletelyOnLockScreen
        val notif = if (allowLockDisplay) notificationTracker?.notificationState?.value else null
        val liveList = if (allowLockDisplay) liveActivityTracker?.activities?.value.orEmpty() else emptyList()
        val sysOngoing = if (allowLockDisplay) {
            filterOngoingSystemForLock(systemEventTracker?.ongoingIndicators?.value.orEmpty(), locked)
        } else {
            emptyList()
        }
        val sysTransient = if (allowLockDisplay) {
            filterTransientSystemForLock(systemEventTracker?.transientEvent?.value, locked)
        } else {
            null
        }
        val activeCallList = liveList.filterIsInstance<LiveActivityState.CallActivity>()
        val landscapeAlertOnly = false
        val hasPrivateLive = if (landscapeAlertOnly) {
            activeCallList.isNotEmpty()
        } else {
            liveList.any { it !is LiveActivityState.TimerActivity }
        }
        val hasPrivateSystem = !landscapeAlertOnly &&
            sysOngoing.any { it is SystemEventState.SystemBadgeEvent }
        val replyActive = !locked && notificationTracker?.activeReplyTarget?.value != null

        val targetFlags = computeVisualFlags(
            expanded = expandedState.value || prefs.previewExpandedOverride.value,
            isScreenOn = isScreenOnState.value,
            isLocked = locked,
            hideCompletelyOnLockScreen = prefs.config.value.hideCompletelyOnLockScreen,
            hasNotification = notif != null,
            hasPrivateLive = hasPrivateLive,
            hasPrivateSystem = hasPrivateSystem,
            inlineReplyActive = replyActive,
            forcedPreviewActive = isPreviewActive,
            hasInteractiveTransient = sysTransient != null,
        )
        isWindowSecureAppliedState.value = (targetFlags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        val targetVisibility = if (isOverlayAwake) View.VISIBLE else View.GONE
        val settledGeom = targetGeom.copy(
            gravity = Gravity.TOP or Gravity.START,
            visualX = newX,
            visualY = newY,
            visualWidth = newWidth,
            visualHeight = newHeight,
        )
        if (vView.visibility != targetVisibility) {
            vView.visibility = targetVisibility
        }
        val enforcedFlags = targetFlags or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        vParams.flags = enforcedFlags
        vParams.gravity = settledGeom.gravity
        vParams.x = newX
        vParams.y = newY
        vParams.width = newWidth
        vParams.height = newHeight
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            vParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            vParams.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (vView.isAttachedToWindow) {
            runCatching { windowManager?.updateViewLayout(vView, vParams) }
        }
        visualWindowWidthPx = newWidth
        visualWindowHeightPx = newHeight
        cachedVisualWindow = CachedWindowState(
            visibility = targetVisibility,
            flags = enforcedFlags,
            gravity = settledGeom.gravity,
            x = newX,
            y = newY,
            width = newWidth,
            height = newHeight,
        )
    }

    private fun updateVisualLayoutIfChanged(
        visibility: Int,
        flags: Int,
        geometry: WindowGeometrySpec = windowGeometryState.value,
        forceLayoutUpdate: Boolean = false,
    ) {
        visualWindowWidthPx = geometry.visualWidth
        visualWindowHeightPx = geometry.visualHeight
        cachedVisualWindow = updateWindowIfChanged(
            view = visualView,
            params = visualParams,
            cache = cachedVisualWindow,
            visibility = visibility,
            flags = flags,
            gravity = geometry.gravity,
            x = geometry.visualX,
            y = geometry.visualY,
            width = geometry.visualWidth,
            height = geometry.visualHeight,
            forceLayoutUpdate = forceLayoutUpdate,
        )
    }

    private fun updateTouchLayoutIfChanged(
        geometry: WindowGeometrySpec = windowGeometryState.value,
        forceLayoutUpdate: Boolean = false,
    ) {
        cachedTouchWindow = updateWindowIfChanged(
            view = touchView,
            params = touchParams,
            cache = cachedTouchWindow,
            visibility = geometry.touchVisibility,
            flags = geometry.touchFlags,
            gravity = geometry.gravity,
            x = geometry.touchX,
            y = geometry.touchY,
            width = geometry.touchWidth,
            height = geometry.touchHeight,
            forceLayoutUpdate = forceLayoutUpdate,
        )
    }

    private fun updateWindowIfChanged(
        view: View?,
        params: WindowManager.LayoutParams?,
        cache: CachedWindowState?,
        visibility: Int,
        flags: Int,
        gravity: Int,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        forceLayoutUpdate: Boolean = false,
    ): CachedWindowState? {
        if (view == null || params == null) return null
        if (view.visibility != visibility) {
            view.visibility = visibility
        }
        val enforcedFlags = flags or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val layoutChanged = forceLayoutUpdate ||
            cache == null ||
            cache.flags != enforcedFlags ||
            cache.gravity != gravity ||
            cache.x != x ||
            cache.y != y ||
            cache.width != width ||
            cache.height != height
        var layoutApplied = !layoutChanged
        if (layoutChanged) {
            params.flags = enforcedFlags
            params.gravity = gravity
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            val maxFps = runCatching {
                @Suppress("DEPRECATION")
                val activeDisp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else windowManager?.defaultDisplay
                activeDisp?.supportedModes?.maxByOrNull { it.refreshRate }?.refreshRate ?: 120f
            }.getOrDefault(120f)
            params.preferredRefreshRate = maxFps
            params.x = x
            params.y = y
            params.width = width
            params.height = height
            if (view.isAttachedToWindow) {
                layoutApplied = runCatching { windowManager?.updateViewLayout(view, params) }.isSuccess
            }
        }
        if (cache == null) {
            return CachedWindowState(visibility, enforcedFlags, gravity, x, y, width, height)
        }
        cache.visibility = visibility
        if (layoutApplied) {
            cache.flags = enforcedFlags
            cache.gravity = gravity
            cache.x = x
            cache.y = y
            cache.width = width
            cache.height = height
        }
        return cache
    }

    private fun detachOverlay() {
        verticalSettleJob?.cancel()
        verticalSettleJob = null
        isSettlingToVerticalState.value = false
        lastLandscapeHorizontalCard = false
        lockWidgetObserverJob?.cancel()
        lockWidgetObserverJob = null
        awaitingScreenOnAttachDelay = false
        detachLockWidgetImmediately()
        overlayObserverJob?.cancel()
        overlayObserverJob = null
        sleepJob?.cancel()
        sleepJob = null
        collapseFallbackJob?.cancel()
        collapseFallbackJob = null
        isCollapsing = false
        isOverlayAwake = false
        peekJob?.cancel()
        peekJob = null
        expandedState.value = false
        imagePreviewExpandedState.value = false
        touchPhysics.value = IslandTouchPhysics()
        mediaTracker?.setExpanded(false)
        notificationTracker?.setExpanded(false)

        val wm = windowManager
        val vView = visualView
        val tView = touchView
        val owner = lifecycleOwner

        visualView = null
        visualParams = null
        cachedVisualWindow = null
        visualWindowWidthPx = WindowManager.LayoutParams.MATCH_PARENT
        visualWindowHeightPx = 0
        touchView = null
        touchParams = null
        cachedTouchWindow = null
        lifecycleOwner = null
        windowManager = null

        if (tView != null) {
            tView.setOnTouchListener(null)
            if (tView.isAttachedToWindow) {
                runCatching { wm?.removeViewImmediate(tView) }
            }
        }
        if (vView != null) {
            vView.setOnTouchListener(null)
            if (vView.isAttachedToWindow) {
                runCatching { wm?.removeViewImmediate(vView) }
            }
            vView.disposeComposition()
        }
        owner?.onDetach()
    }

    private fun appleRubberBand(raw: Float, maxPullPx: Float): Float {
        if (maxPullPx <= 0f) return 0f
        return (raw / (1f + abs(raw) / maxPullPx)).coerceIn(-maxPullPx, maxPullPx)
    }

    private fun dpToPx(dp: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp.toFloat(),
        resources.displayMetrics,
    ).roundToInt()

    private data class ExpandedPosState(
        val mode: String,
        val x: Float,
        val y: Float,
        val previewExpandedOverride: Boolean,
        val imagePreviewExpanded: Boolean = false,
    )

    private data class WindowUiState(
        val config: IslandConfig,
        val expanded: Boolean,
        val swappedPrimarySlotId: String?,
        val anchor: IslandAnchorState,
        val settlingToVertical: Boolean,
        val expandedPositionMode: String = IslandPreferences.DEFAULT_EXPANDED_POSITION_MODE,
        val expandedOffsetXDp: Float = IslandPreferences.DEFAULT_EXPANDED_OFFSET_X_DP,
        val expandedOffsetYDp: Float = IslandPreferences.DEFAULT_EXPANDED_OFFSET_Y_DP,
        val previewExpandedOverride: Boolean = false,
        val imagePreviewExpanded: Boolean = false,
    )

    private data class WindowGeometrySpec(
        val gravity: Int = Gravity.TOP or Gravity.START,
        val visualX: Int = 0,
        val visualY: Int = 0,
        val visualWidth: Int = WindowManager.LayoutParams.MATCH_PARENT,
        val visualHeight: Int = 0,
        val visualCornerOffsetYDp: Int = 0,
        val touchX: Int = 0,
        val touchY: Int = 0,
        val touchWidth: Int = 1,
        val touchHeight: Int = 1,
        val touchFlags: Int = TOUCH_HIDDEN_FLAGS,
        val touchVisibility: Int = View.GONE,
        val anchorEdge: IslandAnchorEdge = IslandAnchorEdge.TOP_CENTER,
        val isLandscape: Boolean = false,
        val isVerticalSidePill: Boolean = false,
        val isPresentingHorizontalCard: Boolean = false,
        val landscapeScreenWidthDp: Int = 0,
        val portraitScreenWidthDp: Int = 0,
        val screenWidthPx: Int = 0,
        val cutoutCenterX: Int = 0,
        val activeOffsetXPx: Int = 0,
        val anchorXPx: Int = 0,
        val expandedPositionMode: String = IslandPreferences.DEFAULT_EXPANDED_POSITION_MODE,
        val collapsedShiftXDp: Float = 0f,
        val collapsedShiftYDp: Float = 0f,
        val expandedShiftXDp: Float = 0f,
        val expandedShiftYDp: Float = 0f,
    )

    private fun toEvenPx(px: Int): Int = px + (px and 1)

    private data class NotifLiveState(
        val notification: IslandNotificationState?,
        val inlineReplyActive: Boolean,
        val liveActivities: List<LiveActivityState>,
        val isDeviceLocked: Boolean,
    )

    private data class DeviceMediaState(
        val media: IslandMediaState?,
        val hasCharging: Boolean,
        val isScreenOn: Boolean,
        val isUnlockAnimating: Boolean,
    )

    private data class OverlaySnapshot(
        val config: IslandConfig,
        val notification: IslandNotificationState?,
        val liveActivities: List<LiveActivityState>,
        val transientSystem: SystemEventState?,
        val ongoingSystem: List<SystemEventState>,
        val inlineReplyActive: Boolean,
        val media: IslandMediaState?,
        val hasCharging: Boolean,
        val isUnlockAnimating: Boolean,
        val idleWidget: IdleWidgetSnapshot?,
        val isScreenOn: Boolean,
        val isDeviceLocked: Boolean,
        val isLandscape: Boolean,
        val anchor: IslandAnchorState,
        val settlingToVertical: Boolean = false,
        val expanded: Boolean,
        val swappedPrimarySlotId: String?,
        val expandedPositionMode: String = IslandPreferences.DEFAULT_EXPANDED_POSITION_MODE,
        val expandedOffsetXDp: Float = IslandPreferences.DEFAULT_EXPANDED_OFFSET_X_DP,
        val expandedOffsetYDp: Float = IslandPreferences.DEFAULT_EXPANDED_OFFSET_Y_DP,
        val previewExpandedOverride: Boolean = false,
        val imagePreviewExpanded: Boolean = false,
    )

    private data class CachedWindowState(
        var visibility: Int,
        var flags: Int,
        var gravity: Int = Gravity.TOP or Gravity.START,
        var x: Int,
        var y: Int,
        var width: Int,
        var height: Int,
    )

    private class LockOverlayLifecycleOwner :
        LifecycleOwner,
        SavedStateRegistryOwner,
        ViewModelStoreOwner {

        private val registry = LifecycleRegistry(this)
        private val store = ViewModelStore()
        private val savedStateController = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = store

        fun onAttach() {
            savedStateController.performAttach()
            savedStateController.performRestore(null)
            registry.currentState = Lifecycle.State.CREATED
            registry.currentState = Lifecycle.State.STARTED
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun onDetach() {
            if (registry.currentState != Lifecycle.State.DESTROYED) {
                registry.currentState = Lifecycle.State.DESTROYED
            }
            store.clear()
        }
    }

    private class OverlayLifecycleOwner :
        LifecycleOwner,
        ViewModelStoreOwner,
        SavedStateRegistryOwner {

        private val registry = LifecycleRegistry(this)
        private val store = ViewModelStore()
        private val savedStateController = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry

        fun onAttach() {
            savedStateController.performAttach()
            savedStateController.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun setSleeping(sleeping: Boolean) {
            if (registry.currentState == Lifecycle.State.DESTROYED) return
            val target = if (sleeping) Lifecycle.State.CREATED else Lifecycle.State.RESUMED
            if (registry.currentState != target) {
                registry.currentState = target
            }
        }

        fun onDetach() {
            if (registry.currentState != Lifecycle.State.DESTROYED) {
                registry.currentState = Lifecycle.State.DESTROYED
            }
            store.clear()
        }
    }

    companion object {
        internal fun isIslandAccessibilityEnabled(
            context: Context,
            manager: AccessibilityManager? = context.getSystemService(AccessibilityManager::class.java),
        ): Boolean {
            val expected = ComponentName(context, IslandOverlayService::class.java)
            return manager
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { info ->
                    val si = info.resolveInfo?.serviceInfo
                    (si != null && si.packageName == expected.packageName && si.name == expected.className) ||
                        ComponentName.unflattenFromString(info.id) == expected
                } == true
        }

        private const val VISUAL_WINDOW_HEIGHT_DP = 420
        private const val LANDSCAPE_VISUAL_WINDOW_HEIGHT_DP = 340
        private const val VERTICAL_SETTLE_DURATION_MS = 420L
        private const val COLLAPSE_FALLBACK_TIMEOUT_MS = 900L
        private const val PEEK_FOCUS_MS = 10_000L
        private const val UNLOCK_ANIMATION_DURATION_MS = 750L
        private const val HIDE_SLEEP_DELAY_MS = 800L
        private const val UNLOCK_RECHECK_FIRST_MS = 350L
        private const val UNLOCK_RECHECK_SECOND_MS = 1000L
        private const val SWIPE_THRESHOLD_DP = 40
        private const val MAX_JELLY_PULL_X_DP = 14
        private const val MAX_JELLY_PULL_Y_DP = 10
        private const val MIN_FLING_PX_S = 400f

        private const val VISUAL_COLLAPSED_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        private const val VISUAL_INTERACTIVE_COLLAPSED_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        private const val VISUAL_EXPANDED_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        private const val VISUAL_REPLY_FLAGS =
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        private const val TOUCH_ACTIVE_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

        private const val TOUCH_HIDDEN_FLAGS =
            TOUCH_ACTIVE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        private const val LOCK_WIDGET_TOUCHABLE_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        private const val LOCK_WIDGET_PASSTHROUGH_FLAGS =
            LOCK_WIDGET_TOUCHABLE_FLAGS or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        private const val LOCK_GUARD_POLL_MS = 80L
        private const val SCREEN_ON_LOCK_CHECK_DELAY_MS = 80L
        private const val SCREEN_ON_LOCK_RETRY_DELAY_MS = 280L
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}

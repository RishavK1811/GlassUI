package com.rishav.glassui.feature.island

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SystemEventTracker(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = IslandPreferences.getInstance(appContext)
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val cameraManager = appContext.getSystemService(CameraManager::class.java)
    private val powerManager = appContext.getSystemService(PowerManager::class.java)
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)
    private val batteryManager = appContext.getSystemService(BatteryManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _transientEvent = MutableStateFlow<SystemEventState?>(null)
    val transientEvent: StateFlow<SystemEventState?> = _transientEvent.asStateFlow()

    private val _ongoingIndicators = MutableStateFlow<List<SystemEventState>>(emptyList())
    val ongoingIndicators: StateFlow<List<SystemEventState>> = _ongoingIndicators.asStateFlow()

    private var started = false
    private var transientDismissJob: Job? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var torchCallback: CameraManager.TorchCallback? = null
    private var systemReceiver: BroadcastReceiver? = null
    private var volumeObserver: ContentObserver? = null

    private val knownAudioDeviceIds = HashSet<Int>()
    private var audioBaselineInitialized = false
    private var lastAudioDedupeKey: String? = null
    private var lastAudioEmitElapsedMs = 0L

    private var volumeBaselineInitialized = false
    private val lastVolumeByStream = HashMap<Int, Int>(4)
    private val lastNonZeroVolumeByStream = HashMap<Int, Int>(4)
    private var volumeEdgeBounceSignal = 0
    private var volumeSequenceId = 0L
    private var isUserInteractingWithVolume = false
    private var lastVolumeTransitionSignature: String? = null
    private var lastVolumeTransitionElapsedMs = 0L

    private var lastPowerSaveEnabled = false
    private var lastDndEnabled = false

    private val torchActiveCameraIds = LinkedHashSet<String>()
    private val activeBadgesByKey = LinkedHashMap<String, BadgeEntry>()

    private data class BadgeEntry(
        val packageName: String,
        val badge: SystemEventState.SystemBadgeEvent,
        val updatedAtMs: Long,
    )

    init {
        scope.launch {
            preferences.blockedPackages.collect { blocked ->
                val removed = activeBadgesByKey.entries.removeAll { it.value.packageName in blocked }
                if (removed) publishOngoingIndicators()
            }
        }
        scope.launch {
            preferences.config.collect { config ->
                val transient = _transientEvent.value
                val clearTransient = when (transient) {
                    is SystemEventState.AudioDeviceEvent -> !config.enableAudioEvents
                    is SystemEventState.LowBatteryEvent,
                    is SystemEventState.BatterySaverEvent,
                    -> !config.enableBatteryEvents
                    else -> false
                }
                if (clearTransient) {
                    clearTransientEvent()
                }
                publishOngoingIndicators()
            }
        }
    }

    fun start() {
        if (started) return
        started = true

        lastPowerSaveEnabled = powerManager?.isPowerSaveMode == true
        lastDndEnabled = isDndCurrentlyActive()
        initializeVolumeBaseline()

        registerAudioCallback()
        registerTorchCallback()
        registerSystemReceiver()
        registerVolumeObserver()
    }

    fun clearTransientEvent() {
        transientDismissJob?.cancel()
        transientDismissJob = null
        isUserInteractingWithVolume = false
        _transientEvent.value = null
    }

    fun setVolumeInteractionActive(active: Boolean) {
        if (isUserInteractingWithVolume == active) return
        isUserInteractingWithVolume = active
        if (active) {
            transientDismissJob?.cancel()
            transientDismissJob = null
        } else if (_transientEvent.value is SystemEventState.VolumeEvent) {
            scheduleTransientDismiss(VOLUME_TRANSIENT_DURATION_MS)
        }
    }

    fun setStreamVolumeFromUi(
        streamType: Int,
        targetStep: Int,
        fromTouchInteraction: Boolean = true,
    ): Boolean {
        val am = audioManager ?: return false
        val safeStream = if (streamType in SUPPORTED_VOLUME_STREAMS) streamType else AudioManager.STREAM_MUSIC
        val maxVol = runCatching { am.getStreamMaxVolume(safeStream) }.getOrDefault(15).coerceAtLeast(1)
        val clampedTarget = targetStep.coerceIn(0, maxVol)
        val prevVol = runCatching { am.getStreamVolume(safeStream) }
            .getOrDefault(lastVolumeByStream[safeStream] ?: 0)
            .coerceIn(0, maxVol)

        lastVolumeByStream[safeStream] = clampedTarget
        if (clampedTarget > 0) {
            lastNonZeroVolumeByStream[safeStream] = clampedTarget
        }
        val stepChanged = clampedTarget != prevVol
        if (stepChanged) {
            lastVolumeTransitionSignature = "$safeStream:$prevVol->$clampedTarget"
            lastVolumeTransitionElapsedMs = SystemClock.elapsedRealtime()
            runCatching { am.setStreamVolume(safeStream, clampedTarget, 0) }
        }

        val currentEvent = _transientEvent.value as? SystemEventState.VolumeEvent
        if (stepChanged || currentEvent == null || currentEvent.streamType != safeStream) {
            emitVolumeEvent(
                streamType = safeStream,
                currentVolume = clampedTarget,
                maxVolume = maxVol,
                previousVolume = prevVol,
                edgeBounce = false,
                scheduleDismiss = !fromTouchInteraction || !isUserInteractingWithVolume,
            )
        }
        return stepChanged
    }

    fun toggleMuteStreamFromUi(streamType: Int): Boolean {
        val am = audioManager ?: return false
        val safeStream = if (streamType in SUPPORTED_VOLUME_STREAMS) streamType else AudioManager.STREAM_MUSIC
        val maxVol = runCatching { am.getStreamMaxVolume(safeStream) }.getOrDefault(15).coerceAtLeast(1)
        val prevVol = runCatching { am.getStreamVolume(safeStream) }
            .getOrDefault(lastVolumeByStream[safeStream] ?: 0)
            .coerceIn(0, maxVol)

        val targetVol = if (prevVol > 0) {
            lastNonZeroVolumeByStream[safeStream] = prevVol
            0
        } else {
            (lastNonZeroVolumeByStream[safeStream] ?: (maxVol / 3).coerceAtLeast(1)).coerceIn(1, maxVol)
        }

        lastVolumeByStream[safeStream] = targetVol
        lastVolumeTransitionSignature = "$safeStream:$prevVol->$targetVol"
        lastVolumeTransitionElapsedMs = SystemClock.elapsedRealtime()
        runCatching { am.setStreamVolume(safeStream, targetVol, 0) }
        emitVolumeEvent(
            streamType = safeStream,
            currentVolume = targetVol,
            maxVolume = maxVol,
            previousVolume = prevVol,
            edgeBounce = false,
            scheduleDismiss = true,
        )
        return true
    }

    fun toggleTorchOff(isUnlocked: Boolean) {
        if (!isUnlocked) return
        val ids = torchActiveCameraIds.toList()
        ids.forEach { cameraId ->
            runCatching { cameraManager?.setTorchMode(cameraId, false) }
        }
    }

    fun onNotificationPosted(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName in preferences.blockedPackages.value) return false
        if (sbn.packageName == appContext.packageName) return false
        val notification = sbn.notification ?: return false
        val isOngoing = sbn.isOngoing ||
            (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        if (!isOngoing) return false

        val extras = notification.extras
        if (extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) return false
        if (notification.category == Notification.CATEGORY_CALL ||
            notification.category == Notification.CATEGORY_NAVIGATION
        ) {
            return false
        }

        val parsedBadge = parseSystemBadge(sbn, notification) ?: return false
        scope.launch {
            if (sbn.packageName in preferences.blockedPackages.value) return@launch
            activeBadgesByKey.remove(sbn.key)
            activeBadgesByKey[sbn.key] = BadgeEntry(
                packageName = sbn.packageName,
                badge = parsedBadge,
                updatedAtMs = SystemClock.elapsedRealtime(),
            )
            publishOngoingIndicators()
        }
        return true
    }

    fun onNotificationRemoved(key: String) {
        scope.launch {
            if (activeBadgesByKey.remove(key) != null) {
                publishOngoingIndicators()
            }
        }
    }

    fun stop() {
        if (!started && activeBadgesByKey.isEmpty() && torchActiveCameraIds.isEmpty()) {
            scope.cancel()
            return
        }
        started = false
        clearTransientEvent()
        audioDeviceCallback?.let { cb ->
            runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
        torchCallback?.let { cb ->
            runCatching { cameraManager?.unregisterTorchCallback(cb) }
        }
        torchCallback = null
        systemReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        systemReceiver = null
        volumeObserver?.let { observer ->
            runCatching { appContext.contentResolver.unregisterContentObserver(observer) }
        }
        volumeObserver = null
        volumeBaselineInitialized = false
        lastVolumeByStream.clear()
        knownAudioDeviceIds.clear()
        torchActiveCameraIds.clear()
        activeBadgesByKey.clear()
        _ongoingIndicators.value = emptyList()
        scope.cancel()
    }

    private fun registerAudioCallback() {
        val am = audioManager ?: return
        val existingOutputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
        knownAudioDeviceIds.clear()
        existingOutputs?.forEach { device -> knownAudioDeviceIds.add(device.id) }
        audioBaselineInitialized = false
        mainHandler.post { audioBaselineInitialized = true }

        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                if (addedDevices.isNullOrEmpty()) return
                val freshDevices = addedDevices.filter { device ->
                    val added = knownAudioDeviceIds.add(device.id)
                    added && audioBaselineInitialized && isRelevantExternalOutput(device)
                }
                if (freshDevices.isEmpty()) return
                if (!preferences.config.value.enableAudioEvents) return

                val chosen = freshDevices.minByOrNull { audioTypePreferenceRank(it.type) } ?: return
                val isBluetooth = isBluetoothAudioType(chosen.type)
                emitAudioEvent(
                    deviceName = resolveAudioDeviceName(chosen, isBluetooth),
                    isBluetooth = isBluetooth,
                    isConnected = true,
                )
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                if (removedDevices.isNullOrEmpty()) return
                val lostExternal = removedDevices.filter { device ->
                    knownAudioDeviceIds.remove(device.id) &&
                        audioBaselineInitialized &&
                        isRelevantExternalOutput(device)
                }
                if (lostExternal.isEmpty()) return
                if (!preferences.config.value.enableAudioEvents) return

                val chosen = lostExternal.minByOrNull { audioTypePreferenceRank(it.type) } ?: return
                val isBluetooth = isBluetoothAudioType(chosen.type)
                val remainingOutputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()
                val sameTransportStillActive = remainingOutputs?.any { active ->
                    active.isSink &&
                        isRelevantExternalOutput(active) &&
                        isBluetoothAudioType(active.type) == isBluetooth
                } == true
                if (sameTransportStillActive) return

                emitAudioEvent(
                    deviceName = resolveAudioDeviceName(chosen, isBluetooth),
                    isBluetooth = isBluetooth,
                    isConnected = false,
                )
            }
        }
        am.registerAudioDeviceCallback(callback, mainHandler)
        audioDeviceCallback = callback
    }

    private fun registerTorchCallback() {
        val cm = cameraManager ?: return
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                val changed = if (enabled) {
                    torchActiveCameraIds.add(cameraId)
                } else {
                    torchActiveCameraIds.remove(cameraId)
                }
                if (changed) {
                    publishOngoingIndicators()
                }
            }

            override fun onTorchModeUnavailable(cameraId: String) {
                if (torchActiveCameraIds.remove(cameraId)) {
                    publishOngoingIndicators()
                }
            }
        }
        runCatching { cm.registerTorchCallback(callback, mainHandler) }
            .onSuccess { torchCallback = callback }
    }

    private fun registerSystemReceiver() {
        if (systemReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_BATTERY_LOW -> {
                        if (!preferences.config.value.enableBatteryEvents) return
                        val level = readStickyBatteryLevel()
                        emitTransientEvent(SystemEventState.LowBatteryEvent(level = level))
                    }

                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        val enabled = powerManager?.isPowerSaveMode == true
                        if (enabled == lastPowerSaveEnabled) return
                        lastPowerSaveEnabled = enabled
                        if (!preferences.config.value.enableBatteryEvents) return
                        emitTransientEvent(SystemEventState.BatterySaverEvent(enabled = enabled))
                    }

                    NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                        val enabled = isDndCurrentlyActive()
                        if (enabled == lastDndEnabled) return
                        lastDndEnabled = enabled
                        emitTransientEvent(SystemEventState.DndEvent(enabled = enabled))
                    }

                    VOLUME_CHANGED_ACTION -> {
                        handleVolumeBroadcast(intent)
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_LOW)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
                addAction(VOLUME_CHANGED_ACTION)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        systemReceiver = receiver
    }

    private fun initializeVolumeBaseline() {
        val am = audioManager ?: return
        volumeBaselineInitialized = false
        lastVolumeByStream.clear()
        SUPPORTED_VOLUME_STREAMS.forEach { stream ->
            val current = runCatching { am.getStreamVolume(stream) }.getOrDefault(0).coerceAtLeast(0)
            lastVolumeByStream[stream] = current
            if (current > 0) {
                lastNonZeroVolumeByStream[stream] = current
            }
        }
        mainHandler.postDelayed({ volumeBaselineInitialized = true }, VOLUME_STARTUP_SUPPRESS_MS)
    }

    private fun registerVolumeObserver() {
        if (volumeObserver != null) return
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                if (!volumeBaselineInitialized || !started) return
                val am = audioManager ?: return
                for (stream in SUPPORTED_VOLUME_STREAMS) {
                    val current = runCatching { am.getStreamVolume(stream) }.getOrNull() ?: continue
                    val prev = lastVolumeByStream[stream] ?: current
                    if (current != prev) {
                        val maxVol = runCatching { am.getStreamMaxVolume(stream) }.getOrDefault(15).coerceAtLeast(1)
                        val clamped = current.coerceIn(0, maxVol)
                        val sig = "$stream:$prev->$clamped"
                        val now = SystemClock.elapsedRealtime()
                        lastVolumeByStream[stream] = clamped
                        if (clamped > 0) {
                            lastNonZeroVolumeByStream[stream] = clamped
                        }
                        if (sig == lastVolumeTransitionSignature &&
                            now - lastVolumeTransitionElapsedMs < VOLUME_SIGNAL_DEDUPE_MS
                        ) {
                            return
                        }
                        lastVolumeTransitionSignature = sig
                        lastVolumeTransitionElapsedMs = now
                        emitVolumeEvent(
                            streamType = stream,
                            currentVolume = clamped,
                            maxVolume = maxVol,
                            previousVolume = prev,
                            edgeBounce = false,
                            scheduleDismiss = !isUserInteractingWithVolume,
                        )
                        return
                    }
                }
            }
        }
        runCatching {
            appContext.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer,
            )
        }.onSuccess {
            volumeObserver = observer
        }
    }

    private fun handleVolumeBroadcast(intent: Intent) {
        if (!volumeBaselineInitialized || !started) return
        val am = audioManager ?: return
        runCatching {
            val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            if (streamType !in SUPPORTED_VOLUME_STREAMS) return@runCatching
            val maxVol = runCatching { am.getStreamMaxVolume(streamType) }.getOrDefault(15).coerceAtLeast(1)
            val fallbackLive = runCatching { am.getStreamVolume(streamType) }.getOrDefault(0).coerceIn(0, maxVol)
            val rawNew = intent.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, fallbackLive)
            val prevRecorded = lastVolumeByStream[streamType] ?: fallbackLive
            val rawPrev = intent.getIntExtra(EXTRA_PREV_VOLUME_STREAM_VALUE, prevRecorded)
            val newVol = rawNew.coerceIn(0, maxVol)
            val prevVol = rawPrev.coerceIn(0, maxVol)
            val now = SystemClock.elapsedRealtime()

            val activeVolumeShowing = _transientEvent.value as? SystemEventState.VolumeEvent
            val atEdgeOnActiveStream = newVol == prevVol &&
                (newVol == 0 || newVol == maxVol) &&
                activeVolumeShowing?.streamType == streamType

            if (newVol == prevVol && !atEdgeOnActiveStream) {
                lastVolumeByStream[streamType] = newVol
                return@runCatching
            }

            if (newVol != prevVol) {
                val sig = "$streamType:$prevVol->$newVol"
                lastVolumeByStream[streamType] = newVol
                if (newVol > 0) {
                    lastNonZeroVolumeByStream[streamType] = newVol
                }
                if (sig == lastVolumeTransitionSignature &&
                    now - lastVolumeTransitionElapsedMs < VOLUME_SIGNAL_DEDUPE_MS
                ) {
                    return@runCatching
                }
                lastVolumeTransitionSignature = sig
                lastVolumeTransitionElapsedMs = now
            }

            emitVolumeEvent(
                streamType = streamType,
                currentVolume = newVol,
                maxVolume = maxVol,
                previousVolume = prevVol,
                edgeBounce = atEdgeOnActiveStream,
                scheduleDismiss = !isUserInteractingWithVolume,
            )
        }
    }

    private fun emitVolumeEvent(
        streamType: Int,
        currentVolume: Int,
        maxVolume: Int,
        previousVolume: Int,
        edgeBounce: Boolean,
        scheduleDismiss: Boolean,
    ) {
        if (edgeBounce) {
            volumeEdgeBounceSignal++
        }
        volumeSequenceId++
        val event = SystemEventState.VolumeEvent(
            streamType = streamType,
            currentVolume = currentVolume,
            maxVolume = maxVolume,
            previousVolume = previousVolume,
            isMuted = currentVolume <= 0,
            edgeBounceSignal = volumeEdgeBounceSignal,
            sequenceId = volumeSequenceId,
        )
        _transientEvent.value = event
        if (scheduleDismiss) {
            scheduleTransientDismiss(VOLUME_TRANSIENT_DURATION_MS)
        } else {
            transientDismissJob?.cancel()
            transientDismissJob = null
        }
    }

    private fun emitAudioEvent(
        deviceName: String,
        isBluetooth: Boolean,
        isConnected: Boolean,
    ) {
        val now = SystemClock.elapsedRealtime()
        val dedupeKey = "$isBluetooth:$isConnected:$deviceName"
        if (dedupeKey == lastAudioDedupeKey && now - lastAudioEmitElapsedMs < AUDIO_DEDUPE_MS) {
            return
        }
        lastAudioDedupeKey = dedupeKey
        lastAudioEmitElapsedMs = now
        emitTransientEvent(
            SystemEventState.AudioDeviceEvent(
                deviceName = deviceName,
                isBluetooth = isBluetooth,
                isConnected = isConnected,
            ),
        )
    }

    private fun emitTransientEvent(event: SystemEventState) {
        if (_transientEvent.value == event) {
            _transientEvent.value = null
        }
        _transientEvent.value = event
        scheduleTransientDismiss(TRANSIENT_DURATION_MS)
    }

    private fun scheduleTransientDismiss(durationMs: Long) {
        transientDismissJob?.cancel()
        transientDismissJob = scope.launch {
            delay(durationMs)
            if (!isUserInteractingWithVolume) {
                _transientEvent.value = null
            }
        }
    }

    private fun publishOngoingIndicators() {
        val config = preferences.config.value
        val result = ArrayList<SystemEventState>(4)
        if (config.enableSystemBadges && activeBadgesByKey.isNotEmpty()) {
            val badges = activeBadgesByKey.values
                .sortedWith(
                    compareBy<BadgeEntry> { badgePriorityRank(it.badge.type) }
                        .thenByDescending { it.updatedAtMs },
                )
            val seenTypes = HashSet<SystemBadgeType>(4)
            badges.forEach { entry ->
                if (seenTypes.add(entry.badge.type)) {
                    result.add(entry.badge)
                }
            }
        }
        if (config.enableFlashlightEvent && torchActiveCameraIds.isNotEmpty()) {
            val insertAt = result.indexOfFirst {
                it is SystemEventState.SystemBadgeEvent &&
                    (it.type == SystemBadgeType.HOTSPOT || it.type == SystemBadgeType.VPN)
            }
            val torchEvent = SystemEventState.FlashlightEvent(isOn = true)
            if (insertAt >= 0) {
                result.add(insertAt, torchEvent)
            } else {
                result.add(torchEvent)
            }
        }
        _ongoingIndicators.value = result
    }

    private fun parseSystemBadge(
        sbn: StatusBarNotification,
        notification: Notification,
    ): SystemEventState.SystemBadgeEvent? {
        val pkg = sbn.packageName
        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val channelId = notification.channelId.orEmpty()
        val combined = "$title $text $subText $channelId"

        if ((pkg in SCREEN_REC_PACKAGES || pkg in SYSTEM_NOTIFICATION_PACKAGES || "screen_rec" in channelId.lowercase() || "screenrecord" in channelId.lowercase()) &&
            SCREEN_REC_REGEX.containsMatchIn(combined)
        ) {
            return SystemEventState.SystemBadgeEvent(
                type = SystemBadgeType.SCREEN_RECORDING,
                label = "Screen Rec",
            )
        }

        if ((pkg in AUDIO_REC_PACKAGES || pkg in SYSTEM_NOTIFICATION_PACKAGES) &&
            AUDIO_REC_REGEX.containsMatchIn(combined)
        ) {
            return SystemEventState.SystemBadgeEvent(
                type = SystemBadgeType.AUDIO_RECORDING,
                label = "Recording",
            )
        }

        if (pkg in HOTSPOT_PACKAGES && HOTSPOT_REGEX.containsMatchIn(combined)) {
            return SystemEventState.SystemBadgeEvent(
                type = SystemBadgeType.HOTSPOT,
                label = "Hotspot",
            )
        }

        val isVpnPackage = pkg in VPN_PACKAGES
        val isServiceVpn = notification.category == Notification.CATEGORY_SERVICE &&
            VPN_REGEX.containsMatchIn("$title $text $channelId")
        if ((isVpnPackage && VPN_REGEX.containsMatchIn(combined)) ||
            (pkg in SYSTEM_NOTIFICATION_PACKAGES && VPN_REGEX.containsMatchIn(combined)) ||
            isServiceVpn
        ) {
            return SystemEventState.SystemBadgeEvent(
                type = SystemBadgeType.VPN,
                label = "VPN",
            )
        }

        return null
    }

    private fun readStickyBatteryLevel(): Int {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (rawLevel >= 0 && rawScale > 0) {
            return (rawLevel * 100 / rawScale).coerceIn(0, 100)
        }
        return batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }
            ?: 15
    }

    private fun isDndCurrentlyActive(): Boolean {
        val filter = notificationManager?.currentInterruptionFilter
            ?: return false
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private fun isRelevantExternalOutput(device: AudioDeviceInfo): Boolean =
        device.isSink && (isBluetoothAudioType(device.type) || isWiredAudioType(device.type))

    private fun isBluetoothAudioType(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        -> true
        else -> false
    }

    private fun isWiredAudioType(type: Int): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        -> true
        else -> false
    }

    private fun audioTypePreferenceRank(type: Int): Int = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 0
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        -> 1
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        -> 2
        AudioDeviceInfo.TYPE_USB_DEVICE -> 3
        AudioDeviceInfo.TYPE_HEARING_AID -> 4
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 5
        else -> 9
    }

    private fun resolveAudioDeviceName(device: AudioDeviceInfo, isBluetooth: Boolean): String {
        val raw = device.productName?.toString()?.trim().orEmpty()
        val isGenericPhoneName = raw.equals(Build.MODEL, ignoreCase = true) ||
            raw.equals(Build.PRODUCT, ignoreCase = true)
        return if (raw.isNotEmpty() && !isGenericPhoneName) {
            raw
        } else if (isBluetooth) {
            "Bluetooth Audio"
        } else {
            "Wired Audio"
        }
    }

    private fun badgePriorityRank(type: SystemBadgeType): Int = when (type) {
        SystemBadgeType.SCREEN_RECORDING -> 0
        SystemBadgeType.AUDIO_RECORDING -> 1
        SystemBadgeType.HOTSPOT -> 2
        SystemBadgeType.VPN -> 3
    }

    private companion object {
        const val TRANSIENT_DURATION_MS = 3000L
        const val VOLUME_TRANSIENT_DURATION_MS = 2500L
        const val VOLUME_STARTUP_SUPPRESS_MS = 300L
        const val VOLUME_SIGNAL_DEDUPE_MS = 60L
        const val AUDIO_DEDUPE_MS = 900L

        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        const val EXTRA_PREV_VOLUME_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"

        val SUPPORTED_VOLUME_STREAMS = setOf(
            AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_RING,
            AudioManager.STREAM_VOICE_CALL,
            AudioManager.STREAM_ALARM,
        )

        val SYSTEM_NOTIFICATION_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.vpndialogs",
            "com.android.networkstack.tethering",
            "com.google.android.networkstack.tethering",
        )

        val SCREEN_REC_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.screenrecorder",
            "com.oplus.screenrecorder",
            "com.oneplus.screenrecorder",
            "com.miui.screenrecorder",
            "com.samsung.android.app.smartcapture",
        )

        val AUDIO_REC_PACKAGES = setOf(
            "com.google.android.apps.recorder",
            "com.android.soundrecorder",
            "com.sec.android.app.voicenote",
            "com.oneplus.soundrecorder",
            "com.oplus.soundrecorder",
            "com.miui.voicerecorder",
            "com.huawei.android.soundrecorder",
            "com.nothing.soundrecorder",
        )

        val HOTSPOT_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.networkstack.tethering",
            "com.google.android.networkstack.tethering",
            "com.samsung.android.server.wifi.softap",
        )

        val VPN_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.vpndialogs",
            "com.android.settings",
        )

        val SCREEN_REC_REGEX = Regex("(?i)\\b(screen\\s*record(?:ing|er)?|recording\\s+screen|tap\\s+to\\s+stop\\s+recording|screenrecord)\\b")
        val AUDIO_REC_REGEX = Regex("(?i)\\b(voice\\s*record(?:ing|er)?|audio\\s*record(?:ing|er)?|sound\\s*record(?:er|ing)|recording\\s+(?:audio|voice|sound)|mic(?:rophone)?\\s+in\\s+use)\\b")
        val HOTSPOT_REGEX = Regex("(?i)\\b(hotspot|wi-?fi\\s+hotspot|portable\\s+hotspot|tethering\\s+active|hotspot\\s+active)\\b")
        val VPN_REGEX = Regex("(?i)\\b(vpn|vpn\\s+is\\s+activated|connected\\s+to\\s+vpn|always-on\\s+vpn)\\b")
    }
}

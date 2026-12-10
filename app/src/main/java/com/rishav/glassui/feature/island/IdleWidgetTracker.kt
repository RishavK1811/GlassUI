package com.rishav.glassui.feature.island

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class IdleWidgetMode {
    CLOCK,
    BATTERY,
    ALARM,
}

@Immutable
data class IdleWidgetSnapshot(
    val timeText: String,
    val dateText: String,
    val batteryPercent: Int,
    val nextAlarmText: String?,
    val isDndActive: Boolean,
)

class IdleWidgetTracker(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = IslandPreferences.getInstance(appContext)
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)
    private val batteryManager = appContext.getSystemService(BatteryManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _snapshot = MutableStateFlow<IdleWidgetSnapshot?>(null)
    val snapshot: StateFlow<IdleWidgetSnapshot?> = _snapshot.asStateFlow()

    private val _activeMode = MutableStateFlow(IdleWidgetMode.CLOCK)
    val activeMode: StateFlow<IdleWidgetMode> = _activeMode.asStateFlow()

    private var tickReceiver: BroadcastReceiver? = null
    private var isScreenOn = true
    private var isUnlocked = false

    init {
        scope.launch {
            preferences.config.collect { config ->
                syncActiveMode(config)
                syncReceiverAndSnapshot()
            }
        }
    }

    fun updateDeviceState(screenOn: Boolean, unlocked: Boolean) {
        val changed = isScreenOn != screenOn || isUnlocked != unlocked
        isScreenOn = screenOn
        isUnlocked = unlocked
        if (changed) {
            syncReceiverAndSnapshot()
        }
    }

    fun cycleMode(step: Int) {
        val enabledModes = resolveEnabledModes(preferences.config.value)
        if (enabledModes.size <= 1) return
        val currentIndex = enabledModes.indexOf(_activeMode.value).takeIf { it >= 0 } ?: 0
        val nextIndex = Math.floorMod(currentIndex + step, enabledModes.size)
        _activeMode.value = enabledModes[nextIndex]
    }

    fun refreshNow() {
        syncReceiverAndSnapshot()
    }

    fun stop() {
        unregisterTickReceiver()
        _snapshot.value = null
        scope.cancel()
    }

    private fun syncActiveMode(config: IslandConfig) {
        val enabledModes = resolveEnabledModes(config)
        if (enabledModes.isNotEmpty() && _activeMode.value !in enabledModes) {
            _activeMode.value = enabledModes.first()
        }
    }

    private fun syncReceiverAndSnapshot() {
        val config = preferences.config.value
        val enabledModes = resolveEnabledModes(config)
        val shouldTick = config.enableIdleWidgets && isScreenOn && enabledModes.isNotEmpty()
        if (shouldTick) {
            registerTickReceiver()
        } else {
            unregisterTickReceiver()
        }

        if (shouldTick && isUnlocked) {
            _snapshot.value = buildSnapshot()
        } else {
            _snapshot.value = null
        }
    }

    private fun registerTickReceiver() {
        if (tickReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (isScreenOn && isUnlocked && preferences.config.value.enableIdleWidgets) {
                    _snapshot.value = buildSnapshot()
                }
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        tickReceiver = receiver
    }

    private fun unregisterTickReceiver() {
        tickReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        tickReceiver = null
    }

    private fun buildSnapshot(): IdleWidgetSnapshot {
        val nowMs = System.currentTimeMillis()
        val nowDate = Date(nowMs)
        val locale = Locale.getDefault()
        val is24Hour = DateFormat.is24HourFormat(appContext)
        val timePattern = if (is24Hour) "HH:mm" else "hh:mm"
        val timeText = SimpleDateFormat(timePattern, locale).format(nowDate)
        val dateText = SimpleDateFormat("EEE, d MMM", locale).format(nowDate)
        val batteryPercent = readStickyBatteryPercent()
        val nextAlarmText = readNextAlarmText(nowMs = nowMs, is24Hour = is24Hour, locale = locale)
        val filter = notificationManager?.currentInterruptionFilter
            ?: NotificationManager.INTERRUPTION_FILTER_ALL
        val isDndActive = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN

        return IdleWidgetSnapshot(
            timeText = timeText,
            dateText = dateText,
            batteryPercent = batteryPercent,
            nextAlarmText = nextAlarmText,
            isDndActive = isDndActive,
        )
    }

    private fun readStickyBatteryPercent(): Int {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (rawLevel >= 0 && rawScale > 0) {
            return (rawLevel * 100 / rawScale).coerceIn(0, 100)
        }
        return batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }
            ?: 0
    }

    private fun readNextAlarmText(
        nowMs: Long,
        is24Hour: Boolean,
        locale: Locale,
    ): String? {
        val triggerMs = runCatching { alarmManager?.nextAlarmClock?.triggerTime }
            .getOrNull()
            ?.takeIf { it > nowMs }
            ?: return null
        val diffMs = triggerMs - nowMs
        val pattern = when {
            diffMs >= ONE_DAY_MS -> if (is24Hour) "EEE HH:mm" else "EEE h:mm a"
            is24Hour -> "HH:mm"
            else -> "h:mm a"
        }
        return SimpleDateFormat(pattern, locale).format(Date(triggerMs))
    }

    companion object {
        private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

        fun resolveEnabledModes(config: IslandConfig): List<IdleWidgetMode> = buildList(3) {
            if (config.enableIdleClock) add(IdleWidgetMode.CLOCK)
            if (config.enableIdleBattery) add(IdleWidgetMode.BATTERY)
            if (config.enableIdleAlarm) add(IdleWidgetMode.ALARM)
        }
    }
}

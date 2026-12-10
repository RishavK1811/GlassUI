package com.rishav.glassui.feature.island

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Immutable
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

@Immutable
data class ChargingEventState(
    val level: Int,
    val isFastOrAc: Boolean,
)

class ChargingTracker(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _chargingState = MutableStateFlow<ChargingEventState?>(null)
    val chargingState: StateFlow<ChargingEventState?> = _chargingState.asStateFlow()

    private var powerReceiver: BroadcastReceiver? = null
    private var dismissJob: Job? = null

    fun start() {
        if (powerReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_POWER_CONNECTED -> onPowerConnected()
                    Intent.ACTION_POWER_DISCONNECTED -> onPowerDisconnected()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        powerReceiver = receiver
    }

    fun stop() {
        dismissJob?.cancel()
        dismissJob = null
        powerReceiver?.let { receiver ->
            runCatching { appContext.unregisterReceiver(receiver) }
        }
        powerReceiver = null
        _chargingState.value = null
        scope.cancel()
    }

    private fun onPowerConnected() {
        val state = readChargingSnapshot()
        _chargingState.value = state
        dismissJob?.cancel()
        dismissJob = scope.launch {
            delay(DISPLAY_DURATION_MS)
            _chargingState.value = null
        }
    }

    private fun onPowerDisconnected() {
        dismissJob?.cancel()
        dismissJob = null
        _chargingState.value = null
    }

    private fun readChargingSnapshot(): ChargingEventState {
        val batteryIntent = appContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        val rawLevel = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val rawScale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val level = if (rawLevel >= 0 && rawScale > 0) {
            (rawLevel * 100 / rawScale).coerceIn(0, 100)
        } else {
            appContext.getSystemService(BatteryManager::class.java)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 }
                ?: 0
        }
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isFastOrAc = (plugged and (BatteryManager.BATTERY_PLUGGED_AC or BatteryManager.BATTERY_PLUGGED_WIRELESS)) != 0
        return ChargingEventState(level = level, isFastOrAc = isFastOrAc)
    }

    private companion object {
        const val DISPLAY_DURATION_MS = 3500L
    }
}

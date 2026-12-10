package com.rishav.glassui.feature.island

import androidx.compose.runtime.Immutable

enum class SystemBadgeType {
    SCREEN_RECORDING,
    AUDIO_RECORDING,
    HOTSPOT,
    VPN,
}

@Immutable
sealed interface SystemEventState {
    val isOngoing: Boolean
        get() = this is FlashlightEvent || this is SystemBadgeEvent

    @Immutable
    data class AudioDeviceEvent(
        val deviceName: String,
        val isBluetooth: Boolean,
        val isConnected: Boolean,
    ) : SystemEventState

    @Immutable
    data class LowBatteryEvent(
        val level: Int,
    ) : SystemEventState

    @Immutable
    data class BatterySaverEvent(
        val enabled: Boolean,
    ) : SystemEventState

    @Immutable
    data class DndEvent(
        val enabled: Boolean,
    ) : SystemEventState

    @Immutable
    data class VolumeEvent(
        val streamType: Int,
        val currentVolume: Int,
        val maxVolume: Int,
        val previousVolume: Int,
        val isMuted: Boolean = currentVolume <= 0,
        val edgeBounceSignal: Int = 0,
        val sequenceId: Long = 0L,
    ) : SystemEventState {
        val fraction: Float
            get() = if (maxVolume > 0) {
                (currentVolume.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    @Immutable
    data class FlashlightEvent(
        val isOn: Boolean,
    ) : SystemEventState

    @Immutable
    data class SystemBadgeEvent(
        val type: SystemBadgeType,
        val label: String,
    ) : SystemEventState
}

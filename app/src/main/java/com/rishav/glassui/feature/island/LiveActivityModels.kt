package com.rishav.glassui.feature.island

import android.app.Notification
import android.app.PendingIntent
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

@Immutable
sealed interface LiveActivityState {
    val key: String
    val packageName: String
    val appName: String
    val contentIntent: PendingIntent?

    @Immutable
    data class CallActivity(
        override val key: String,
        override val packageName: String,
        override val appName: String,
        val callerName: String,
        val statusText: String,
        val isIncoming: Boolean,
        val baseTimeMs: Long,
        val isOngoingTimer: Boolean,
        val appIcon: ImageBitmap?,
        val answerIntent: PendingIntent?,
        val declineIntent: PendingIntent?,
        val secondaryAction: Notification.Action? = null,
        val answerLabel: String = "Answer",
        val declineLabel: String = "Decline",
        override val contentIntent: PendingIntent?,
    ) : LiveActivityState

    @Immutable
    data class TimerActivity(
        override val key: String,
        override val packageName: String,
        override val appName: String,
        val label: String,
        val baseTimeMs: Long,
        val isCountDown: Boolean,
        val isPaused: Boolean,
        val pausedDisplayText: String,
        val actions: List<IslandNotificationAction>,
        override val contentIntent: PendingIntent?,
    ) : LiveActivityState

    @Immutable
    data class RideDeliveryActivity(
        override val key: String,
        override val packageName: String,
        override val appName: String,
        val brandName: String,
        val title: String,
        val subtitle: String,
        val etaBadge: String,
        val progress: Float?,
        val accentHex: Long,
        val appIcon: ImageBitmap?,
        override val contentIntent: PendingIntent?,
        val hasSensitiveCue: Boolean = false,
    ) : LiveActivityState

    @Immutable
    data class NavigationActivity(
        override val key: String,
        override val packageName: String,
        override val appName: String,
        val maneuverText: String,
        val distanceText: String,
        val etaText: String,
        val appIcon: ImageBitmap?,
        val turnIcon: ImageBitmap?,
        override val contentIntent: PendingIntent?,
    ) : LiveActivityState

    @Immutable
    data class DownloadActivity(
        override val key: String,
        override val packageName: String,
        override val appName: String,
        val title: String,
        val progress: Int,
        val maxProgress: Int,
        val isIndeterminate: Boolean,
        val statusDetail: String,
        val appIcon: ImageBitmap?,
        override val contentIntent: PendingIntent?,
    ) : LiveActivityState
}

internal fun LiveActivityState.priorityRank(): Int = when (this) {
    is LiveActivityState.CallActivity -> if (isIncoming) 0 else 1
    is LiveActivityState.NavigationActivity -> 2
    is LiveActivityState.RideDeliveryActivity -> 3
    is LiveActivityState.TimerActivity -> 4
    is LiveActivityState.DownloadActivity -> 5
}

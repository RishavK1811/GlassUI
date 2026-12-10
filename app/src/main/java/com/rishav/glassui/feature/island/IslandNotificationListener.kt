package com.rishav.glassui.feature.island

import android.app.Notification
import android.app.NotificationManager
import android.media.session.MediaSession
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class IslandNotificationListener : NotificationListenerService() {

    private val preferences by lazy { IslandPreferences.getInstance(applicationContext) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        connectionCallback?.invoke(true)
    }

    override fun onListenerDisconnected() {
        isConnected = false
        connectionCallback?.invoke(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        if (statusBarNotification.packageName in preferences.blockedPackages.value) return
        if (statusBarNotification.packageName == packageName) return
        val notification = statusBarNotification.notification ?: return

        val mediaToken = extractMediaToken(notification.extras)
        if (mediaToken != null) {
            mediaTracker?.onMediaTokenPosted(mediaToken)
            return
        }

        if (systemEventTracker?.onNotificationPosted(statusBarNotification) == true) {
            return
        }

        if (liveActivityTracker?.onNotificationPosted(statusBarNotification) == true) {
            return
        }

        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (notification.category == Notification.CATEGORY_TRANSPORT ||
            notification.category == Notification.CATEGORY_PROGRESS ||
            notification.category == Notification.CATEGORY_SERVICE
        ) {
            return
        }

        val interruptionFilter = currentInterruptionFilter
        if (interruptionFilter == INTERRUPTION_FILTER_NONE ||
            interruptionFilter == INTERRUPTION_FILTER_ALARMS
        ) {
            return
        }

        val ranking = Ranking()
        if (currentRanking?.getRanking(statusBarNotification.key, ranking) == true &&
            (ranking.isAmbient || ranking.importance <= NotificationManager.IMPORTANCE_MIN)
        ) {
            return
        }

        notificationTracker?.onNotificationPosted(statusBarNotification)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        systemEventTracker?.onNotificationRemoved(key)
        liveActivityTracker?.onNotificationRemoved(key)
        notificationTracker?.onNotificationRemoved(key)
    }

    private fun extractMediaToken(extras: Bundle?): MediaSession.Token? {
        if (extras == null || !extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
        }
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        @Volatile
        private var connectionCallback: ((Boolean) -> Unit)? = null

        @Volatile
        private var systemEventTracker: SystemEventTracker? = null

        @Volatile
        private var liveActivityTracker: LiveActivityTracker? = null

        @Volatile
        private var notificationTracker: NotificationTracker? = null

        @Volatile
        private var mediaTracker: MediaSessionTracker? = null

        fun bindTrackers(
            onConnectionChanged: (Boolean) -> Unit,
            systemEventTracker: SystemEventTracker,
            liveActivityTracker: LiveActivityTracker,
            notificationTracker: NotificationTracker,
            mediaTracker: MediaSessionTracker,
        ) {
            connectionCallback = onConnectionChanged
            this.systemEventTracker = systemEventTracker
            this.liveActivityTracker = liveActivityTracker
            this.notificationTracker = notificationTracker
            this.mediaTracker = mediaTracker
            if (isConnected) {
                onConnectionChanged(true)
            }
        }

        fun unbindTrackers() {
            connectionCallback = null
            systemEventTracker = null
            liveActivityTracker = null
            notificationTracker = null
            mediaTracker = null
        }

        fun triggerLocalTestNotification(): Boolean {
            val tracker = notificationTracker ?: return false
            tracker.showLocalTestAlert()
            return true
        }
    }
}

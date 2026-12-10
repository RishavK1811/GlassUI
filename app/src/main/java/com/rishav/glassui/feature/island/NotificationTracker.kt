package com.rishav.glassui.feature.island

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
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
import kotlin.math.roundToInt

@Immutable
data class IslandNotificationAction(
    val title: String,
    val actionIntent: PendingIntent,
    val remoteInput: RemoteInput? = null,
) {
    val isReply: Boolean get() = remoteInput != null
}

@Immutable
data class IslandNotificationItem(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val isOtp: Boolean,
    val isMessaging: Boolean = false,
    val appIcon: ImageBitmap?,
    val picture: ImageBitmap? = null,
    val contentIntent: PendingIntent? = null,
    val actions: List<IslandNotificationAction> = emptyList(),
)

@Immutable
data class IslandNotificationState(
    val key: String,
    val packageName: String = "",
    val appName: String,
    val title: String,
    val text: String,
    val isOtp: Boolean,
    val isMessaging: Boolean = false,
    val appIcon: ImageBitmap?,
    val picture: ImageBitmap? = null,
    val contentIntent: PendingIntent?,
    val actions: List<IslandNotificationAction> = emptyList(),
    val groupedItems: List<IslandNotificationItem> = emptyList(),
    val selectedIndex: Int = 0,
    val groupCount: Int = 1,
    val alertEpoch: Long = 0L,
    val alertSequenceId: Long = 0L,
)

@Immutable
data class ActiveReplyTarget(
    val notificationKey: String,
    val action: IslandNotificationAction,
)

class NotificationTracker(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val notificationManager = appContext.getSystemService(NotificationManager::class.java)
    private val preferences = IslandPreferences.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _notificationState = MutableStateFlow<IslandNotificationState?>(null)
    val notificationState: StateFlow<IslandNotificationState?> = _notificationState.asStateFlow()

    private val _activeReplyTarget = MutableStateFlow<ActiveReplyTarget?>(null)
    val activeReplyTarget: StateFlow<ActiveReplyTarget?> = _activeReplyTarget.asStateFlow()

    private val _drafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val drafts: StateFlow<Map<String, String>> = _drafts.asStateFlow()

    private val appMetaCache = LruCache<String, CachedAppMeta>(MAX_CACHED_APPS)
    private val groupedByPackage = LinkedHashMap<String, MutableList<TrackedEntry>>()
    private val pendingQueue = ArrayDeque<PendingAlert>(MAX_PENDING_ALERTS)
    private var activePackage: String? = null
    private var selectedKey: String? = null
    private var activeDisplayedAtMs = 0L
    private var alertEpoch = 0L
    private var alertSequenceId = 0L
    private var testAlertCounter = 0
    private var dismissJob: Job? = null
    private var queueAdvanceJob: Job? = null
    private var isExpanded = false
    private var hasActiveMusic = false

    private data class CachedAppMeta(
        val appName: String,
        val appIcon: ImageBitmap?,
    )

    private data class TrackedEntry(
        val item: IslandNotificationItem,
        var expiresAtMs: Long,
        val signature: Int,
    )

    private data class PendingAlert(
        val item: IslandNotificationItem,
        val signature: Int,
        val isTestAlert: Boolean = false,
    )

    init {
        scope.launch {
            preferences.blockedPackages.collect { blocked ->
                val activeRemoved = activePackage in blocked
                val removedPackages = groupedByPackage.keys.filter { it in blocked }
                val queueRemoved = pendingQueue.removeAll { it.item.packageName in blocked }
                if (removedPackages.isNotEmpty() || queueRemoved) {
                    removedPackages.forEach { removePackageInternal(it) }
                    if (activeRemoved) {
                        activeDisplayedAtMs = 0L
                    }
                    promoteNextOrRebuild()
                }
            }
        }
    }

    fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName in preferences.blockedPackages.value) return
        if (sbn.packageName == appContext.packageName) return
        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (notification.category == Notification.CATEGORY_TRANSPORT ||
            notification.category == Notification.CATEGORY_PROGRESS ||
            notification.category == Notification.CATEGORY_SERVICE
        ) {
            return
        }
        val interruptionFilter = notificationManager?.currentInterruptionFilter
            ?: NotificationManager.INTERRUPTION_FILTER_ALL
        if (interruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS
        ) {
            return
        }

        val extras = notification.extras
        if (extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) return

        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val primaryText = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val text = primaryText.ifBlank {
            extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        }
        if (title.isBlank() && text.isBlank()) return

        val appMeta = resolveAppMeta(sbn.packageName, notification)
        val appName = appMeta.appName
        val appIcon = appMeta.appIcon
        val isOtp = detectOtp(title = title, text = text)
        val picture = if (!isOtp) extractPictureBitmap(extras) else null
        val actions = extractActions(notification)
        val isMessaging = notification.category == Notification.CATEGORY_MESSAGE ||
            extras?.getString(Notification.EXTRA_TEMPLATE)?.endsWith("MessagingStyle") == true ||
            actions.any { it.isReply }
        val resolvedTitle = title.ifBlank { appName }
        val signature = computeSignature(resolvedTitle, text, isOtp, actions, picture != null)
        val item = IslandNotificationItem(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = resolvedTitle,
            text = text,
            isOtp = isOtp,
            isMessaging = isMessaging,
            appIcon = appIcon,
            picture = picture,
            contentIntent = notification.contentIntent,
            actions = actions,
        )

        scope.launch {
            if (item.packageName in preferences.blockedPackages.value) return@launch
            enqueueOrPresentAlert(
                item = item,
                signature = signature,
                now = SystemClock.elapsedRealtime(),
            )
        }
    }

    fun onNotificationRemoved(key: String) {
        scope.launch {
            val wasActiveDisplayed = selectedKey == key
            val removed = removeKeyInternal(key)
            if (removed) {
                if (wasActiveDisplayed && pendingQueue.isNotEmpty()) {
                    activeDisplayedAtMs = 0L
                    promoteNextOrRebuild()
                } else {
                    rebuildAndSchedule()
                }
            }
        }
    }

    fun selectGroupedNotification(index: Int) {
        scope.launch {
            val pkg = activePackage ?: return@launch
            val list = groupedByPackage[pkg] ?: return@launch
            if (list.isEmpty()) return@launch
            val safeIdx = index.coerceIn(0, list.lastIndex)
            val nextKey = list[safeIdx].item.key
            if (selectedKey == nextKey) return@launch
            selectedKey = nextKey
            if (_activeReplyTarget.value?.notificationKey != nextKey) {
                _activeReplyTarget.value = null
            }
            rebuildAndSchedule()
        }
    }

    fun cycleGroupedNotification(delta: Int) {
        scope.launch {
            val state = _notificationState.value ?: return@launch
            if (state.groupCount <= 1) return@launch
            val nextIdx = (state.selectedIndex + delta).mod(state.groupCount)
            selectGroupedNotification(nextIdx)
        }
    }

    fun startReply(notificationKey: String, action: IslandNotificationAction) {
        if (!action.isReply) return
        scope.launch {
            isExpanded = true
            _activeReplyTarget.value = ActiveReplyTarget(
                notificationKey = notificationKey,
                action = action,
            )
            dismissJob?.cancel()
            scheduleNextExpiration()
        }
    }

    fun updateReplyDraft(notificationKey: String, text: String) {
        scope.launch {
            if (text.isEmpty()) {
                _drafts.value = _drafts.value - notificationKey
            } else {
                _drafts.value = _drafts.value + (notificationKey to text)
            }
        }
    }

    fun cancelReply(clearDraft: Boolean = false) {
        scope.launch {
            val key = _activeReplyTarget.value?.notificationKey
            _activeReplyTarget.value = null
            if (clearDraft && key != null) {
                _drafts.value = _drafts.value - key
            }
            if (pendingQueue.isNotEmpty()) {
                scheduleQueueAdvance()
            }
        }
    }

    fun sendActiveReply(onComplete: () -> Unit = {}) {
        scope.launch {
            val target = _activeReplyTarget.value ?: return@launch
            val remoteInput = target.action.remoteInput ?: return@launch
            val replyText = _drafts.value[target.notificationKey]?.trim().orEmpty()
            if (replyText.isEmpty()) return@launch

            val fillInIntent = Intent().apply {
                val results = Bundle().apply {
                    putCharSequence(remoteInput.resultKey, replyText)
                }
                RemoteInput.addResultsToIntent(arrayOf(remoteInput), this, results)
            }
            val sent = runCatching {
                target.action.actionIntent.send(appContext, 0, fillInIntent)
            }.isSuccess
            if (sent) {
                _activeReplyTarget.value = null
                _drafts.value = _drafts.value - target.notificationKey
                removeKeyInternal(target.notificationKey)
                isExpanded = false
                activeDisplayedAtMs = 0L
                promoteNextOrRebuild()
                onComplete()
            }
        }
    }

    fun triggerAction(notificationKey: String, action: IslandNotificationAction, onComplete: () -> Unit = {}) {
        if (action.isReply) {
            startReply(notificationKey, action)
            return
        }
        runCatching { action.actionIntent.send() }
        scope.launch {
            removeKeyInternal(notificationKey)
            isExpanded = false
            activeDisplayedAtMs = 0L
            promoteNextOrRebuild()
            onComplete()
        }
    }

    fun setHasActiveMusic(hasMusic: Boolean) {
        scope.launch {
            if (hasActiveMusic == this@NotificationTracker.hasActiveMusic) return@launch
            this@NotificationTracker.hasActiveMusic = hasMusic
            val now = SystemClock.elapsedRealtime()
            val nextTimeout = retentionTimeoutMs(isOtp = false)
            groupedByPackage.values.forEach { list ->
                list.forEach { entry ->
                    if (!entry.item.isOtp) {
                        entry.expiresAtMs = now + nextTimeout
                    }
                }
            }
            if (groupedByPackage.isNotEmpty()) {
                scheduleNextExpiration(now)
            }
        }
    }

    fun setExpanded(expanded: Boolean) {
        scope.launch {
            isExpanded = expanded
            if (!expanded) {
                _activeReplyTarget.value = null
                val now = SystemClock.elapsedRealtime()
                groupedByPackage.values.forEach { list ->
                    list.forEach { entry ->
                        if (!entry.item.isOtp && entry.expiresAtMs < now + MIN_AFTER_COLLAPSE_MS) {
                            entry.expiresAtMs = now + MIN_AFTER_COLLAPSE_MS
                        }
                    }
                }
                if (pendingQueue.isNotEmpty()) {
                    scheduleQueueAdvance(now)
                }
            }
            scheduleNextExpiration()
        }
    }

    fun openNotification() {
        val state = _notificationState.value ?: return
        val intent = state.contentIntent
        val pkg = state.packageName
        scope.launch {
            _activeReplyTarget.value = null
            removePackageInternal(pkg)
            isExpanded = false
            activeDisplayedAtMs = 0L
            promoteNextOrRebuild()
        }
        if (intent != null) {
            runCatching { intent.send() }
        }
    }

    fun dismiss() {
        scope.launch {
            _activeReplyTarget.value = null
            val pkg = activePackage
            if (pkg != null) {
                removePackageInternal(pkg)
            } else {
                clearAllInternal()
            }
            isExpanded = false
            activeDisplayedAtMs = 0L
            promoteNextOrRebuild()
        }
    }

    fun showLocalTestAlert() {
        val appMeta = resolveAppMeta(appContext.packageName, null)
        val item = IslandNotificationItem(
            key = TEST_ALERT_KEY,
            packageName = appContext.packageName,
            appName = "GlassUI",
            title = "Dynamic Island Preview",
            text = "Liquid spring & size preview · Auto-clears in 5s",
            isOtp = false,
            isMessaging = true,
            appIcon = appMeta.appIcon,
        )
        scope.launch {
            enqueueOrPresentAlert(
                item = item,
                signature = ++testAlertCounter,
                now = SystemClock.elapsedRealtime(),
                isTestAlert = true,
            )
        }
    }

    fun clearSensitiveOnLock() {
        scope.launch {
            dismissJob?.cancel()
            dismissJob = null
            queueAdvanceJob?.cancel()
            queueAdvanceJob = null
            isExpanded = false
            _activeReplyTarget.value = null
            _drafts.value = emptyMap()

            pendingQueue.removeAll { it.item.isOtp }
            val hadOtpActive = _notificationState.value?.isOtp == true
            val iterator = groupedByPackage.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                entry.value.removeAll { it.item.isOtp }
                if (entry.value.isEmpty()) {
                    iterator.remove()
                }
            }
            if (hadOtpActive) {
                activeDisplayedAtMs = 0L
                promoteNextOrRebuild()
            } else {
                rebuildAndSchedule()
                if (pendingQueue.isNotEmpty()) {
                    scheduleQueueAdvance()
                }
            }
        }
    }

    fun stop() {
        dismissJob?.cancel()
        dismissJob = null
        queueAdvanceJob?.cancel()
        queueAdvanceJob = null
        isExpanded = false
        _activeReplyTarget.value = null
        _drafts.value = emptyMap()
        groupedByPackage.clear()
        pendingQueue.clear()
        activeDisplayedAtMs = 0L
        activePackage = null
        selectedKey = null
        _notificationState.value = null
        appMetaCache.evictAll()
        scope.cancel()
    }

    private fun enqueueOrPresentAlert(
        item: IslandNotificationItem,
        signature: Int,
        now: Long,
        isTestAlert: Boolean = false,
    ) {
        val queuedIdx = pendingQueue.indexOfFirst { it.item.key == item.key }
        if (queuedIdx >= 0) {
            if (pendingQueue[queuedIdx].signature == signature) return
            pendingQueue[queuedIdx] = PendingAlert(item = item, signature = signature, isTestAlert = isTestAlert)
            scheduleQueueAdvance(now)
            return
        }

        val existing = groupedByPackage[item.packageName]?.firstOrNull { it.item.key == item.key }
        if (existing != null && existing.signature == signature) {
            return
        }

        val currentActive = _notificationState.value
        val withinDwell = currentActive != null && (now - activeDisplayedAtMs) < MIN_DWELL_MS
        if (currentActive != null && (withinDwell || _activeReplyTarget.value != null)) {
            if (pendingQueue.size >= MAX_PENDING_ALERTS) {
                pendingQueue.removeFirst()
            }
            pendingQueue.addLast(PendingAlert(item = item, signature = signature, isTestAlert = isTestAlert))
            scheduleQueueAdvance(now)
            return
        }

        if (currentActive != null && pendingQueue.isNotEmpty()) {
            if (pendingQueue.size >= MAX_PENDING_ALERTS) {
                pendingQueue.removeFirst()
            }
            pendingQueue.addLast(PendingAlert(item = item, signature = signature, isTestAlert = isTestAlert))
            promoteNextPendingAlert(now)
            return
        }

        presentNotificationItem(
            item = item,
            signature = signature,
            now = now,
            isTestAlert = isTestAlert,
        )
    }

    private fun presentNotificationItem(
        item: IslandNotificationItem,
        signature: Int,
        now: Long,
        isTestAlert: Boolean = false,
    ) {
        val list = groupedByPackage.getOrPut(item.packageName) { mutableListOf() }
        list.removeAll { it.item.key == item.key }
        val durationMs = if (isTestAlert) TEST_ALERT_DURATION_MS else retentionTimeoutMs(item.isOtp)
        list.add(
            0,
            TrackedEntry(
                item = item,
                expiresAtMs = now + durationMs,
                signature = signature,
            ),
        )
        while (list.size > MAX_GROUP_SIZE) {
            val dropped = list.removeAt(list.lastIndex)
            dropDraftAndReplyIfMatching(dropped.item.key)
        }

        val wasDisplaying = _notificationState.value != null
        if (!wasDisplaying) {
            isExpanded = false
        }
        if (!wasDisplaying || !isExpanded) {
            alertEpoch++
        }
        alertSequenceId++
        activeDisplayedAtMs = now
        activePackage = item.packageName
        selectedKey = item.key
        rebuildAndSchedule(now)
    }

    private fun promoteNextPendingAlert(now: Long = SystemClock.elapsedRealtime()) {
        queueAdvanceJob?.cancel()
        queueAdvanceJob = null
        if (_activeReplyTarget.value != null) return
        val next = pendingQueue.removeFirstOrNull()
        if (next == null) {
            rebuildAndSchedule(now)
            return
        }
        presentNotificationItem(
            item = next.item,
            signature = next.signature,
            now = now,
            isTestAlert = next.isTestAlert,
        )
    }

    private fun promoteNextOrRebuild(now: Long = SystemClock.elapsedRealtime()) {
        if (pendingQueue.isNotEmpty() && _activeReplyTarget.value == null &&
            (_notificationState.value == null || (now - activeDisplayedAtMs) >= MIN_DWELL_MS)
        ) {
            promoteNextPendingAlert(now)
        } else {
            rebuildAndSchedule(now)
        }
    }

    private fun scheduleQueueAdvance(now: Long = SystemClock.elapsedRealtime()) {
        queueAdvanceJob?.cancel()
        queueAdvanceJob = null
        if (pendingQueue.isEmpty() || _activeReplyTarget.value != null) return

        val elapsed = (now - activeDisplayedAtMs).coerceAtLeast(0L)
        val waitMs = (MIN_DWELL_MS - elapsed).coerceAtLeast(0L)
        if (waitMs == 0L) {
            promoteNextPendingAlert(now)
            return
        }
        queueAdvanceJob = scope.launch {
            delay(waitMs)
            promoteNextPendingAlert(SystemClock.elapsedRealtime())
        }
    }

    private fun retentionTimeoutMs(isOtp: Boolean): Long = when {
        isOtp -> OTP_MAX_RETENTION_MS
        hasActiveMusic -> HOLD_WITH_MUSIC_MS
        else -> PEEK_NO_MUSIC_MS
    }

    private fun removePackageInternal(packageName: String) {
        val removed = groupedByPackage.remove(packageName)
        removed?.forEach { entry ->
            dropDraftAndReplyIfMatching(entry.item.key)
        }
        pendingQueue.removeAll { it.item.packageName == packageName }
        if (activePackage == packageName) {
            activePackage = groupedByPackage.keys.lastOrNull()
            selectedKey = activePackage?.let { groupedByPackage[it]?.firstOrNull()?.item?.key }
        }
    }

    private fun removeKeyInternal(key: String): Boolean {
        var found = pendingQueue.removeAll { it.item.key == key }
        val iterator = groupedByPackage.entries.iterator()
        while (iterator.hasNext()) {
            val (pkg, list) = iterator.next()
            if (list.removeAll { it.item.key == key }) {
                found = true
                dropDraftAndReplyIfMatching(key)
                if (list.isEmpty()) {
                    iterator.remove()
                    if (activePackage == pkg) {
                        activePackage = groupedByPackage.keys.lastOrNull()
                        selectedKey = activePackage?.let { groupedByPackage[it]?.firstOrNull()?.item?.key }
                    }
                } else if (activePackage == pkg && selectedKey == key) {
                    selectedKey = list.first().item.key
                }
                break
            }
        }
        return found
    }

    private fun dropDraftAndReplyIfMatching(key: String) {
        if (_activeReplyTarget.value?.notificationKey == key) {
            _activeReplyTarget.value = null
        }
        if (key in _drafts.value) {
            _drafts.value = _drafts.value - key
        }
    }

    private fun clearAllInternal() {
        groupedByPackage.clear()
        pendingQueue.clear()
        queueAdvanceJob?.cancel()
        queueAdvanceJob = null
        activeDisplayedAtMs = 0L
        _activeReplyTarget.value = null
        _drafts.value = emptyMap()
        activePackage = null
        selectedKey = null
    }

    private fun rebuildAndSchedule(now: Long = SystemClock.elapsedRealtime()) {
        val pkg = activePackage?.takeIf { groupedByPackage[it]?.isNotEmpty() == true }
            ?: groupedByPackage.keys.lastOrNull()
        activePackage = pkg
        val entries = pkg?.let { groupedByPackage[it] }
        if (entries.isNullOrEmpty()) {
            if (pendingQueue.isNotEmpty() && _activeReplyTarget.value == null) {
                promoteNextPendingAlert(now)
                return
            }
            selectedKey = null
            _notificationState.value = null
            dismissJob?.cancel()
            dismissJob = null
            return
        }

        val idx = entries.indexOfFirst { it.item.key == selectedKey }.takeIf { it >= 0 } ?: 0
        val current = entries[idx].item
        selectedKey = current.key
        _notificationState.value = IslandNotificationState(
            key = current.key,
            packageName = current.packageName,
            appName = current.appName,
            title = current.title,
            text = current.text,
            isOtp = current.isOtp,
            isMessaging = current.isMessaging,
            appIcon = current.appIcon,
            picture = current.picture,
            contentIntent = current.contentIntent,
            actions = current.actions,
            groupedItems = entries.map { it.item },
            selectedIndex = idx,
            groupCount = entries.size,
            alertEpoch = alertEpoch,
            alertSequenceId = alertSequenceId,
        )
        scheduleNextExpiration(now)
        scheduleQueueAdvance(now)
    }

    private fun scheduleNextExpiration(now: Long = SystemClock.elapsedRealtime()) {
        dismissJob?.cancel()
        dismissJob = null

        var nextExpiryMs = Long.MAX_VALUE
        groupedByPackage.values.forEach { list ->
            list.forEach { entry ->
                if (entry.item.isOtp || !isExpanded) {
                    if (entry.expiresAtMs < nextExpiryMs) {
                        nextExpiryMs = entry.expiresAtMs
                    }
                }
            }
        }
        if (nextExpiryMs == Long.MAX_VALUE) return

        val waitMs = (nextExpiryMs - now).coerceAtLeast(16L)
        dismissJob = scope.launch {
            delay(waitMs)
            purgeExpiredEntries()
        }
    }

    private fun purgeExpiredEntries() {
        val now = SystemClock.elapsedRealtime()
        var changed = false
        val iterator = groupedByPackage.entries.iterator()
        while (iterator.hasNext()) {
            val (_, list) = iterator.next()
            val itemIter = list.iterator()
            while (itemIter.hasNext()) {
                val entry = itemIter.next()
                val canExpire = entry.item.isOtp || !isExpanded
                if (canExpire && entry.expiresAtMs <= now) {
                    dropDraftAndReplyIfMatching(entry.item.key)
                    itemIter.remove()
                    changed = true
                }
            }
            if (list.isEmpty()) {
                iterator.remove()
            }
        }
        if (changed) {
            rebuildAndSchedule(now)
        } else {
            scheduleNextExpiration(now)
        }
    }

    private fun extractActions(notification: Notification): List<IslandNotificationAction> {
        val rawActions = notification.actions ?: return emptyList()
        val result = ArrayList<IslandNotificationAction>(MAX_ACTIONS)
        for (action in rawActions) {
            if (result.size >= MAX_ACTIONS) break
            val intent = action.actionIntent ?: continue
            val label = action.title?.toString()?.trim().orEmpty()
            if (label.isEmpty()) continue
            val remoteInput = action.remoteInputs?.firstOrNull { it.allowFreeFormInput }
                ?: action.remoteInputs?.firstOrNull()
            result.add(
                IslandNotificationAction(
                    title = label,
                    actionIntent = intent,
                    remoteInput = remoteInput,
                ),
            )
        }
        return result
    }

    private fun extractPictureBitmap(extras: Bundle?): ImageBitmap? {
        if (extras == null) return null
        val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_PICTURE)
        }
        if (rawBitmap != null) {
            return downscalePictureBitmap(rawBitmap)
        }
        val pictureIcon = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_PICTURE_ICON, Icon::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_PICTURE_ICON)
        } ?: return null

        return runCatching {
            val drawable = pictureIcon.loadDrawable(appContext) ?: return@runCatching null
            val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: MAX_PICTURE_PX
            val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: MAX_PICTURE_PX
            val maxSide = maxOf(intrinsicW, intrinsicH)
            val scale = if (maxSide > MAX_PICTURE_PX) MAX_PICTURE_PX.toFloat() / maxSide else 1f
            val width = (intrinsicW * scale).roundToInt().coerceIn(1, MAX_PICTURE_PX)
            val height = (intrinsicH * scale).roundToInt().coerceIn(1, MAX_PICTURE_PX)
            val bitmap = createBitmap(width, height)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }

    private fun downscalePictureBitmap(bitmap: Bitmap?): ImageBitmap? {
        if (bitmap == null || bitmap.isRecycled) return null
        return runCatching {
            val softBitmap = if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bitmap
            } ?: return@runCatching null

            val width = softBitmap.width
            val height = softBitmap.height
            if (width <= 0 || height <= 0) return@runCatching null

            val maxSide = maxOf(width, height)
            val scaled = if (maxSide <= MAX_PICTURE_PX) {
                softBitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                val scale = MAX_PICTURE_PX.toFloat() / maxSide.toFloat()
                val targetW = (width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (height * scale).roundToInt().coerceAtLeast(1)
                softBitmap.scale(targetW, targetH)
            }
            scaled?.asImageBitmap()
        }.getOrNull()
    }

    private fun computeSignature(
        title: String,
        text: String,
        isOtp: Boolean,
        actions: List<IslandNotificationAction>,
        hasPicture: Boolean,
    ): Int {
        var hash = 17
        hash = 31 * hash + title.hashCode()
        hash = 31 * hash + text.hashCode()
        hash = 31 * hash + if (isOtp) 1 else 0
        hash = 31 * hash + if (hasPicture) 1 else 0
        actions.forEach { hash = 31 * hash + it.title.hashCode() }
        return hash
    }

    private fun resolveAppMeta(pkg: String, notification: Notification?): CachedAppMeta {
        appMetaCache.get(pkg)?.let { cached ->
            if (cached.appIcon != null) return cached
        }
        val appName = appMetaCache.get(pkg)?.appName ?: runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
        val drawable = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
            ?: runCatching { notification?.smallIcon?.loadDrawable(appContext) }.getOrNull()
        val decoded = drawableToImageBitmap(drawable)
        val entry = CachedAppMeta(appName = appName, appIcon = decoded)
        appMetaCache.put(pkg, entry)
        return entry
    }

    private fun drawableToImageBitmap(drawable: Drawable?): ImageBitmap? {
        if (drawable == null) return null
        val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: MAX_ICON_PX
        val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: MAX_ICON_PX
        val maxSide = maxOf(intrinsicW, intrinsicH)
        val scale = if (maxSide > MAX_ICON_PX) MAX_ICON_PX.toFloat() / maxSide else 1f
        val width = (intrinsicW * scale).roundToInt().coerceIn(1, MAX_ICON_PX)
        val height = (intrinsicH * scale).roundToInt().coerceIn(1, MAX_ICON_PX)

        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }

    private fun detectOtp(title: String, text: String): Boolean {
        val combined = "$title $text"
        return OTP_DIGITS_REGEX.containsMatchIn(combined) ||
            SENSITIVE_KEYWORD_REGEX.containsMatchIn(combined) ||
            REDACTED_TEXT_REGEX.containsMatchIn(combined)
    }

    private companion object {
        const val PEEK_NO_MUSIC_MS = 10_000L
        const val TEST_ALERT_DURATION_MS = 5_000L
        const val TEST_ALERT_KEY = "glassui:local_preview"
        const val OTP_MAX_RETENTION_MS = 15_000L
        const val HOLD_WITH_MUSIC_MS = 120_000L
        const val MIN_AFTER_COLLAPSE_MS = 6_000L
        const val MIN_DWELL_MS = 1_600L
        const val MAX_PENDING_ALERTS = 3
        const val MAX_GROUP_SIZE = 5
        const val MAX_ACTIONS = 3
        const val MAX_ICON_PX = 64
        const val MAX_PICTURE_PX = 512
        const val MAX_CACHED_APPS = 16

        val SENSITIVE_KEYWORD_REGEX = Regex(
            pattern = "(?i)(?:^|[^a-z0-9])(otp|code|verification|verify|pin|passcode|password|cvv|upi|a/c|one[- ]?time|2fa|auth(?:entication)?|security)(?:$|[^a-z0-9])",
        )
        val REDACTED_TEXT_REGEX = Regex(
            pattern = "(?i)(sensitive notification|contents? hidden|redacted|hidden content)",
        )
        val OTP_DIGITS_REGEX = Regex("(?<!\\d)\\d{4,8}(?!\\d)")
    }
}

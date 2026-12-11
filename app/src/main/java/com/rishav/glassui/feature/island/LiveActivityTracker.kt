package com.rishav.glassui.feature.island

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.rishav.glassui.core.system.sendCallPendingIntent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class LiveActivityTracker(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val preferences = IslandPreferences.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _activities = MutableStateFlow<List<LiveActivityState>>(emptyList())
    val activities: StateFlow<List<LiveActivityState>> = _activities.asStateFlow()

    private val appMetaCache = LruCache<String, CachedAppMeta>(MAX_CACHED_APPS)
    private val activeByKey = LinkedHashMap<String, TrackedEntry>()
    private val dismissedConnectedCallKeys = HashSet<String>()

    private data class CachedAppMeta(
        val appName: String,
        val appIcon: ImageBitmap?,
    )

    private data class TrackedEntry(
        val state: LiveActivityState,
        val updatedAtMs: Long,
    )

    private data class RideBrand(
        val name: String,
        val accentHex: Long,
    )

    init {
        scope.launch {
            preferences.blockedPackages.collect { blocked ->
                if (activeByKey.keys.any { key -> activeByKey[key]?.state?.packageName in blocked }) {
                    activeByKey.entries.removeAll { it.value.state.packageName in blocked }
                    publishSorted()
                }
            }
        }
        scope.launch {
            preferences.config.collect { config ->
                val removed = activeByKey.entries.removeAll { (_, entry) ->
                    !isCategoryEnabled(entry.state, config)
                }
                if (removed) {
                    publishSorted()
                }
            }
        }
    }

    /**
     * Claims and parses supported live-activity notifications synchronously.
     * Returns true if claimed so NotificationTracker skips showing a duplicate banner.
     */
    fun onNotificationPosted(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName in preferences.blockedPackages.value) return false
        if (sbn.packageName == appContext.packageName) return false
        val notification = sbn.notification ?: return false
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return false
        val extras = notification.extras ?: return false
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return false

        val config = preferences.config.value
        val parsed = parseActivity(sbn = sbn, notification = notification, extras = extras, config = config)
            ?: return false

        scope.launch {
            if (parsed.packageName in preferences.blockedPackages.value) return@launch
            if (!isCategoryEnabled(parsed, preferences.config.value)) return@launch

            if (parsed is LiveActivityState.DownloadActivity) {
                val existing = activeByKey[parsed.key]?.state as? LiveActivityState.DownloadActivity
                if (existing != null &&
                    existing.title == parsed.title &&
                    existing.isIndeterminate == parsed.isIndeterminate &&
                    !parsed.isIndeterminate &&
                    existing.maxProgress > 0 &&
                    parsed.maxProgress > 0
                ) {
                    val prevPct = (existing.progress * 100) / existing.maxProgress
                    val nextPct = (parsed.progress * 100) / parsed.maxProgress
                    if (abs(nextPct - prevPct) < 1) {
                        return@launch
                    }
                }
            }

            activeByKey.remove(parsed.key)
            activeByKey[parsed.key] = TrackedEntry(
                state = parsed,
                updatedAtMs = SystemClock.elapsedRealtime(),
            )
            publishSorted()
        }
        return true
    }

    fun onNotificationRemoved(key: String) {
        scope.launch {
            dismissedConnectedCallKeys.remove(key)
            if (activeByKey.remove(key) != null) {
                publishSorted()
            }
        }
    }

    fun clearSensitiveOnLock() {
        scope.launch {
            val changed = activeByKey.entries.removeAll { (_, entry) ->
                when (val state = entry.state) {
                    is LiveActivityState.CallActivity -> true
                    is LiveActivityState.RideDeliveryActivity -> state.hasSensitiveCue
                    else -> false
                }
            }
            if (changed) {
                publishSorted()
            }
        }
    }

    fun answerCall(key: String, intent: PendingIntent?) {
        scope.launch {
            dismissedConnectedCallKeys.add(key)
            activeByKey.remove(key)
            publishSorted()
            if (intent != null) {
                sendCallPendingIntent(appContext, intent)
            }
        }
    }

    fun declineCall(key: String, intent: PendingIntent?) {
        scope.launch {
            dismissedConnectedCallKeys.add(key)
            activeByKey.remove(key)
            publishSorted()
            if (intent != null) {
                sendCallPendingIntent(appContext, intent)
            }
        }
    }

    fun toggleMute(key: String, intent: PendingIntent?) {
        if (intent != null) {
            sendCallPendingIntent(appContext, intent)
        } else {
            runCatching {
                val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                if (am != null) {
                    am.isMicrophoneMute = !am.isMicrophoneMute
                }
            }
        }
    }

    fun toggleSpeaker(key: String, intent: PendingIntent?) {
        if (intent != null) {
            sendCallPendingIntent(appContext, intent)
        } else {
            runCatching {
                val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
                if (am != null) {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = !am.isSpeakerphoneOn
                }
            }
        }
    }

    fun triggerAction(action: IslandNotificationAction) {
        sendCallPendingIntent(appContext, action.actionIntent)
    }

    fun triggerCallIntent(intent: PendingIntent) {
        sendCallPendingIntent(appContext, intent)
    }

    fun openActivity(activity: LiveActivityState) {
        val intent = activity.contentIntent ?: return
        sendCallPendingIntent(appContext, intent)
    }

    fun stop() {
        activeByKey.clear()
        dismissedConnectedCallKeys.clear()
        _activities.value = emptyList()
        appMetaCache.evictAll()
        scope.cancel()
    }

    private fun parseActivity(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        config: IslandConfig,
    ): LiveActivityState? {
        val pkg = sbn.packageName
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            .ifBlank { extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty() }
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val combined = "$title $text $subText"

        if (config.enableCalls && isCallNotification(sbn, notification, extras, combined)) {
            return parseCall(sbn, notification, extras, title, text)
        }

        if (config.enableTimers && isTimerNotification(sbn, notification, extras, combined)) {
            return parseTimer(sbn, notification, extras, title, text, subText)
        }

        val rideBrand = RIDE_DELIVERY_BRANDS[pkg]
        if (config.enableRidesDelivery && rideBrand != null && isRideDeliveryLive(sbn, notification, extras, combined)) {
            return parseRideDelivery(sbn, notification, extras, rideBrand, title, text, subText, combined)
        }

        if (config.enableNavigation && pkg == MAPS_PACKAGE && isNavigationLive(sbn, notification)) {
            return parseNavigation(sbn, notification, extras, title, text, subText)
        }

        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        if (config.enableDownloads &&
            sbn.isOngoing &&
            progressMax > 0 &&
            notification.category != Notification.CATEGORY_TRANSPORT &&
            rideBrand == null &&
            pkg != MAPS_PACKAGE
        ) {
            return parseDownload(sbn, notification, extras, title, text, subText, progressMax)
        }

        return null
    }

    private fun isCallNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        combined: String,
    ): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return true
        val template = extras.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        if (template.endsWith("CallStyle") ||
            extras.containsKey(Notification.EXTRA_CALL_PERSON) ||
            extras.containsKey(Notification.EXTRA_ANSWER_INTENT) ||
            extras.containsKey(Notification.EXTRA_HANG_UP_INTENT)
        ) {
            return true
        }
        val isOngoing = sbn.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!isOngoing) return false
        return sbn.packageName in CALL_PACKAGES && CALL_CUE_REGEX.containsMatchIn(combined)
    }

    private data class SemanticCallActions(
        val answerIntent: PendingIntent?,
        val declineIntent: PendingIntent?,
        val muteIntent: PendingIntent?,
        val speakerIntent: PendingIntent?,
        val answerLabel: String,
        val declineLabel: String,
    )

    private fun parseCall(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        title: String,
        text: String,
    ): LiveActivityState.CallActivity? {
        val key = sbn.key
        if (key in dismissedConnectedCallKeys) {
            return null
        }

        val showsOngoingChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        if (showsOngoingChronometer) {
            dismissedConnectedCallKeys.add(key)
            if (activeByKey.remove(key) != null) {
                publishSorted()
            }
            return null
        }

        val semantic = extractSemanticCallActions(notification, extras)
        val isIncoming = semantic.answerIntent != null

        // Check if an existing incoming call lost its answerIntent (user answered from system UI)
        val existingEntry = activeByKey[key]?.state as? LiveActivityState.CallActivity
        if (existingEntry != null && existingEntry.isIncoming && !isIncoming) {
            dismissedConnectedCallKeys.add(key)
            activeByKey.remove(key)
            publishSorted()
            return null
        }

        // Check if outgoing call transitioned out of pre-pickup state
        if (!isIncoming) {
            val combined = "$title $text".lowercase()
            val isDialing = combined.contains("dialing") ||
                combined.contains("calling") ||
                combined.contains("ringing") ||
                combined.contains("outgoing")
            val isDurationOnly = CALL_DURATION_ONLY_REGEX.matches(text.trim())
            if (!isDialing || isDurationOnly) {
                dismissedConnectedCallKeys.add(key)
                activeByKey.remove(key)
                publishSorted()
                return null
            }
        }

        val appMeta = resolveAppMeta(sbn.packageName, notification)
        val callerName = title.ifBlank { appMeta.appName }
        val statusText = if (isIncoming) "Incoming call" else "Calling..."

        return LiveActivityState.CallActivity(
            key = key,
            packageName = sbn.packageName,
            appName = appMeta.appName,
            callerName = callerName,
            statusText = statusText,
            isIncoming = isIncoming,
            appIcon = appMeta.appIcon,
            answerIntent = semantic.answerIntent,
            declineIntent = semantic.declineIntent,
            muteIntent = semantic.muteIntent,
            speakerIntent = semantic.speakerIntent,
            answerLabel = semantic.answerLabel,
            declineLabel = semantic.declineLabel,
            contentIntent = notification.contentIntent,
        )
    }

    private fun extractSemanticCallActions(
        notification: Notification,
        extras: Bundle,
    ): SemanticCallActions {
        var answerIntent = getParcelableCompat(extras, Notification.EXTRA_ANSWER_INTENT, PendingIntent::class.java)
        var declineIntent = getParcelableCompat(extras, Notification.EXTRA_DECLINE_INTENT, PendingIntent::class.java)
        val hangUpIntent = getParcelableCompat(extras, Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java)
        var muteIntent: PendingIntent? = null
        var speakerIntent: PendingIntent? = null
        var answerLabel = "Answer"
        var declineLabel = "Decline"

        if (declineIntent == null && hangUpIntent != null) {
            declineIntent = hangUpIntent
            declineLabel = "End"
        }

        val rawActions = notification.actions.orEmpty()
        for (action in rawActions) {
            val intent = action.actionIntent ?: continue
            val rawLabel = action.title?.toString()?.trim().orEmpty()
            val titleLower = rawLabel.lowercase()
            if (titleLower.isEmpty()) continue

            val isDecline = titleLower.contains("decline") ||
                titleLower.contains("reject") ||
                titleLower.contains("dismiss") ||
                titleLower.contains("end") ||
                titleLower.contains("hang") ||
                titleLower.contains("cut") ||
                titleLower.contains("ignore")

            val isAnswer = !isDecline && (
                titleLower.contains("answer") ||
                    titleLower.contains("accept") ||
                    titleLower.contains("pick") ||
                    titleLower.contains("receive")
                )

            val isMute = titleLower.contains("mute") || titleLower.contains("mic")
            val isSpeaker = titleLower.contains("speaker") || titleLower.contains("audio") || titleLower.contains("handsfree")

            when {
                isAnswer && answerIntent == null -> {
                    answerIntent = intent
                    answerLabel = rawLabel
                }
                isDecline && declineIntent == null -> {
                    declineIntent = intent
                    declineLabel = rawLabel
                }
                isMute && muteIntent == null -> {
                    muteIntent = intent
                }
                isSpeaker && speakerIntent == null -> {
                    speakerIntent = intent
                }
            }
        }

        return SemanticCallActions(
            answerIntent = answerIntent,
            declineIntent = declineIntent,
            muteIntent = muteIntent,
            speakerIntent = speakerIntent,
            answerLabel = answerLabel,
            declineLabel = declineLabel,
        )
    }

    private fun isTimerNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        combined: String,
    ): Boolean {
        val isClockApp = sbn.packageName in CLOCK_PACKAGES ||
            notification.category == Notification.CATEGORY_ALARM ||
            notification.category == "stopwatch"
        if (!isClockApp) return false
        val usesChrono = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        if (usesChrono || extras.containsKey(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)) return true
        return sbn.isOngoing && TIMER_ACTIVE_REGEX.containsMatchIn(combined)
    }

    private fun parseTimer(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        title: String,
        text: String,
        subText: String,
    ): LiveActivityState.TimerActivity {
        val usesChrono = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val hasCountDownExtra = extras.containsKey(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        val whenUtc = notification.`when`.takeIf { it > 0L } ?: sbn.postTime
        val nowUtc = System.currentTimeMillis()
        val isCountDown = if (hasCountDownExtra) {
            extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
        } else {
            whenUtc > nowUtc + 500L
        }
        val baseTimeMs = SystemClock.elapsedRealtime() + (whenUtc - nowUtc)
        val actions = extractActions(notification, maxCount = 3)
        val isPaused = !usesChrono ||
            TIMER_PAUSED_REGEX.containsMatchIn("$title $text $subText") ||
            actions.any { it.title.equals("Resume", ignoreCase = true) || it.title.equals("Start", ignoreCase = true) }

        val timeMatch = TIMER_CLOCK_REGEX.find("$title $text")?.value
        val pausedDisplayText = timeMatch ?: "Paused"
        val label = when {
            title.isNotBlank() && !TIMER_CLOCK_REGEX.matches(title) -> title
            subText.isNotBlank() -> subText
            isCountDown -> "Timer"
            else -> "Stopwatch"
        }

        return LiveActivityState.TimerActivity(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = resolveAppMeta(sbn.packageName, notification).appName,
            label = label,
            baseTimeMs = baseTimeMs,
            isCountDown = isCountDown,
            isPaused = isPaused,
            pausedDisplayText = pausedDisplayText,
            actions = actions,
            contentIntent = notification.contentIntent,
        )
    }

    private fun isRideDeliveryLive(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        combined: String,
    ): Boolean {
        if (sbn.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return true
        if (extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0) return true
        return RIDE_LIVE_CUE_REGEX.containsMatchIn(combined)
    }

    private fun parseRideDelivery(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        brand: RideBrand,
        title: String,
        text: String,
        subText: String,
        combined: String,
    ): LiveActivityState.RideDeliveryActivity {
        val progressVal = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val progress = if (progressMax > 0) {
            (progressVal.toFloat() / progressMax.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        val etaBadge = extractRideEtaBadge(combined)
        val resolvedTitle = title.ifBlank { brand.name }
        val subtitle = text.ifBlank { subText }
        val hasSensitiveCue = OTP_PIN_CUE_REGEX.containsMatchIn(combined)

        val appMeta = resolveAppMeta(sbn.packageName, notification)
        return LiveActivityState.RideDeliveryActivity(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = brand.name.ifBlank { appMeta.appName },
            brandName = brand.name,
            title = resolvedTitle,
            subtitle = subtitle,
            etaBadge = etaBadge,
            progress = progress,
            accentHex = brand.accentHex,
            appIcon = appMeta.appIcon,
            contentIntent = notification.contentIntent,
            hasSensitiveCue = hasSensitiveCue,
        )
    }

    private fun isNavigationLive(
        sbn: StatusBarNotification,
        notification: Notification,
    ): Boolean = sbn.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0

    private fun parseNavigation(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        title: String,
        text: String,
        subText: String,
    ): LiveActivityState.NavigationActivity {
        val turnIcon = extractTurnIcon(notification, extras)
        val appMeta = resolveAppMeta(sbn.packageName, notification)
        val maneuverText = title.ifBlank { "Navigation active" }
        val distanceText = text.ifBlank { subText }
        val etaText = if (subText.isNotBlank() && subText != distanceText) subText else ""

        return LiveActivityState.NavigationActivity(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appMeta.appName,
            maneuverText = maneuverText,
            distanceText = distanceText,
            etaText = etaText,
            appIcon = appMeta.appIcon,
            turnIcon = turnIcon,
            contentIntent = notification.contentIntent,
        )
    }

    private fun parseDownload(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        title: String,
        text: String,
        subText: String,
        progressMax: Int,
    ): LiveActivityState.DownloadActivity {
        val progressVal = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val isIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val appMeta = resolveAppMeta(sbn.packageName, notification)
        val resolvedTitle = title.ifBlank { "Downloading..." }
        val statusDetail = text.ifBlank { subText }

        return LiveActivityState.DownloadActivity(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appMeta.appName,
            title = resolvedTitle,
            progress = progressVal,
            maxProgress = progressMax,
            isIndeterminate = isIndeterminate,
            statusDetail = statusDetail,
            appIcon = appMeta.appIcon,
            contentIntent = notification.contentIntent,
        )
    }

    private fun extractTurnIcon(
        notification: Notification,
        extras: Bundle,
    ): ImageBitmap? {
        val largeIcon = getParcelableCompat(extras, Notification.EXTRA_LARGE_ICON, Icon::class.java)
        if (largeIcon != null) {
            val bmp = renderIconToBitmap(largeIcon)
            if (bmp != null) return bmp
        }
        val smallIcon = notification.smallIcon
        if (smallIcon != null) {
            val bmp = renderIconToBitmap(smallIcon)
            if (bmp != null) return bmp
        }
        return null
    }

    private fun extractActions(
        notification: Notification,
        maxCount: Int,
    ): List<IslandNotificationAction> {
        val rawActions = notification.actions.orEmpty()
        if (rawActions.isEmpty()) return emptyList()

        val result = ArrayList<IslandNotificationAction>()
        for (action in rawActions) {
            val intent = action.actionIntent ?: continue
            val label = action.title?.toString()?.trim().orEmpty()
            if (label.isBlank()) continue
            val remoteInput = action.remoteInputs?.firstOrNull()
            result.add(
                IslandNotificationAction(
                    title = label,
                    actionIntent = intent,
                    remoteInput = remoteInput,
                ),
            )
            if (result.size >= maxCount) break
        }
        return result
    }

    private fun extractRideEtaBadge(combined: String): String {
        val minMatch = RIDE_ETA_REGEX.find(combined)?.value
        if (!minMatch.isNullOrBlank()) return minMatch.uppercase()
        return "LIVE"
    }

    private fun resolveAppMeta(
        packageName: String,
        notification: Notification,
    ): CachedAppMeta {
        val cached = appMetaCache.get(packageName)
        if (cached != null) return cached

        var appName = runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    android.content.pm.PackageManager.ApplicationInfoFlags.of(0),
                )
            } else {
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrNull().orEmpty()

        if (appName.isBlank()) {
            appName = packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }

        val smallIconBmp = renderIconToBitmap(notification.smallIcon)
        val meta = CachedAppMeta(appName = appName, appIcon = smallIconBmp)
        appMetaCache.put(packageName, meta)
        return meta
    }

    private fun renderIconToBitmap(icon: Icon?): ImageBitmap? {
        if (icon == null) return null
        return runCatching {
            val drawable = icon.loadDrawable(appContext) ?: return null
            drawableToBitmap(drawable)
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable): ImageBitmap {
        val w = drawable.intrinsicWidth.coerceAtLeast(1)
        val h = drawable.intrinsicHeight.coerceAtLeast(1)
        val bitmap = createBitmap(w, h)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }

    private fun publishSorted() {
        val sorted = activeByKey.values
            .map { it.state }
            .sortedBy { it.priorityRank() }
        _activities.value = sorted
    }

    private fun isCategoryEnabled(
        activity: LiveActivityState,
        config: IslandConfig,
    ): Boolean = when (activity) {
        is LiveActivityState.CallActivity -> config.enableCalls
        is LiveActivityState.TimerActivity -> config.enableTimers
        is LiveActivityState.RideDeliveryActivity -> config.enableRidesDelivery
        is LiveActivityState.NavigationActivity -> config.enableNavigation
        is LiveActivityState.DownloadActivity -> config.enableDownloads
    }

    private fun <T : Parcelable> getParcelableCompat(
        bundle: Bundle,
        key: String,
        clazz: Class<T>,
    ): T? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelable(key, clazz)
        } else {
            @Suppress("DEPRECATION")
            bundle.getParcelable(key) as? T
        }
    }

    companion object {
        private const val MAX_CACHED_APPS = 32
        private const val MAPS_PACKAGE = "com.google.android.apps.maps"

        private val CALL_PACKAGES = setOf(
            "com.google.android.dialer",
            "com.android.dialer",
            "com.samsung.android.incallui",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.telegram.messenger",
            "org.telegram.messenger",
            "com.facebook.orca",
            "com.truecaller",
            "com.instagram.android",
            "com.skype.raider",
            "com.discord",
            "com.google.android.apps.tachyon",
            "com.viber.voip",
            "com.microsoft.teams",
        )

        private val CLOCK_PACKAGES = setOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.coloros.alarmclock",
            "com.miui.clock",
            "com.oneplus.deskclock",
        )

        private val RIDE_DELIVERY_BRANDS = mapOf(
            "com.ubercab" to RideBrand("Uber", 0xFF000000),
            "com.ubercab.eats" to RideBrand("Uber Eats", 0xFF06C167),
            "com.swiggy.consumer" to RideBrand("Swiggy", 0xFFFC8019),
            "com.application.zomato" to RideBrand("Zomato", 0xFFCB202D),
            "com.olacabs.customer" to RideBrand("Ola", 0xFF000000),
            "com.rapido.passenger" to RideBrand("Rapido", 0xFFF9C933),
            "com.door-dash" to RideBrand("DoorDash", 0xFFFF3008),
            "com.instacart.client" to RideBrand("Instacart", 0xFF008938),
            "com.grabtaxi.passenger" to RideBrand("Grab", 0xFF00B14F),
            "com.gojek.app" to RideBrand("Gojek", 0xFF00AA13),
            "com.cabify.rider" to RideBrand("Cabify", 0xFF7152D9),
            "com.bolt.delivery" to RideBrand("Bolt", 0xFF34D186),
            "ee.mtakso.client" to RideBrand("Bolt", 0xFF34D186),
        )

        private val CALL_CUE_REGEX = Regex(
            "incoming|call|dialing|calling|ringing|voice|voip|video call",
            RegexOption.IGNORE_CASE,
        )

        private val CALL_DURATION_ONLY_REGEX = Regex(
            "^\\d{1,2}:\\d{2}(?::\\d{2})?$"
        )

        private val TIMER_ACTIVE_REGEX = Regex(
            "timer|stopwatch|elapsed|remaining",
            RegexOption.IGNORE_CASE,
        )

        private val TIMER_PAUSED_REGEX = Regex(
            "paused|stopped|hold",
            RegexOption.IGNORE_CASE,
        )

        private val TIMER_CLOCK_REGEX = Regex(
            "\\d{1,2}:\\d{2}(?::\\d{2})?"
        )

        private val RIDE_LIVE_CUE_REGEX = Regex(
            "arriving|on the way|picked up|driver|order|delivery|eta|min|mins|near",
            RegexOption.IGNORE_CASE,
        )

        private val RIDE_ETA_REGEX = Regex(
            "\\b\\d{1,2}\\s*(?:min|mins|minute|minutes)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val OTP_PIN_CUE_REGEX = Regex(
            "pin|otp|code|lock",
            RegexOption.IGNORE_CASE,
        )
    }
}

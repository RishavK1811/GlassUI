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
        val secondaryAction: Notification.Action?,
        val answerLabel: String,
        val declineLabel: String,
    )

    private fun parseCall(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        title: String,
        text: String,
    ): LiveActivityState.CallActivity {
        val semantic = extractSemanticCallActions(notification, extras)
        val isIncoming = semantic.answerIntent != null
        val appMeta = resolveAppMeta(sbn.packageName, notification)
        val whenUtc = notification.`when`.takeIf { it > 0L } ?: sbn.postTime
        val baseTimeMs = SystemClock.elapsedRealtime() + (whenUtc - System.currentTimeMillis())
        val callerName = title.ifBlank { appMeta.appName }
        val statusText = when {
            isIncoming -> "Incoming"
            text.isNotBlank() && !CALL_DURATION_ONLY_REGEX.matches(text) -> text
            else -> "Ongoing"
        }

        return LiveActivityState.CallActivity(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appMeta.appName,
            callerName = callerName,
            statusText = statusText,
            isIncoming = isIncoming,
            baseTimeMs = baseTimeMs,
            isOngoingTimer = !isIncoming,
            appIcon = appMeta.appIcon,
            answerIntent = semantic.answerIntent,
            declineIntent = semantic.declineIntent,
            secondaryAction = semantic.secondaryAction,
            answerLabel = semantic.answerLabel,
            declineLabel = semantic.declineLabel,
            contentIntent = notification.contentIntent,
        )
    }

    private fun extractSemanticCallActions(
        notification: Notification,
        extras: Bundle,
    ): SemanticCallActions {
        // Priority 1: Android 12+ Notification.CallStyle intents (minSdk 31+ native extras)
        var answerIntent = getParcelableCompat(extras, Notification.EXTRA_ANSWER_INTENT, PendingIntent::class.java)
        var declineIntent = getParcelableCompat(extras, Notification.EXTRA_DECLINE_INTENT, PendingIntent::class.java)
        val hangUpIntent = getParcelableCompat(extras, Notification.EXTRA_HANG_UP_INTENT, PendingIntent::class.java)
        var answerLabel = "Answer"
        var declineLabel = "Decline"
        if (declineIntent == null && hangUpIntent != null) {
            declineIntent = hangUpIntent
            declineLabel = "End"
        }

        val showsOngoingChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val isOngoingCallStyle = hangUpIntent != null || showsOngoingChronometer

        // Priority 2: Semantic label scan over notification.actions (order-independent across OEMs/VoIP)
        var secondaryAction: Notification.Action? = null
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
                    titleLower.contains("receive") ||
                    titleLower.contains("join") ||
                    (!isOngoingCallStyle && titleLower.contains("video"))
                )

            when {
                isAnswer && answerIntent == null -> {
                    answerIntent = intent
                    answerLabel = rawLabel
                }
                isDecline && declineIntent == null -> {
                    declineIntent = intent
                    declineLabel = rawLabel
                }
                !isAnswer && !isDecline && secondaryAction == null -> {
                    secondaryAction = action
                }
            }
        }

        return SemanticCallActions(
            answerIntent = answerIntent,
            declineIntent = declineIntent,
            secondaryAction = secondaryAction,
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

    private fun extractRideEtaBadge(combined: String): String {
        val minMatch = ETA_MINUTES_REGEX.find(combined)
        if (minMatch != null) {
            val digits = minMatch.groupValues[1]
            return "$digits min"
        }
        if (ARRIVING_REGEX.containsMatchIn(combined)) return "Arriving"
        return "Live"
    }

    private fun isNavigationLive(
        sbn: StatusBarNotification,
        notification: Notification,
    ): Boolean = sbn.isOngoing || notification.category == Notification.CATEGORY_NAVIGATION

    private fun parseNavigation(
        sbn: StatusBarNotification,
        notification: Notification,
        extras: Bundle,
        title: String,
        text: String,
        subText: String,
    ): LiveActivityState.NavigationActivity {
        val combined = "$title $text $subText"
        val distanceText = NAV_DISTANCE_REGEX.find(combined)?.value?.trim()
            ?: title.takeIf { it.length <= 14 }.orEmpty().ifBlank { "Nav" }
        val etaText = NAV_ETA_REGEX.find(subText.ifBlank { text })?.value?.trim()
            ?: subText.ifBlank { "Navigating" }
        val maneuverText = when {
            text.isNotBlank() && text != distanceText -> text
            title.isNotBlank() && title != distanceText -> title
            else -> "Follow route"
        }

        val turnDrawable = runCatching {
            notification.getLargeIcon()?.loadDrawable(appContext)
                ?: notification.smallIcon?.loadDrawable(appContext)
        }.getOrNull()
        val turnIcon = drawableToImageBitmap(turnDrawable, maxPx = MAX_ICON_PX)
        val appMeta = resolveAppMeta(sbn.packageName, notification)

        return LiveActivityState.NavigationActivity(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appMeta.appName.ifBlank { "Maps" },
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
        val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0).coerceIn(0, progressMax)
        val isIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val pct = if (progressMax > 0) ((progress * 100f) / progressMax).roundToInt().coerceIn(0, 100) else 0
        val detail = subText.ifBlank { text }.ifBlank {
            if (isIndeterminate) "In progress" else "$pct%"
        }
        val appMeta = resolveAppMeta(sbn.packageName, notification)
        return LiveActivityState.DownloadActivity(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appMeta.appName,
            title = title.ifBlank { appMeta.appName },
            progress = progress,
            maxProgress = progressMax,
            isIndeterminate = isIndeterminate,
            statusDetail = detail,
            appIcon = appMeta.appIcon,
            contentIntent = notification.contentIntent,
        )
    }

    private fun extractActions(
        notification: Notification,
        maxCount: Int,
    ): List<IslandNotificationAction> {
        val raw = notification.actions ?: return emptyList()
        val result = ArrayList<IslandNotificationAction>(maxCount)
        for (action in raw) {
            if (result.size >= maxCount) break
            val intent = action.actionIntent ?: continue
            val label = action.title?.toString()?.trim().orEmpty()
            if (label.isEmpty()) continue
            result.add(IslandNotificationAction(title = label, actionIntent = intent))
        }
        return result
    }

    private fun isCategoryEnabled(state: LiveActivityState, config: IslandConfig): Boolean = when (state) {
        is LiveActivityState.CallActivity -> config.enableCalls
        is LiveActivityState.TimerActivity -> config.enableTimers
        is LiveActivityState.RideDeliveryActivity -> config.enableRidesDelivery
        is LiveActivityState.NavigationActivity -> config.enableNavigation
        is LiveActivityState.DownloadActivity -> config.enableDownloads
    }

    private fun publishSorted() {
        _activities.value = activeByKey.values
            .sortedWith(
                compareBy<TrackedEntry> { it.state.priorityRank() }
                    .thenByDescending { it.updatedAtMs },
            )
            .map { it.state }
    }

    private fun resolveAppMeta(pkg: String, notification: Notification): CachedAppMeta {
        appMetaCache.get(pkg)?.let { cached ->
            if (cached.appIcon != null) return cached
        }
        val appName = appMetaCache.get(pkg)?.appName ?: runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
        val drawable = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
            ?: runCatching { notification.smallIcon?.loadDrawable(appContext) }.getOrNull()
        val decoded = drawableToImageBitmap(drawable, maxPx = MAX_ICON_PX)
        val entry = CachedAppMeta(appName = appName, appIcon = decoded)
        appMetaCache.put(pkg, entry)
        return entry
    }

    private fun drawableToImageBitmap(drawable: Drawable?, maxPx: Int): ImageBitmap? {
        if (drawable == null) return null
        val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxPx
        val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxPx
        val maxSide = maxOf(intrinsicW, intrinsicH)
        val scale = if (maxSide > maxPx) maxPx.toFloat() / maxSide else 1f
        val width = (intrinsicW * scale).roundToInt().coerceIn(1, maxPx)
        val height = (intrinsicH * scale).roundToInt().coerceIn(1, maxPx)

        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }

    private fun <T : Parcelable> getParcelableCompat(
        bundle: Bundle,
        key: String,
        clazz: Class<T>,
    ): T? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        bundle.getParcelable(key, clazz)
    } else {
        @Suppress("DEPRECATION")
        bundle.getParcelable(key)
    }

    private companion object {
        const val MAX_ICON_PX = 64
        const val MAX_CACHED_APPS = 16
        const val MAPS_PACKAGE = "com.google.android.apps.maps"

        val CALL_PACKAGES = setOf(
            "com.google.android.dialer",
            "com.android.dialer",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.oneplus.dialer",
            "com.oplus.dialer",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "org.telegram.messenger.web",
            "com.google.android.apps.tachyon",
            "com.google.android.apps.meetings",
            "com.discord",
        )

        val CLOCK_PACKAGES = setOf(
            "com.google.android.deskclock",
            "com.sec.android.app.clockpackage",
            "com.android.deskclock",
            "com.coloros.alarmclock",
            "com.oneplus.deskclock",
            "com.huawei.deskclock",
        )

        val RIDE_DELIVERY_BRANDS = mapOf(
            "com.ubercab" to RideBrand("Uber", 0xFF30D158),
            "com.olacabs.customer" to RideBrand("Ola", 0xFFCDE700),
            "com.rapido.passenger" to RideBrand("Rapido", 0xFFF9C935),
            "in.swiggy.android" to RideBrand("Swiggy", 0xFFFF6E14),
            "com.application.zomato" to RideBrand("Zomato", 0xFFE23744),
            "com.grofers.customerapp" to RideBrand("Blinkit", 0xFFF8CB46),
            "com.zeptoconsumerapp" to RideBrand("Zepto", 0xFFA855F7),
            "com.bigbasket.mobileapp" to RideBrand("BigBasket", 0xFF84C225),
        )

        val CALL_CUE_REGEX = Regex("(?i)\\b(incoming|ongoing|calling|ringing|voice call|video call|call in progress)\\b")
        val CALL_DURATION_ONLY_REGEX = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$")

        val TIMER_ACTIVE_REGEX = Regex("(?i)\\b(timer|stopwatch|paused|remaining|elapsed)\\b")
        val TIMER_PAUSED_REGEX = Regex("(?i)\\bpaused\\b")
        val TIMER_CLOCK_REGEX = Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b")

        val RIDE_LIVE_CUE_REGEX = Regex("(?i)(\\b\\d+\\s*(?:min|mins|minute|minutes)\\b|\\b(arriving|on the way|picked up|out for delivery|driver|rider|reaching|away|otp|pin)\\b)")
        val ETA_MINUTES_REGEX = Regex("(?i)\\b(\\d{1,3})\\s*(?:min|mins|minute|minutes)\\b")
        val ARRIVING_REGEX = Regex("(?i)\\b(arriving|arrived|at doorstep|reached)\\b")
        val OTP_PIN_CUE_REGEX = Regex("(?i)(?:^|[^a-z0-9])(otp|pin|code|passcode)(?:$|[^a-z0-9])")

        val NAV_DISTANCE_REGEX = Regex("(?i)\\b\\d+(?:\\.\\d+)?\\s*(?:km|m|mi|ft|yd)\\b")
        val NAV_ETA_REGEX = Regex("(?i)\\b\\d+\\s*(?:hr|hrs|h|min|mins|m)\\b(?:\\s*\\d+\\s*min)?")
    }
}

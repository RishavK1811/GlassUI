package com.rishav.glassui.feature.island

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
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
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Immutable
data class IslandMediaState(
    val title: String,
    val artist: String,
    val albumArt: ImageBitmap?,
    val isPlaying: Boolean,
    val packageName: String,
    val accentColorArgb: Int = DEFAULT_ACCENT_COLOR_ARGB,
    val albumArtHash: Int = 0,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val lastUpdateTimeMs: Long = 0L,
    val playbackSpeed: Float = 1f,
) {
    companion object {
        const val DEFAULT_ACCENT_COLOR_ARGB = 0xFF30D158.toInt()
        val DEFAULT_ACCENT_COLOR = Color(DEFAULT_ACCENT_COLOR_ARGB)
    }
}

class MediaSessionTracker(
    context: Context,
    private val listenerComponent: ComponentName = ComponentName(
        context.applicationContext,
        IslandNotificationListener::class.java,
    ),
) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionManager = appContext.getSystemService(MediaSessionManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _mediaState = MutableStateFlow<IslandMediaState?>(null)
    val mediaState: StateFlow<IslandMediaState?> = _mediaState.asStateFlow()

    private var activeController: MediaController? = null
    private var fallbackController: MediaController? = null
    private var sessionsRegistered = false
    private var cachedArt: ImageBitmap? = null
    private var cachedAccentColorArgb: Int = IslandMediaState.DEFAULT_ACCENT_COLOR_ARGB
    private var cachedArtKey: ArtCacheKey? = null
    private var accentJob: Job? = null
    private var pauseHideJob: Job? = null
    private var isExpanded = false
    private var isSuspended = false
    private var isDeviceLocked = false
    private var hiddenPausedToken: MediaSession.Token? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        if (!isSuspended) {
            onSessionsChanged(controllers.orEmpty())
        }
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (isSuspended) return
            val controller = activeController
            val nextCode = state?.state
            if (controller != null &&
                (nextCode == PlaybackState.STATE_PLAYING ||
                    nextCode == PlaybackState.STATE_BUFFERING ||
                    nextCode == PlaybackState.STATE_PAUSED)
            ) {
                publishState(
                    controller = controller,
                    playbackState = state,
                    metadata = controller.metadata,
                )
            } else {
                refreshSessions(overrideToken = controller?.sessionToken, overrideState = state)
            }
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            if (isSuspended) return
            val controller = activeController ?: return
            updateArtAndAccent(metadata, controller.packageName)
            publishState(
                controller = controller,
                playbackState = controller.playbackState,
                metadata = metadata,
            )
        }

        override fun onSessionDestroyed() {
            if (isSuspended) return
            val destroyedToken = activeController?.sessionToken
            if (fallbackController?.sessionToken == destroyedToken) {
                fallbackController = null
            }
            clearActiveController()
            refreshSessions()
        }
    }

    fun start() {
        runOnMainThread {
            if (isSuspended) return@runOnMainThread
            registerAndRefreshOnMain()
        }
    }

    fun setDeviceLocked(locked: Boolean) {
        runOnMainThread {
            val unlockedNow = isDeviceLocked && !locked
            isDeviceLocked = locked
            if (unlockedNow && !isSuspended) {
                registerAndRefreshOnMain(forceRefresh = true)
            }
        }
    }

    fun setSuspended(suspended: Boolean) {
        runOnMainThread {
            if (isSuspended == suspended) return@runOnMainThread
            isSuspended = suspended
            if (suspended) {
                unregisterSessionsListener()
                clearActiveController()
            } else {
                registerAndRefreshOnMain(forceRefresh = true)
            }
        }
    }

    fun stop() {
        runOnMainThread {
            isSuspended = true
            isDeviceLocked = false
            unregisterSessionsListener()
            pauseHideJob?.cancel()
            pauseHideJob = null
            accentJob?.cancel()
            accentJob = null
            isExpanded = false
            hiddenPausedToken = null
            fallbackController = null
            clearActiveController()
            scope.cancel()
        }
    }

    fun setExpanded(expanded: Boolean) {
        runOnMainThread {
            val wasExpanded = isExpanded
            isExpanded = expanded
            if (isSuspended) return@runOnMainThread
            val controller = activeController ?: return@runOnMainThread
            if (expanded) {
                pauseHideJob?.cancel()
                pauseHideJob = null
                if (!wasExpanded) {
                    publishState(
                        controller = controller,
                        playbackState = controller.playbackState,
                        metadata = controller.metadata,
                    )
                }
            } else if (controller.playbackState?.state == PlaybackState.STATE_PAUSED &&
                _mediaState.value != null &&
                pauseHideJob?.isActive != true
            ) {
                schedulePauseHide(controller.sessionToken)
            }
        }
    }

    fun onMediaTokenPosted(token: MediaSession.Token) {
        runOnMainThread {
            if (fallbackController?.sessionToken != token) {
                fallbackController = runCatching { MediaController(appContext, token) }.getOrNull()
            }
            if (isSuspended) return@runOnMainThread
            refreshSessionsOnMain()
        }
    }

    fun refreshSessions(
        overrideToken: MediaSession.Token? = null,
        overrideState: PlaybackState? = null,
    ) {
        runOnMainThread {
            refreshSessionsOnMain(overrideToken = overrideToken, overrideState = overrideState)
        }
    }

    fun togglePlayPause() {
        val controller = activeController ?: return
        val controls = controller.transportControls
        if (isActivePlaying(controller.playbackState)) {
            controls.pause()
        } else {
            controls.play()
        }
    }

    fun skipNext() {
        activeController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    fun openPlayerApp() {
        val sessionActivity = activeController?.sessionActivity ?: return
        runCatching { sessionActivity.send() }
    }

    fun seekTo(positionMs: Long) {
        runOnMainThread {
            val controller = activeController ?: return@runOnMainThread
            val current = _mediaState.value ?: return@runOnMainThread
            val clamped = if (current.durationMs > 0L) {
                positionMs.coerceIn(0L, current.durationMs)
            } else {
                positionMs.coerceAtLeast(0L)
            }
            runCatching { controller.transportControls.seekTo(clamped) }
            _mediaState.value = current.copy(
                positionMs = clamped,
                lastUpdateTimeMs = SystemClock.elapsedRealtime(),
            )
        }
    }

    private fun registerAndRefreshOnMain(forceRefresh: Boolean = false) {
        if (!sessionsRegistered) {
            val registered = runCatching {
                sessionManager?.addOnActiveSessionsChangedListener(
                    sessionsListener,
                    listenerComponent,
                    mainHandler,
                )
            }.isSuccess
            sessionsRegistered = registered && sessionManager != null
        }
        refreshSessionsOnMain(forceRefresh = forceRefresh)
    }

    private fun unregisterSessionsListener() {
        if (sessionsRegistered) {
            runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
            sessionsRegistered = false
        }
    }

    private fun refreshSessionsOnMain(
        overrideToken: MediaSession.Token? = null,
        overrideState: PlaybackState? = null,
        forceRefresh: Boolean = false,
    ) {
        if (isSuspended) return
        val manager = sessionManager
        val systemControllers = if (manager != null) {
            runCatching { manager.getActiveSessions(listenerComponent) }.getOrNull()
        } else {
            null
        }

        val combined = buildList {
            systemControllers?.let(::addAll)
            val fb = fallbackController
            if (fb != null && none { it.sessionToken == fb.sessionToken }) {
                add(fb)
            }
        }

        if (systemControllers == null && fallbackController == null) {
            val existing = activeController
            if (existing != null) {
                updateArtAndAccent(existing.metadata, existing.packageName)
                publishState(
                    controller = existing,
                    playbackState = resolveState(existing, overrideToken, overrideState),
                    metadata = existing.metadata,
                    forceRefresh = forceRefresh,
                )
            } else {
                clearActiveController()
            }
            return
        }

        onSessionsChanged(
            controllers = combined,
            overrideToken = overrideToken,
            overrideState = overrideState,
            forceRefresh = forceRefresh,
        )
    }

    private fun onSessionsChanged(
        controllers: List<MediaController>,
        overrideToken: MediaSession.Token? = null,
        overrideState: PlaybackState? = null,
        forceRefresh: Boolean = false,
    ) {
        val audioControllers = controllers.filter { isDedicatedAudioPlayer(it.packageName) }
        val next = audioControllers.firstOrNull {
            resolveState(it, overrideToken, overrideState)?.state == PlaybackState.STATE_PLAYING
        } ?: audioControllers.firstOrNull {
            resolveState(it, overrideToken, overrideState)?.state == PlaybackState.STATE_BUFFERING
        } ?: audioControllers.firstOrNull {
            resolveState(it, overrideToken, overrideState)?.state == PlaybackState.STATE_PAUSED
        }

        if (next == null) {
            clearActiveController()
            return
        }

        if (activeController?.sessionToken != next.sessionToken) {
            activeController?.let { previous ->
                runCatching { previous.unregisterCallback(controllerCallback) }
            }
            activeController = next
            runCatching { next.registerCallback(controllerCallback, mainHandler) }
            cachedArtKey = null
        }
        updateArtAndAccent(next.metadata, next.packageName)

        publishState(
            controller = next,
            playbackState = resolveState(next, overrideToken, overrideState),
            metadata = next.metadata,
            forceRefresh = forceRefresh,
        )
    }

    private fun resolveState(
        controller: MediaController,
        overrideToken: MediaSession.Token?,
        overrideState: PlaybackState?,
    ): PlaybackState? = if (overrideToken != null && controller.sessionToken == overrideToken) {
        overrideState ?: controller.playbackState
    } else {
        controller.playbackState
    }

    private fun publishState(
        controller: MediaController,
        playbackState: PlaybackState?,
        metadata: MediaMetadata?,
        forceRefresh: Boolean = false,
    ) {
        val rawState = playbackState?.state
        if (rawState == null ||
            rawState == PlaybackState.STATE_STOPPED ||
            rawState == PlaybackState.STATE_NONE
        ) {
            pauseHideJob?.cancel()
            pauseHideJob = null
            if (hiddenPausedToken == controller.sessionToken) {
                hiddenPausedToken = null
            }
            if (rawState == PlaybackState.STATE_STOPPED &&
                fallbackController?.sessionToken == controller.sessionToken
            ) {
                fallbackController = null
            }
            _mediaState.value = null
            return
        }

        val playing = isActivePlaying(playbackState)
        if (playing) {
            pauseHideJob?.cancel()
            pauseHideJob = null
            hiddenPausedToken = null
        } else if (rawState == PlaybackState.STATE_PAUSED) {
            if (hiddenPausedToken == controller.sessionToken) {
                emitMediaState(null)
                return
            }
            if (!isExpanded && pauseHideJob?.isActive != true) {
                schedulePauseHide(controller.sessionToken)
            }
        } else {
            emitMediaState(null)
            return
        }
        val rawTitle = extractTitle(metadata)
        val artist = extractArtist(metadata)

        if (rawTitle.isBlank() && artist.isBlank() && cachedArt == null && !playing) {
            emitMediaState(null)
            return
        }

        val durationMs = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
            .coerceAtLeast(0L)
        val nextTitle = rawTitle.ifBlank { "Now Playing" }
        val nextArtHash = cachedArtKey?.artHash ?: 0

        val current = _mediaState.value
        val sameTrackAndPlayState = current != null &&
            current.title == nextTitle &&
            current.artist == artist &&
            current.packageName == controller.packageName &&
            current.isPlaying == playing &&
            current.durationMs == durationMs &&
            current.albumArtHash == nextArtHash &&
            current.accentColorArgb == cachedAccentColorArgb

        if (!forceRefresh && sameTrackAndPlayState && !isExpanded) {
            return
        }

        val positionMs = (playbackState?.position ?: 0L).coerceAtLeast(0L)
        val lastUpdateTimeMs = playbackState?.lastPositionUpdateTime?.takeIf { it > 0L }
            ?: SystemClock.elapsedRealtime()
        val playbackSpeed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1f

        val nextState = IslandMediaState(
            title = nextTitle,
            artist = artist,
            albumArt = cachedArt,
            isPlaying = playing,
            packageName = controller.packageName,
            accentColorArgb = cachedAccentColorArgb,
            albumArtHash = nextArtHash,
            durationMs = durationMs,
            positionMs = positionMs,
            lastUpdateTimeMs = lastUpdateTimeMs,
            playbackSpeed = playbackSpeed,
        )
        emitMediaState(nextState)
    }

    private fun emitMediaState(nextState: IslandMediaState?) {
        if (_mediaState.value != nextState) {
            _mediaState.value = nextState
        }
    }

    private fun schedulePauseHide(token: MediaSession.Token) {
        pauseHideJob?.cancel()
        pauseHideJob = scope.launch {
            delay(PAUSE_HIDE_DELAY_MS)
            if (!isExpanded && activeController?.sessionToken == token) {
                hiddenPausedToken = token
                _mediaState.value = null
            }
        }
    }

    private fun clearActiveController() {
        pauseHideJob?.cancel()
        pauseHideJob = null
        accentJob?.cancel()
        accentJob = null
        activeController?.let { previous ->
            runCatching { previous.unregisterCallback(controllerCallback) }
        }
        activeController = null
        cachedArt = null
        cachedArtKey = null
        cachedAccentColorArgb = IslandMediaState.DEFAULT_ACCENT_COLOR_ARGB
        _mediaState.value = null
    }

    private fun extractTitle(metadata: MediaMetadata?): String =
        metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""

    private fun extractArtist(metadata: MediaMetadata?): String =
        metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun extractAlbumArt(metadata: MediaMetadata?): Bitmap? {
        if (metadata == null) return null
        return metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    }

    private fun updateArtAndAccent(metadata: MediaMetadata?, packageName: String) {
        val artBitmap = extractAlbumArt(metadata)
        val nextKey = ArtCacheKey(
            packageName = packageName,
            title = extractTitle(metadata),
            artist = extractArtist(metadata),
            artHash = computeArtHash(metadata, artBitmap),
        )
        if (nextKey == cachedArtKey) return

        cachedArtKey = nextKey
        accentJob?.cancel()
        val scaled = downscaleAlbumArtBitmap(artBitmap)
        cachedArt = scaled?.asImageBitmap()
        cachedAccentColorArgb = IslandMediaState.DEFAULT_ACCENT_COLOR_ARGB
        if (scaled == null) return

        accentJob = scope.launch(Dispatchers.Default) {
            val extractedArgb = runCatching { extractVibrantAccent(scaled).toArgb() }
                .getOrDefault(IslandMediaState.DEFAULT_ACCENT_COLOR_ARGB)
            withContext(Dispatchers.Main.immediate) {
                if (cachedArtKey == nextKey && !isSuspended) {
                    cachedAccentColorArgb = extractedArgb
                    val current = _mediaState.value
                    if (current != null &&
                        current.packageName == nextKey.packageName &&
                        current.albumArtHash == nextKey.artHash
                    ) {
                        _mediaState.value = current.copy(accentColorArgb = extractedArgb)
                    }
                }
            }
        }
    }

    private fun computeArtHash(metadata: MediaMetadata?, bitmap: Bitmap?): Int {
        var hash = if (bitmap == null || bitmap.isRecycled) {
            0
        } else {
            var h = 17
            h = 31 * h + bitmap.width
            h = 31 * h + bitmap.height
            h = 31 * h + (bitmap.config?.ordinal ?: -1)
            h
        }
        val uri = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        if (uri != null) {
            hash = 31 * hash + uri.hashCode()
        }
        return hash
    }

    private fun downscaleAlbumArtBitmap(bitmap: Bitmap?): Bitmap? {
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
            if (maxSide <= MAX_ART_PX) {
                softBitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                val scale = MAX_ART_PX.toFloat() / maxSide.toFloat()
                val targetW = (width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (height * scale).roundToInt().coerceAtLeast(1)
                softBitmap.scale(targetW, targetH)
            }
        }.getOrNull()
    }

    private fun isActivePlaying(state: PlaybackState?): Boolean {
        val currentState = state?.state ?: return false
        return when (currentState) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING -> true
            else -> false
        }
    }

    private data class ArtCacheKey(
        val packageName: String,
        val title: String,
        val artist: String,
        val artHash: Int,
    )

    private companion object {
        const val MAX_ART_PX = 96
        const val PAUSE_HIDE_DELAY_MS = 5_000L

        val VIDEO_APP_PACKAGES = setOf(
            "com.google.android.youtube",
            "app.revanced.android.youtube",
            "com.vanced.android.youtube",
            "com.google.android.youtube.tv",
            "com.google.android.apps.youtube.kids",
            "com.mxtech.videoplayer.ad",
            "com.mxtech.videoplayer.pro",
            "org.videolan.vlc",
            "com.bsplayer.bspandroid.free",
            "com.kmplayer",
            "video.player.videoplayer",
            "in.krosbits.musicolet.video",
            "com.miui.videoplayer",
            "com.samsung.android.video",
            "com.sec.android.app.videoplayer",
            "com.coloros.video",
            "com.oneplus.gallery",
            "com.google.android.apps.photos",
            "com.netflix.mediaclient",
            "com.amazon.avod.thirdpartyclient",
            "in.startv.hotstar",
            "com.jio.media.ondemand",
            "com.jiocinema.tv",
            "com.sonyliv",
            "com.graymatrix.did",
            "com.mxtech.videoplayer",
            "tv.twitch.android.app",
            "com.crunchyroll.crunchyroid",
            "com.instagram.android",
            "com.facebook.katana",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.android.chrome",
            "org.mozilla.firefox",
            "com.brave.browser",
            "com.opera.browser",
            "com.microsoft.emmx",
            "com.sec.android.app.sbrowser",
        )

        val KNOWN_AUDIO_PACKAGES = setOf(
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "app.revanced.android.apps.youtube.music",
            "com.apple.android.music",
            "com.jio.media.jiobeats",
            "com.bsbportal.music",
            "com.gaana",
            "com.amazon.mp3",
            "com.sec.android.app.music",
            "com.miui.player",
            "com.maxmpz.audioplayer",
            "in.krosbits.musicolet",
            "com.piyush.music",
            "code.name.monkey.retromusic",
            "com.shaiban.audioplayer.mplayer",
            "com.foobar2000.foobar2000",
            "com.audible.application",
            "au.com.shiftyjelly.pocketcasts",
            "com.soundcloud.android",
        )

        val VIDEO_KEYWORDS = listOf("video", "player.video", "gallery", "browser", "cinema")
    }

    private fun isDedicatedAudioPlayer(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val pkg = packageName.lowercase()

        if (pkg in KNOWN_AUDIO_PACKAGES) return true
        if (pkg in VIDEO_APP_PACKAGES) return false
        if (VIDEO_KEYWORDS.any { keyword -> keyword in pkg }) return false

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val isAudioCategory = runCatching {
                val appInfo = appContext.packageManager.getApplicationInfo(packageName, 0)
                appInfo.category == android.content.pm.ApplicationInfo.CATEGORY_AUDIO
            }.getOrDefault(false)
            if (isAudioCategory) return true
        }

        return false
    }
}

package com.rishav.glassui.feature.widgets

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

@Immutable
data class WidgetConfig(
    val photoPaths: List<String> = emptyList(),
    val activePhotoIndex: Int = 0,
    val photoFrameShape: String = SHAPE_ROUNDED,
    val photoFilterMode: String = FILTER_NOTHING_BW,
    val photoShowFrame: Boolean = true,
    val photoShowDots: Boolean = true,
    val photoTapAction: String = TAP_CYCLE,
    val clockUse24Hour: Boolean = false,
    val showRedAccent: Boolean = true,
) {
    val activePhotoPath: String?
        get() = if (photoPaths.isEmpty()) {
            null
        } else {
            photoPaths[activePhotoIndex.coerceIn(0, photoPaths.lastIndex)]
        }

    companion object {
        const val SHAPE_ROUNDED = "Rounded"
        const val SHAPE_CIRCLE = "Circle"
        const val SHAPE_SQUIRCLE = "Squircle"
        val PHOTO_SHAPE_OPTIONS = listOf(SHAPE_ROUNDED, SHAPE_CIRCLE, SHAPE_SQUIRCLE)

        const val FILTER_ORIGINAL = "Original"
        const val FILTER_NOTHING_BW = "Nothing B&W"
        const val FILTER_DOT_BW = "Dot B&W"
        val PHOTO_FILTER_OPTIONS = listOf(FILTER_ORIGINAL, FILTER_NOTHING_BW, FILTER_DOT_BW)

        const val TAP_CYCLE = "Cycle"
        const val TAP_HUB = "Hub"
        val PHOTO_TAP_OPTIONS = listOf(TAP_CYCLE, TAP_HUB)

        const val MAX_PHOTOS = 5
    }
}

@Immutable
data class LockWidgetConfig(
    val enabled: Boolean = false,
    val slotBattery: Boolean = true,
    val slotDate: Boolean = true,
    val slotPhoto: Boolean = true,
    val slotDayProgress: Boolean = false,
    val surfaceStyle: String = STYLE_GLASS,
    val yOffsetPercent: Float = 0.32f,
    val widgetScale: Float = 1.0f,
    val showRedAccent: Boolean = true,
    val interactivePhotoTap: Boolean = false,
    val photoPaths: List<String> = emptyList(),
    val photoIndex: Int = 0,
    val photoFilterMode: String = WidgetConfig.FILTER_NOTHING_BW,
) {
    val hasAnyActiveSlot: Boolean
        get() = slotBattery || slotDate || slotPhoto || slotDayProgress

    val activePhotoPath: String?
        get() = if (photoPaths.isEmpty()) {
            null
        } else {
            photoPaths[photoIndex.coerceIn(0, photoPaths.lastIndex)]
        }

    companion object {
        const val STYLE_GLASS = "Glass"
        const val STYLE_AMOLED = "AMOLED"
        const val STYLE_OUTLINE = "Outline"
        val SURFACE_STYLE_OPTIONS = listOf(STYLE_GLASS, STYLE_AMOLED, STYLE_OUTLINE)

        const val MIN_Y_OFFSET_PERCENT = 0.15f
        const val MAX_Y_OFFSET_PERCENT = 0.65f
        const val MIN_WIDGET_SCALE = 0.80f
        const val MAX_WIDGET_SCALE = 1.20f
    }
}

class WidgetPrefs private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val photosDir = File(appContext.filesDir, PHOTOS_DIR_NAME)
    private val lockPhotosDir = File(appContext.filesDir, LOCK_PHOTOS_DIR_NAME)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<WidgetConfig> = _config.asStateFlow()

    private val _lockConfig = MutableStateFlow(readLockConfig())
    val lockConfig: StateFlow<LockWidgetConfig> = _lockConfig.asStateFlow()

    @Synchronized
    fun update(
        photoFrameShape: String = _config.value.photoFrameShape,
        photoFilterMode: String = _config.value.photoFilterMode,
        photoShowFrame: Boolean = _config.value.photoShowFrame,
        photoShowDots: Boolean = _config.value.photoShowDots,
        photoTapAction: String = _config.value.photoTapAction,
        clockUse24Hour: Boolean = _config.value.clockUse24Hour,
        showRedAccent: Boolean = _config.value.showRedAccent,
    ) {
        val nextShape = photoFrameShape.takeIf { it in WidgetConfig.PHOTO_SHAPE_OPTIONS }
            ?: WidgetConfig.SHAPE_ROUNDED
        val nextFilter = photoFilterMode.takeIf { it in WidgetConfig.PHOTO_FILTER_OPTIONS }
            ?: WidgetConfig.FILTER_NOTHING_BW
        val nextTap = photoTapAction.takeIf { it in WidgetConfig.PHOTO_TAP_OPTIONS }
            ?: WidgetConfig.TAP_CYCLE
        val next = _config.value.copy(
            photoFrameShape = nextShape,
            photoFilterMode = nextFilter,
            photoShowFrame = photoShowFrame,
            photoShowDots = photoShowDots,
            photoTapAction = nextTap,
            clockUse24Hour = clockUse24Hour,
            showRedAccent = showRedAccent,
        )
        persistConfig(next)
        _config.value = next
    }

    @Synchronized
    fun setPhotoPaths(paths: List<String>, activeIndex: Int = 0) {
        val valid = paths.filter { File(it).exists() }.take(WidgetConfig.MAX_PHOTOS)
        val safeIdx = if (valid.isEmpty()) 0 else activeIndex.coerceIn(0, valid.lastIndex)
        val next = _config.value.copy(
            photoPaths = valid,
            activePhotoIndex = safeIdx,
        )
        persistConfig(next)
        _config.value = next
    }

    fun cycleNextPhoto(): Int = cyclePhoto(delta = 1)

    fun cyclePrevPhoto(): Int = cyclePhoto(delta = -1)

    @Synchronized
    private fun cyclePhoto(delta: Int): Int {
        val current = _config.value
        val existing = current.photoPaths.filter { File(it).exists() }
        if (existing.isEmpty()) {
            if (current.photoPaths.isNotEmpty() || current.activePhotoIndex != 0) {
                val cleared = current.copy(photoPaths = emptyList(), activePhotoIndex = 0)
                persistConfig(cleared)
                _config.value = cleared
            }
            return 0
        }
        val size = existing.size
        val nextIdx = ((current.activePhotoIndex + delta) % size + size) % size
        val next = current.copy(photoPaths = existing, activePhotoIndex = nextIdx)
        persistConfig(next)
        _config.value = next
        return nextIdx
    }

    fun clearPhotos() {
        deleteAllFilesIn(photosDir)
        setPhotoPaths(emptyList(), activeIndex = 0)
    }

    fun importPhotosFromUris(uris: List<Uri>): List<String> =
        importPhotosToDirectory(uris, photosDir, MAX_PHOTO_EDGE_PX)

    @Synchronized
    fun updateLock(
        enabled: Boolean = _lockConfig.value.enabled,
        slotBattery: Boolean = _lockConfig.value.slotBattery,
        slotDate: Boolean = _lockConfig.value.slotDate,
        slotPhoto: Boolean = _lockConfig.value.slotPhoto,
        slotDayProgress: Boolean = _lockConfig.value.slotDayProgress,
        surfaceStyle: String = _lockConfig.value.surfaceStyle,
        yOffsetPercent: Float = _lockConfig.value.yOffsetPercent,
        widgetScale: Float = _lockConfig.value.widgetScale,
        showRedAccent: Boolean = _lockConfig.value.showRedAccent,
        interactivePhotoTap: Boolean = _lockConfig.value.interactivePhotoTap,
        photoFilterMode: String = _lockConfig.value.photoFilterMode,
    ) {
        val nextStyle = surfaceStyle.takeIf { it in LockWidgetConfig.SURFACE_STYLE_OPTIONS }
            ?: LockWidgetConfig.STYLE_GLASS
        val nextFilter = photoFilterMode.takeIf { it in WidgetConfig.PHOTO_FILTER_OPTIONS }
            ?: WidgetConfig.FILTER_NOTHING_BW
        val next = _lockConfig.value.copy(
            enabled = enabled,
            slotBattery = slotBattery,
            slotDate = slotDate,
            slotPhoto = slotPhoto,
            slotDayProgress = slotDayProgress,
            surfaceStyle = nextStyle,
            yOffsetPercent = yOffsetPercent.coerceIn(
                LockWidgetConfig.MIN_Y_OFFSET_PERCENT,
                LockWidgetConfig.MAX_Y_OFFSET_PERCENT,
            ),
            widgetScale = widgetScale.coerceIn(
                LockWidgetConfig.MIN_WIDGET_SCALE,
                LockWidgetConfig.MAX_WIDGET_SCALE,
            ),
            showRedAccent = showRedAccent,
            interactivePhotoTap = interactivePhotoTap,
            photoFilterMode = nextFilter,
        )
        persistLockConfig(next)
        _lockConfig.value = next
        notifyLockWidgetsUpdated()
    }

    @Synchronized
    fun setLockPhotoPaths(paths: List<String>, activeIndex: Int = 0) {
        val valid = paths.filter { File(it).exists() }.take(WidgetConfig.MAX_PHOTOS)
        val safeIdx = if (valid.isEmpty()) 0 else activeIndex.coerceIn(0, valid.lastIndex)
        val next = _lockConfig.value.copy(
            photoPaths = valid,
            photoIndex = safeIdx,
        )
        persistLockConfig(next)
        _lockConfig.value = next
        notifyLockWidgetsUpdated()
    }

    @Synchronized
    fun cycleNextLockPhoto(): Int {
        val current = _lockConfig.value
        val existing = current.photoPaths.filter { File(it).exists() }
        if (existing.isEmpty()) {
            if (current.photoPaths.isNotEmpty() || current.photoIndex != 0) {
                val cleared = current.copy(photoPaths = emptyList(), photoIndex = 0)
                persistLockConfig(cleared)
                _lockConfig.value = cleared
                notifyLockWidgetsUpdated()
            }
            return 0
        }
        val nextIdx = (current.photoIndex + 1) % existing.size
        val next = current.copy(photoPaths = existing, photoIndex = nextIdx)
        persistLockConfig(next)
        _lockConfig.value = next
        notifyLockWidgetsUpdated()
        return nextIdx
    }

    fun clearLockPhotos() {
        deleteAllFilesIn(lockPhotosDir)
        setLockPhotoPaths(emptyList(), activeIndex = 0)
    }

    fun importLockPhotosFromUris(uris: List<Uri>): List<String> =
        importPhotosToDirectory(uris, lockPhotosDir, MAX_LOCK_PHOTO_EDGE_PX)

    private fun importPhotosToDirectory(
        uris: List<Uri>,
        targetDir: File,
        maxEdgePx: Int,
    ): List<String> {
        if (uris.isEmpty()) return emptyList()
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        val stamp = System.currentTimeMillis()
        val imported = ArrayList<String>(WidgetConfig.MAX_PHOTOS)

        uris.take(WidgetConfig.MAX_PHOTOS).forEachIndexed { idx, uri ->
            val decoded = decodeOrientedDownscaledBitmap(uri, maxEdgePx) ?: return@forEachIndexed
            val outFile = File(targetDir, "photo_${stamp}_$idx.webp")
            val written = runCatching {
                FileOutputStream(outFile).use { stream ->
                    decoded.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, stream)
                }
            }.getOrDefault(false)
            decoded.recycle()
            if (written && outFile.exists()) {
                imported.add(outFile.absolutePath)
            } else {
                outFile.delete()
            }
        }

        if (imported.isNotEmpty()) {
            val keepSet = imported.toHashSet()
            targetDir.listFiles()?.forEach { file ->
                if (file.absolutePath !in keepSet) {
                    file.delete()
                }
            }
        }
        return imported
    }

    private fun decodeOrientedDownscaledBitmap(uri: Uri, maxEdgePx: Int): Bitmap? = runCatching {
        val resolver = appContext.contentResolver
        val exifOrientation = resolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return@runCatching null

        var sampleSize = 1
        while (maxOf(srcW / (sampleSize * 2), srcH / (sampleSize * 2)) >= maxEdgePx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null

        val matrix = Matrix()
        var needsTransform = false
        when (exifOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> {
                matrix.postRotate(90f)
                needsTransform = true
            }
            ExifInterface.ORIENTATION_ROTATE_180 -> {
                matrix.postRotate(180f)
                needsTransform = true
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> {
                matrix.postRotate(270f)
                needsTransform = true
            }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                matrix.postScale(-1f, 1f)
                needsTransform = true
            }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.postScale(1f, -1f)
                needsTransform = true
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
                needsTransform = true
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
                needsTransform = true
            }
        }

        val orientedMaxSide = maxOf(raw.width, raw.height)
        if (orientedMaxSide > maxEdgePx) {
            val scale = maxEdgePx.toFloat() / orientedMaxSide.toFloat()
            matrix.postScale(scale, scale)
            needsTransform = true
        }

        if (!needsTransform) return@runCatching raw
        val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (transformed !== raw) {
            raw.recycle()
        }
        transformed
    }.getOrNull()

    private fun deleteAllFilesIn(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun notifyLockWidgetsUpdated() {
        runCatching {
            appContext.sendBroadcast(
                Intent(ACTION_LOCK_WIDGETS_UPDATED).setPackage(appContext.packageName),
            )
        }
    }

    private fun persistConfig(config: WidgetConfig) {
        prefs.edit {
            putString(KEY_PHOTO_PATHS, config.photoPaths.joinToString(PATH_SEPARATOR))
            putInt(KEY_ACTIVE_PHOTO_INDEX, config.activePhotoIndex)
            putString(KEY_PHOTO_FRAME_SHAPE, config.photoFrameShape)
            putString(KEY_PHOTO_FILTER_MODE, config.photoFilterMode)
            putBoolean(KEY_PHOTO_SHOW_FRAME, config.photoShowFrame)
            putBoolean(KEY_PHOTO_SHOW_DOTS, config.photoShowDots)
            putString(KEY_PHOTO_TAP_ACTION, config.photoTapAction)
            putBoolean(KEY_CLOCK_USE_24H, config.clockUse24Hour)
            putBoolean(KEY_SHOW_RED_ACCENT, config.showRedAccent)
        }
    }

    private fun readConfig(): WidgetConfig {
        val rawPaths = prefs.getString(KEY_PHOTO_PATHS, "").orEmpty()
        val paths = if (rawPaths.isBlank()) {
            emptyList()
        } else {
            rawPaths.split(PATH_SEPARATOR).filter { it.isNotBlank() && File(it).exists() }
        }
        val rawIdx = prefs.getInt(KEY_ACTIVE_PHOTO_INDEX, 0)
        val safeIdx = if (paths.isEmpty()) 0 else rawIdx.coerceIn(0, paths.lastIndex)
        val shape = prefs.getString(KEY_PHOTO_FRAME_SHAPE, WidgetConfig.SHAPE_ROUNDED)
            ?.takeIf { it in WidgetConfig.PHOTO_SHAPE_OPTIONS }
            ?: WidgetConfig.SHAPE_ROUNDED
        val filter = prefs.getString(KEY_PHOTO_FILTER_MODE, WidgetConfig.FILTER_NOTHING_BW)
            ?.takeIf { it in WidgetConfig.PHOTO_FILTER_OPTIONS }
            ?: WidgetConfig.FILTER_NOTHING_BW
        val tapAction = prefs.getString(KEY_PHOTO_TAP_ACTION, WidgetConfig.TAP_CYCLE)
            ?.takeIf { it in WidgetConfig.PHOTO_TAP_OPTIONS }
            ?: WidgetConfig.TAP_CYCLE
        return WidgetConfig(
            photoPaths = paths,
            activePhotoIndex = safeIdx,
            photoFrameShape = shape,
            photoFilterMode = filter,
            photoShowFrame = prefs.getBoolean(KEY_PHOTO_SHOW_FRAME, true),
            photoShowDots = prefs.getBoolean(KEY_PHOTO_SHOW_DOTS, true),
            photoTapAction = tapAction,
            clockUse24Hour = prefs.getBoolean(KEY_CLOCK_USE_24H, false),
            showRedAccent = prefs.getBoolean(KEY_SHOW_RED_ACCENT, true),
        )
    }

    private fun persistLockConfig(config: LockWidgetConfig) {
        prefs.edit {
            putBoolean(KEY_LOCK_WIDGETS_ENABLED, config.enabled)
            putBoolean(KEY_LOCK_SLOT_BATTERY, config.slotBattery)
            putBoolean(KEY_LOCK_SLOT_DATE, config.slotDate)
            putBoolean(KEY_LOCK_SLOT_PHOTO, config.slotPhoto)
            putBoolean(KEY_LOCK_SLOT_DAY_PROGRESS, config.slotDayProgress)
            putString(KEY_LOCK_SURFACE_STYLE, config.surfaceStyle)
            putFloat(KEY_LOCK_Y_OFFSET_PERCENT, config.yOffsetPercent)
            putFloat(KEY_LOCK_WIDGET_SCALE, config.widgetScale)
            putBoolean(KEY_LOCK_SHOW_RED_ACCENT, config.showRedAccent)
            putBoolean(KEY_LOCK_INTERACTIVE_PHOTO_TAP, config.interactivePhotoTap)
            putString(KEY_LOCK_PHOTO_PATHS, config.photoPaths.joinToString(PATH_SEPARATOR))
            putInt(KEY_LOCK_PHOTO_INDEX, config.photoIndex)
            putString(KEY_LOCK_PHOTO_FILTER_MODE, config.photoFilterMode)
        }
    }

    private fun readLockConfig(): LockWidgetConfig {
        val rawPaths = prefs.getString(KEY_LOCK_PHOTO_PATHS, "").orEmpty()
        val paths = if (rawPaths.isBlank()) {
            emptyList()
        } else {
            rawPaths.split(PATH_SEPARATOR).filter { it.isNotBlank() && File(it).exists() }
        }
        val rawIdx = prefs.getInt(KEY_LOCK_PHOTO_INDEX, 0)
        val safeIdx = if (paths.isEmpty()) 0 else rawIdx.coerceIn(0, paths.lastIndex)
        val style = prefs.getString(KEY_LOCK_SURFACE_STYLE, LockWidgetConfig.STYLE_GLASS)
            ?.takeIf { it in LockWidgetConfig.SURFACE_STYLE_OPTIONS }
            ?: LockWidgetConfig.STYLE_GLASS
        val filter = prefs.getString(KEY_LOCK_PHOTO_FILTER_MODE, WidgetConfig.FILTER_NOTHING_BW)
            ?.takeIf { it in WidgetConfig.PHOTO_FILTER_OPTIONS }
            ?: WidgetConfig.FILTER_NOTHING_BW
        return LockWidgetConfig(
            enabled = prefs.getBoolean(KEY_LOCK_WIDGETS_ENABLED, false),
            slotBattery = prefs.getBoolean(KEY_LOCK_SLOT_BATTERY, true),
            slotDate = prefs.getBoolean(KEY_LOCK_SLOT_DATE, true),
            slotPhoto = prefs.getBoolean(KEY_LOCK_SLOT_PHOTO, true),
            slotDayProgress = prefs.getBoolean(KEY_LOCK_SLOT_DAY_PROGRESS, false),
            surfaceStyle = style,
            yOffsetPercent = prefs.getFloat(KEY_LOCK_Y_OFFSET_PERCENT, 0.32f).coerceIn(
                LockWidgetConfig.MIN_Y_OFFSET_PERCENT,
                LockWidgetConfig.MAX_Y_OFFSET_PERCENT,
            ),
            widgetScale = prefs.getFloat(KEY_LOCK_WIDGET_SCALE, 1.0f).coerceIn(
                LockWidgetConfig.MIN_WIDGET_SCALE,
                LockWidgetConfig.MAX_WIDGET_SCALE,
            ),
            showRedAccent = prefs.getBoolean(KEY_LOCK_SHOW_RED_ACCENT, true),
            interactivePhotoTap = prefs.getBoolean(KEY_LOCK_INTERACTIVE_PHOTO_TAP, false),
            photoPaths = paths,
            photoIndex = safeIdx,
            photoFilterMode = filter,
        )
    }

    companion object {
        const val ACTION_LOCK_WIDGETS_UPDATED = "com.rishav.glassui.widgets.ACTION_LOCK_WIDGETS_UPDATED"

        private const val PREFS_NAME = "glassui_nothing_widgets_prefs"
        private const val PHOTOS_DIR_NAME = "widget_photos"
        private const val LOCK_PHOTOS_DIR_NAME = "lock_widget_photos"
        private const val PATH_SEPARATOR = "\n"
        private const val MAX_PHOTO_EDGE_PX = 720
        private const val MAX_LOCK_PHOTO_EDGE_PX = 360
        private const val WEBP_QUALITY = 85

        private const val KEY_PHOTO_PATHS = "photo_paths"
        private const val KEY_ACTIVE_PHOTO_INDEX = "active_photo_index"
        private const val KEY_PHOTO_FRAME_SHAPE = "photo_frame_shape"
        private const val KEY_PHOTO_FILTER_MODE = "photo_filter_mode"
        private const val KEY_PHOTO_SHOW_FRAME = "photo_show_frame"
        private const val KEY_PHOTO_SHOW_DOTS = "photo_show_dots"
        private const val KEY_PHOTO_TAP_ACTION = "photo_tap_action"
        private const val KEY_CLOCK_USE_24H = "clock_use_24h"
        private const val KEY_SHOW_RED_ACCENT = "show_red_accent"

        private const val KEY_LOCK_WIDGETS_ENABLED = "lock_widgets_enabled"
        private const val KEY_LOCK_SLOT_BATTERY = "lock_slot_battery"
        private const val KEY_LOCK_SLOT_DATE = "lock_slot_date"
        private const val KEY_LOCK_SLOT_PHOTO = "lock_slot_photo"
        private const val KEY_LOCK_SLOT_DAY_PROGRESS = "lock_slot_day_progress"
        private const val KEY_LOCK_SURFACE_STYLE = "lock_surface_style"
        private const val KEY_LOCK_Y_OFFSET_PERCENT = "lock_y_offset_percent"
        private const val KEY_LOCK_WIDGET_SCALE = "lock_widget_scale"
        private const val KEY_LOCK_SHOW_RED_ACCENT = "lock_show_red_accent"
        private const val KEY_LOCK_INTERACTIVE_PHOTO_TAP = "lock_interactive_photo_tap"
        private const val KEY_LOCK_PHOTO_PATHS = "lock_photo_paths"
        private const val KEY_LOCK_PHOTO_INDEX = "lock_photo_index"
        private const val KEY_LOCK_PHOTO_FILTER_MODE = "lock_photo_filter_mode"

        @Volatile
        private var instance: WidgetPrefs? = null

        fun getInstance(context: Context): WidgetPrefs =
            instance ?: synchronized(this) {
                instance ?: WidgetPrefs(context).also { instance = it }
            }

        fun isLockWidgetsEnabled(context: Context): Boolean =
            getInstance(context).lockConfig.value.enabled
    }
}

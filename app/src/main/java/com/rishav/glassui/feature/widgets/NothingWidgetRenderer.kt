package com.rishav.glassui.feature.widgets

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Canvas -> Bitmap Nothing OS design engine:
 * zero external font files, zero allocations inside draw loops, and Binder-safe RemoteViews sizing.
 */
object NothingWidgetRenderer {
    const val NOTHING_BLACK = 0xFF000000.toInt()
    const val NOTHING_SURFACE = 0xFF161618.toInt()
    const val NOTHING_BEZEL = 0xFF1A1A1C.toInt()
    const val NOTHING_BEZEL_STROKE = 0xFF2E2E32.toInt()
    const val NOTHING_BORDER = 0xFF2C2C2E.toInt()
    const val NOTHING_WHITE = 0xFFFFFFFF.toInt()
    const val NOTHING_MUTED = 0xFF8E8E93.toInt()
    const val NOTHING_DIM_DOT = 0xFF2C2C2E.toInt()
    const val NOTHING_RED = 0xFFD71921.toInt()

    private const val GLYPH_COLS = 5
    private const val GLYPH_ROWS = 7
    private const val REMOTE_BITMAP_MAX_BYTES = 650_000
    private const val REMOTE_BITMAP_MAX_PIXELS = 148_000 // <= 592 KB ARGB_8888, safely below 650 KB / 1 MB IPC limit

    private val EMPTY_GLYPH = intArrayOf(0, 0, 0, 0, 0, 0, 0)
    private val MONOCHROME_FILTER: ColorMatrixColorFilter by lazy {
        val matrix = ColorMatrix().apply {
            setSaturation(0f)
        }
        val contrast = 1.24f
        val brightnessOffset = -18f
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightnessOffset
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        matrix.postConcat(contrastMatrix)
        ColorMatrixColorFilter(matrix)
    }

    private val DOT_HALFTONE_SHADER: BitmapShader by lazy {
        val tileSize = 6
        val tile = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888)
        val tileCanvas = Canvas(tile)
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        tilePaint.color = 0x24000000
        tileCanvas.drawCircle(1.5f, 1.5f, 1.15f, tilePaint)
        tilePaint.color = 0x18FFFFFF
        tileCanvas.drawCircle(4.5f, 4.5f, 0.90f, tilePaint)
        BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private val GLYPHS: Array<IntArray?> = arrayOfNulls<IntArray>(128).apply {
        this[' '.code] = EMPTY_GLYPH
        this['0'.code] = intArrayOf(0b01110, 0b10001, 0b10011, 0b10101, 0b11001, 0b10001, 0b01110)
        this['1'.code] = intArrayOf(0b00100, 0b01100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110)
        this['2'.code] = intArrayOf(0b01110, 0b10001, 0b00001, 0b00110, 0b01000, 0b10000, 0b11111)
        this['3'.code] = intArrayOf(0b11110, 0b00001, 0b00001, 0b01110, 0b00001, 0b00001, 0b11110)
        this['4'.code] = intArrayOf(0b00010, 0b00110, 0b01010, 0b10010, 0b11111, 0b00010, 0b00010)
        this['5'.code] = intArrayOf(0b11111, 0b10000, 0b11110, 0b00001, 0b00001, 0b10001, 0b01110)
        this['6'.code] = intArrayOf(0b01110, 0b10000, 0b10000, 0b11110, 0b10001, 0b10001, 0b01110)
        this['7'.code] = intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b01000, 0b01000)
        this['8'.code] = intArrayOf(0b01110, 0b10001, 0b10001, 0b01110, 0b10001, 0b10001, 0b01110)
        this['9'.code] = intArrayOf(0b01110, 0b10001, 0b10001, 0b01111, 0b00001, 0b00001, 0b01110)
        this['A'.code] = intArrayOf(0b01110, 0b10001, 0b10001, 0b11111, 0b10001, 0b10001, 0b10001)
        this['B'.code] = intArrayOf(0b11110, 0b10001, 0b10001, 0b11110, 0b10001, 0b10001, 0b11110)
        this['C'.code] = intArrayOf(0b01110, 0b10001, 0b10000, 0b10000, 0b10000, 0b10001, 0b01110)
        this['D'.code] = intArrayOf(0b11110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b11110)
        this['E'.code] = intArrayOf(0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b11111)
        this['F'.code] = intArrayOf(0b11111, 0b10000, 0b10000, 0b11110, 0b10000, 0b10000, 0b10000)
        this['G'.code] = intArrayOf(0b01110, 0b10001, 0b10000, 0b10111, 0b10001, 0b10001, 0b01110)
        this['H'.code] = intArrayOf(0b10001, 0b10001, 0b10001, 0b11111, 0b10001, 0b10001, 0b10001)
        this['I'.code] = intArrayOf(0b01110, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b01110)
        this['J'.code] = intArrayOf(0b00111, 0b00010, 0b00010, 0b00010, 0b10010, 0b10010, 0b01100)
        this['K'.code] = intArrayOf(0b10001, 0b10010, 0b10100, 0b11000, 0b10100, 0b10010, 0b10001)
        this['L'.code] = intArrayOf(0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b10000, 0b11111)
        this['M'.code] = intArrayOf(0b10001, 0b11011, 0b10101, 0b10101, 0b10001, 0b10001, 0b10001)
        this['N'.code] = intArrayOf(0b10001, 0b11001, 0b10101, 0b10011, 0b10001, 0b10001, 0b10001)
        this['O'.code] = intArrayOf(0b01110, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110)
        this['P'.code] = intArrayOf(0b11110, 0b10001, 0b10001, 0b11110, 0b10000, 0b10000, 0b10000)
        this['Q'.code] = intArrayOf(0b01110, 0b10001, 0b10001, 0b10001, 0b10101, 0b10010, 0b01101)
        this['R'.code] = intArrayOf(0b11110, 0b10001, 0b10001, 0b11110, 0b10100, 0b10010, 0b10001)
        this['S'.code] = intArrayOf(0b01111, 0b10000, 0b10000, 0b01110, 0b00001, 0b00001, 0b11110)
        this['T'.code] = intArrayOf(0b11111, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100, 0b00100)
        this['U'.code] = intArrayOf(0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01110)
        this['V'.code] = intArrayOf(0b10001, 0b10001, 0b10001, 0b10001, 0b10001, 0b01010, 0b00100)
        this['W'.code] = intArrayOf(0b10001, 0b10001, 0b10001, 0b10101, 0b10101, 0b11011, 0b10001)
        this['X'.code] = intArrayOf(0b10001, 0b10001, 0b01010, 0b00100, 0b01010, 0b10001, 0b10001)
        this['Y'.code] = intArrayOf(0b10001, 0b10001, 0b01010, 0b00100, 0b00100, 0b00100, 0b00100)
        this['Z'.code] = intArrayOf(0b11111, 0b00001, 0b00010, 0b00100, 0b01000, 0b10000, 0b11111)
        this['%'.code] = intArrayOf(0b11001, 0b11010, 0b00010, 0b00100, 0b01000, 0b01011, 0b10011)
        this[':'.code] = intArrayOf(0b00000, 0b00100, 0b00100, 0b00000, 0b00100, 0b00100, 0b00000)
        this['.'.code] = intArrayOf(0b00000, 0b00000, 0b00000, 0b00000, 0b00000, 0b00100, 0b00100)
        this['-'.code] = intArrayOf(0b00000, 0b00000, 0b00000, 0b11111, 0b00000, 0b00000, 0b00000)
        this['+'.code] = intArrayOf(0b00000, 0b00100, 0b00100, 0b11111, 0b00100, 0b00100, 0b00000)
        this['/'.code] = intArrayOf(0b00001, 0b00010, 0b00010, 0b00100, 0b01000, 0b01000, 0b10000)
    }

    private fun glyphFor(ch: Char): IntArray {
        val upper = if (ch in 'a'..'z') (ch.code - 32) else ch.code
        return if (upper in 0..127) GLYPHS[upper] ?: EMPTY_GLYPH else EMPTY_GLYPH
    }

    fun measureDotMatrixWidth(
        text: String,
        dotStep: Float,
        letterGapDots: Int = 1,
    ): Float {
        if (text.isEmpty()) return 0f
        val totalDots = text.length * GLYPH_COLS + (text.length - 1) * letterGapDots
        return (totalDots - 1).coerceAtLeast(0) * dotStep
    }

    /**
     * Draws centered 5x7 dot-matrix text directly to [canvas] with zero per-call object allocations.
     */
    fun drawDotMatrixText(
        canvas: Canvas,
        text: String,
        centerX: Float,
        centerY: Float,
        dotRadius: Float,
        dotStep: Float,
        color: Int,
        paint: Paint,
        letterGapDots: Int = 1,
    ) {
        if (text.isEmpty()) return
        paint.style = Paint.Style.FILL
        paint.color = color
        val spanW = measureDotMatrixWidth(text, dotStep, letterGapDots)
        val spanH = (GLYPH_ROWS - 1) * dotStep
        val startX = centerX - spanW * 0.5f
        val startY = centerY - spanH * 0.5f
        val charAdvanceDots = GLYPH_COLS + letterGapDots

        for (i in text.indices) {
            val glyph = glyphFor(text[i])
            val charOriginX = startX + i * charAdvanceDots * dotStep
            for (row in 0 until GLYPH_ROWS) {
                val mask = glyph[row]
                if (mask == 0) continue
                val cy = startY + row * dotStep
                for (col in 0 until GLYPH_COLS) {
                    if (((mask ushr (GLYPH_COLS - 1 - col)) and 1) != 0) {
                        canvas.drawCircle(charOriginX + col * dotStep, cy, dotRadius, paint)
                    }
                }
            }
        }
    }

    /**
     * Draws a 24-dot circular progress ring around [centerX], [centerY] with Nothing Red accenting
     * when charging or when level <= 20%.
     */
    fun drawSegmentedBatteryRing(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        radius: Float,
        levelPercent: Int,
        isCharging: Boolean,
        showRedAccent: Boolean = true,
        dotCount: Int = 24,
        dotRadius: Float,
        paint: Paint,
    ) {
        val clamped = levelPercent.coerceIn(0, 100)
        val activeDots = ((clamped / 100f) * dotCount).roundToInt().coerceIn(0, dotCount)
        val isLow = clamped <= 20
        val useRed = showRedAccent && (isCharging || isLow)
        paint.style = Paint.Style.FILL

        val angleStep = (2.0 * PI) / dotCount.toDouble()
        val startAngle = -PI * 0.5

        for (i in 0 until dotCount) {
            val angle = startAngle + i * angleStep
            val dx = centerX + (radius * cos(angle)).toFloat()
            val dy = centerY + (radius * sin(angle)).toFloat()
            val isActive = i < activeDots
            paint.color = when {
                !isActive -> NOTHING_DIM_DOT
                isLow && useRed -> NOTHING_RED
                isCharging && useRed && i == (activeDots - 1).coerceAtLeast(0) -> NOTHING_RED
                else -> NOTHING_WHITE
            }
            canvas.drawCircle(dx, dy, dotRadius, paint)
        }
    }

    fun renderClockHeaderBitmap(
        label: String = "CLOCK",
        showRedAccent: Boolean = true,
    ): Bitmap {
        val dotStep = 3.2f
        val dotRadius = 1.25f
        val textW = measureDotMatrixWidth(label, dotStep, letterGapDots = 1)
        val dotGap = if (showRedAccent) 14f else 4f
        val width = (textW + dotRadius * 2f + dotGap + 12f).roundToInt().coerceAtLeast(48)
        val height = (6 * dotStep + dotRadius * 2f + 8f).roundToInt().coerceAtLeast(24)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cy = height * 0.5f

        var textCenterX = width * 0.5f
        if (showRedAccent) {
            paint.style = Paint.Style.FILL
            paint.color = NOTHING_RED
            val accentR = 4.0f
            val accentCx = accentR + 2f
            canvas.drawCircle(accentCx, cy, accentR, paint)
            textCenterX = accentCx + accentR + 8f + textW * 0.5f
        }
        drawDotMatrixText(
            canvas = canvas,
            text = label,
            centerX = textCenterX,
            centerY = cy,
            dotRadius = dotRadius,
            dotStep = dotStep,
            color = NOTHING_WHITE,
            paint = paint,
        )
        return bitmap
    }

    fun renderBatteryWidgetBitmap(
        widthPx: Int,
        heightPx: Int,
        levelPercent: Int,
        isCharging: Boolean,
        showRedAccent: Boolean = true,
    ): Bitmap {
        val (w, h) = clampRemoteBitmapSize(widthPx.coerceAtLeast(180), heightPx.coerceAtLeast(180))
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val minSide = minOf(w, h).toFloat()
        val rect = RectF(1.5f, 1.5f, w - 1.5f, h - 1.5f)
        val corner = (minSide * 0.16f).coerceIn(22f, 52f)

        paint.style = Paint.Style.FILL
        paint.color = NOTHING_SURFACE
        canvas.drawRoundRect(rect, corner, corner, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (minSide * 0.008f).coerceIn(1.2f, 2.5f)
        paint.color = NOTHING_BORDER
        canvas.drawRoundRect(rect, corner, corner, paint)

        val cx = w * 0.5f
        val cy = h * 0.5f
        val ringRadius = minSide * 0.36f
        val ringDotRadius = (minSide * 0.022f).coerceIn(3.2f, 7.5f)

        drawSegmentedBatteryRing(
            canvas = canvas,
            centerX = cx,
            centerY = cy,
            radius = ringRadius,
            levelPercent = levelPercent,
            isCharging = isCharging,
            showRedAccent = showRedAccent,
            dotCount = 24,
            dotRadius = ringDotRadius,
            paint = paint,
        )

        val clamped = levelPercent.coerceIn(0, 100)
        val percentText = "$clamped%"
        val pctStep = (minSide * 0.017f).coerceAtLeast(2.6f)
        val pctDotR = (pctStep * 0.42f).coerceAtLeast(1.1f)
        drawDotMatrixText(
            canvas = canvas,
            text = percentText,
            centerX = cx,
            centerY = cy - minSide * 0.03f,
            dotRadius = pctDotR,
            dotStep = pctStep,
            color = NOTHING_WHITE,
            paint = paint,
        )

        val statusLabel = when {
            isCharging -> "CHG"
            clamped <= 20 -> "LOW"
            else -> "BAT"
        }
        val statusColor = if (showRedAccent && (isCharging || clamped <= 20)) {
            NOTHING_RED
        } else {
            NOTHING_MUTED
        }
        val labelStep = (minSide * 0.0085f).coerceAtLeast(1.6f)
        val labelDotR = (labelStep * 0.40f).coerceAtLeast(0.8f)
        drawDotMatrixText(
            canvas = canvas,
            text = statusLabel,
            centerX = cx,
            centerY = cy + minSide * 0.135f,
            dotRadius = labelDotR,
            dotStep = labelStep,
            color = statusColor,
            paint = paint,
        )

        return bitmap
    }

    fun renderPhotoWidgetBitmap(
        widthPx: Int,
        heightPx: Int,
        photoPath: String?,
        frameShape: String,
        filterMode: String,
        showFrame: Boolean,
        showDots: Boolean,
        activeIndex: Int,
        totalPhotos: Int,
        isForRemoteViews: Boolean = true,
    ): Bitmap {
        val rawW = widthPx.coerceAtLeast(180)
        val rawH = heightPx.coerceAtLeast(180)
        val (w, h) = if (isForRemoteViews) {
            clampRemoteBitmapSize(rawW, rawH)
        } else {
            rawW to rawH
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rendered = runCatching {
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val minSide = minOf(w, h).toFloat()
            val pxScale = minSide / 160f
            val outerInset = 1.5f
            val outerRadius = (26f * pxScale).coerceIn(20f, 56f)
            val bezelInset = if (showFrame) (9f * pxScale).coerceIn(7f, 22f) else 0f
            val innerInset = outerInset + bezelInset
            val innerRadius = if (showFrame) (18f * pxScale).coerceAtLeast(10f) else outerRadius

            val outerPath = buildShapePath(w.toFloat(), h.toFloat(), frameShape, outerInset, outerRadius)
            val photoPathShape = if (showFrame) {
                buildShapePath(w.toFloat(), h.toFloat(), frameShape, innerInset, innerRadius)
            } else {
                outerPath
            }

            if (showFrame) {
                paint.style = Paint.Style.FILL
                paint.color = NOTHING_BEZEL
                canvas.drawPath(outerPath, paint)

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.2f
                paint.color = NOTHING_BEZEL_STROKE
                canvas.drawPath(outerPath, paint)
            }

            val source = photoPath?.let { decodeForTarget(it, w, h) }
            val useMonochrome = filterMode == WidgetConfig.FILTER_NOTHING_BW ||
                filterMode == WidgetConfig.FILTER_DOT_BW
            var drewPhoto = false

            if (source != null && !source.isRecycled) {
                drewPhoto = runCatching {
                    val saveCount = canvas.save()
                    canvas.clipPath(photoPathShape)
                    val targetW = (w - innerInset * 2f).coerceAtLeast(1f)
                    val targetH = (h - innerInset * 2f).coerceAtLeast(1f)
                    drawCenterCrop(
                        canvas = canvas,
                        source = source,
                        left = innerInset,
                        top = innerInset,
                        targetW = targetW,
                        targetH = targetH,
                        monochrome = useMonochrome,
                        paint = paint,
                    )
                    if (filterMode == WidgetConfig.FILTER_DOT_BW) {
                        paint.colorFilter = null
                        paint.style = Paint.Style.FILL
                        paint.shader = DOT_HALFTONE_SHADER
                        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                        paint.shader = null
                    }
                    canvas.restoreToCount(saveCount)
                    true
                }.getOrDefault(false)
                source.recycle()
            }

            if (!drewPhoto) {
                drawEmptyPhotoPlaceholder(
                    canvas = canvas,
                    width = w.toFloat(),
                    height = h.toFloat(),
                    innerInset = innerInset,
                    photoPathShape = photoPathShape,
                    paint = paint,
                )
            }

            paint.colorFilter = null
            paint.shader = null
            paint.style = Paint.Style.STROKE
            if (showFrame) {
                paint.strokeWidth = 1f
                paint.color = 0x33FFFFFF
                canvas.drawPath(photoPathShape, paint)
            } else {
                paint.strokeWidth = 1.2f
                paint.color = 0x26FFFFFF
                val rimPath = buildShapePath(
                    w.toFloat(),
                    h.toFloat(),
                    frameShape,
                    inset = outerInset + 0.6f,
                    cornerRadius = (outerRadius - 0.6f).coerceAtLeast(1f),
                )
                canvas.drawPath(rimPath, paint)
            }

            if (drewPhoto && totalPhotos > 1 && showDots) {
                drawPhotoPaginationDots(
                    canvas = canvas,
                    width = w.toFloat(),
                    height = h.toFloat(),
                    frameShape = frameShape,
                    innerInset = innerInset,
                    pxScale = pxScale,
                    activeIndex = activeIndex,
                    totalPhotos = totalPhotos,
                    paint = paint,
                )
            }
            true
        }.getOrDefault(false)

        if (!rendered) {
            runCatching {
                val canvas = Canvas(out)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val path = buildShapePath(
                    w.toFloat(),
                    h.toFloat(),
                    frameShape,
                    inset = 1.5f,
                    cornerRadius = (26f * (minOf(w, h) / 160f)).coerceIn(20f, 56f),
                )
                drawEmptyPhotoPlaceholder(
                    canvas = canvas,
                    width = w.toFloat(),
                    height = h.toFloat(),
                    innerInset = 1.5f,
                    photoPathShape = path,
                    paint = paint,
                )
            }
        }
        return out
    }

    private fun drawEmptyPhotoPlaceholder(
        canvas: Canvas,
        width: Float,
        height: Float,
        innerInset: Float,
        photoPathShape: Path,
        paint: Paint,
    ) {
        paint.colorFilter = null
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = NOTHING_SURFACE
        canvas.drawPath(photoPathShape, paint)

        val minSide = minOf(width, height)
        val innerW = (width - innerInset * 2f).coerceAtLeast(100f)
        val cx = width * 0.5f
        val cy = height * 0.5f

        paint.color = NOTHING_RED
        canvas.drawCircle(cx, cy - minSide * 0.08f, (minSide * 0.028f).coerceAtLeast(4f), paint)

        val label = "TAP TO ADD PHOTO"
        val step = (innerW * 0.80f / 95f).coerceIn(1.3f, 3.6f)
        val dotR = (step * 0.42f).coerceAtLeast(0.75f)
        drawDotMatrixText(
            canvas = canvas,
            text = label,
            centerX = cx,
            centerY = cy + minSide * 0.07f,
            dotRadius = dotR,
            dotStep = step,
            color = NOTHING_MUTED,
            paint = paint,
        )
    }

    private fun clampRemoteBitmapSize(widthPx: Int, heightPx: Int): Pair<Int, Int> {
        val pixels = widthPx.toLong() * heightPx.toLong()
        if (pixels * 4L <= REMOTE_BITMAP_MAX_BYTES && pixels <= REMOTE_BITMAP_MAX_PIXELS) {
            return widthPx to heightPx
        }
        val scale = sqrt(REMOTE_BITMAP_MAX_PIXELS.toDouble() / pixels.toDouble())
        return (widthPx * scale).toInt().coerceAtLeast(120) to
            (heightPx * scale).toInt().coerceAtLeast(120)
    }

    private fun buildShapePath(
        width: Float,
        height: Float,
        frameShape: String,
        inset: Float,
        cornerRadius: Float,
    ): Path {
        val path = Path()
        when (frameShape) {
            WidgetConfig.SHAPE_CIRCLE -> {
                val radius = (minOf(width, height) * 0.5f - inset).coerceAtLeast(1f)
                path.addCircle(width * 0.5f, height * 0.5f, radius, Path.Direction.CW)
            }

            WidgetConfig.SHAPE_SQUIRCLE -> {
                val cx = width * 0.5f
                val cy = height * 0.5f
                val a = (cx - inset).coerceAtLeast(1f)
                val b = (cy - inset).coerceAtLeast(1f)
                val exponent = 2.0 / 4.2
                val steps = 72
                for (i in 0 until steps) {
                    val theta = (2.0 * PI * i) / steps
                    val cosT = cos(theta)
                    val sinT = sin(theta)
                    val x = cx + (a * sign(cosT) * abs(cosT).pow(exponent)).toFloat()
                    val y = cy + (b * sign(sinT) * abs(sinT).pow(exponent)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }

            else -> {
                path.addRoundRect(
                    RectF(inset, inset, width - inset, height - inset),
                    cornerRadius,
                    cornerRadius,
                    Path.Direction.CW,
                )
            }
        }
        return path
    }

    private fun drawCenterCrop(
        canvas: Canvas,
        source: Bitmap,
        left: Float,
        top: Float,
        targetW: Float,
        targetH: Float,
        monochrome: Boolean,
        paint: Paint,
    ) {
        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val scale = maxOf(targetW / srcW, targetH / srcH)
        val dx = left + (targetW - srcW * scale) * 0.5f
        val dy = top + (targetH - srcH * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        paint.style = Paint.Style.FILL
        paint.color = NOTHING_WHITE
        paint.colorFilter = if (monochrome) MONOCHROME_FILTER else null
        canvas.drawBitmap(source, matrix, paint)
    }

    private fun drawPhotoPaginationDots(
        canvas: Canvas,
        width: Float,
        height: Float,
        frameShape: String,
        innerInset: Float,
        pxScale: Float,
        activeIndex: Int,
        totalPhotos: Int,
        paint: Paint,
    ) {
        val count = totalPhotos.coerceIn(2, WidgetConfig.MAX_PHOTOS)
        val clampedActive = activeIndex.coerceIn(0, count - 1)
        val minSide = minOf(width, height)
        val dotR = (2.0f * pxScale).coerceIn(2.0f, 5.5f)
        val dotSpacing = dotR * 3.1f
        val spanW = (count - 1) * dotSpacing + dotR * 2f
        val pillPadX = dotR * 2.3f
        val pillH = dotR * 3.5f
        val pillW = spanW + pillPadX * 2f

        val photoBottom = if (frameShape == WidgetConfig.SHAPE_CIRCLE) {
            height * 0.5f + (minSide * 0.5f - innerInset)
        } else {
            height - innerInset
        }
        val bottomPad = if (frameShape == WidgetConfig.SHAPE_CIRCLE) {
            (10f * pxScale).coerceAtLeast(8f)
        } else {
            (8f * pxScale).coerceAtLeast(6f)
        }
        val centerX = width * 0.5f
        val centerY = photoBottom - bottomPad - pillH * 0.5f

        val pillRect = RectF(
            centerX - pillW * 0.5f,
            centerY - pillH * 0.5f,
            centerX + pillW * 0.5f,
            centerY + pillH * 0.5f,
        )
        paint.style = Paint.Style.FILL
        paint.color = 0x66000000
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, paint)

        val firstDotX = centerX - (count - 1) * dotSpacing * 0.5f
        for (i in 0 until count) {
            paint.color = if (i == clampedActive) NOTHING_RED else 0x80FFFFFF.toInt()
            canvas.drawCircle(firstDotX + i * dotSpacing, centerY, dotR, paint)
        }
    }

    private fun decodeForTarget(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sampleSize = 1
            while (srcW / (sampleSize * 2) >= reqWidth && srcH / (sampleSize * 2) >= reqHeight) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(path, decodeOpts)
        }.getOrNull()
    }
}

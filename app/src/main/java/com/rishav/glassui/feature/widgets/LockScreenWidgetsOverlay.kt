package com.rishav.glassui.feature.widgets

import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class LockWidgetSnapshot(
    val batteryLevel: Int = 0,
    val isCharging: Boolean = false,
    val weekdayText: String = "THU",
    val dayText: String = "10",
    val monthText: String = "DEC",
    val dayProgressPercent: Int = 50,
)

fun readLockWidgetSnapshot(context: Context): LockWidgetSnapshot {
    val (batteryLevel, isCharging) = NothingBatteryWidgetProvider.readLiveBatterySnapshot(context)
    val cal = Calendar.getInstance()
    val weekday = SimpleDateFormat("EEE", Locale.ENGLISH).format(cal.time).uppercase(Locale.ENGLISH)
    val month = SimpleDateFormat("MMM", Locale.ENGLISH).format(cal.time).uppercase(Locale.ENGLISH)
    val day = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
    val minutesSinceMidnight = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val dayProgress = ((minutesSinceMidnight / 1440f) * 100f).roundToInt().coerceIn(0, 100)
    return LockWidgetSnapshot(
        batteryLevel = batteryLevel,
        isCharging = isCharging,
        weekdayText = weekday,
        dayText = day,
        monthText = month,
        dayProgressPercent = dayProgress,
    )
}

private data class LockSurfaceColors(
    val fill: Color,
    val borderWidth: Dp,
    val borderColor: Color,
)

private fun resolveLockSurface(style: String): LockSurfaceColors = when (style) {
    LockWidgetConfig.STYLE_AMOLED -> LockSurfaceColors(
        fill = Color(0xFF000000),
        borderWidth = 1.dp,
        borderColor = Color(0xFF2C2C2E),
    )

    LockWidgetConfig.STYLE_OUTLINE -> LockSurfaceColors(
        fill = Color(0x24000000),
        borderWidth = 1.2.dp,
        borderColor = Color(0x55FFFFFF),
    )

    else -> LockSurfaceColors(
        fill = Color(0xB8161618),
        borderWidth = 1.dp,
        borderColor = Color(0x38FFFFFF),
    )
}

/**
 * Pure Canvas + Compose Nothing OS Lock Screen widget strip.
 * Zero timers, zero infinite animations, and zero blur/shadow overhead.
 */
@Composable
fun LockScreenWidgetStrip(
    config: LockWidgetConfig,
    snapshot: LockWidgetSnapshot,
    modifier: Modifier = Modifier,
    onPhotoTap: () -> Unit = {},
) {
    if (!config.hasAnyActiveSlot) return

    val scale = config.widgetScale.coerceIn(
        LockWidgetConfig.MIN_WIDGET_SCALE,
        LockWidgetConfig.MAX_WIDGET_SCALE,
    )
    val surface = resolveLockSurface(config.surfaceStyle)
    val circleSize = 64.dp * scale
    val dateWidth = 132.dp * scale

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp * scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (config.slotBattery) {
            LockBatteryRingWidget(
                size = circleSize,
                surface = surface,
                levelPercent = snapshot.batteryLevel,
                isCharging = snapshot.isCharging,
                showRedAccent = config.showRedAccent,
            )
        }

        if (config.slotDate) {
            LockDotMatrixDatePill(
                width = dateWidth,
                height = circleSize,
                surface = surface,
                weekdayText = snapshot.weekdayText,
                dayText = snapshot.dayText,
                monthText = snapshot.monthText,
                showRedAccent = config.showRedAccent,
            )
        }

        if (config.slotPhoto) {
            LockMiniPhotoCircle(
                size = circleSize,
                surface = surface,
                photoPath = config.activePhotoPath,
                filterMode = config.photoFilterMode,
                hasMultiplePhotos = config.photoPaths.size > 1,
                showRedAccent = config.showRedAccent,
                interactive = config.interactivePhotoTap,
                onTap = onPhotoTap,
            )
        }

        if (config.slotDayProgress) {
            LockDayProgressRingWidget(
                size = circleSize,
                surface = surface,
                dayProgressPercent = snapshot.dayProgressPercent,
                showRedAccent = config.showRedAccent,
            )
        }
    }
}

@Composable
private fun LockBatteryRingWidget(
    size: Dp,
    surface: LockSurfaceColors,
    levelPercent: Int,
    isCharging: Boolean,
    showRedAccent: Boolean,
) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(surface.fill)
            .border(surface.borderWidth, surface.borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minSide = this.size.minDimension
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            val ringR = minSide * 0.39f
            val dotR = (minSide * 0.023f).coerceAtLeast(1.8f)

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                NothingWidgetRenderer.drawSegmentedBatteryRing(
                    canvas = native,
                    centerX = cx,
                    centerY = cy,
                    radius = ringR,
                    levelPercent = levelPercent,
                    isCharging = isCharging,
                    showRedAccent = showRedAccent,
                    dotCount = 24,
                    dotRadius = dotR,
                    paint = paint,
                )

                val clamped = levelPercent.coerceIn(0, 100)
                val pctStep = (minSide * 0.018f).coerceAtLeast(1.8f)
                NothingWidgetRenderer.drawDotMatrixText(
                    canvas = native,
                    text = "$clamped%",
                    centerX = cx,
                    centerY = cy - minSide * 0.03f,
                    dotRadius = pctStep * 0.42f,
                    dotStep = pctStep,
                    color = NothingWidgetRenderer.NOTHING_WHITE,
                    paint = paint,
                )

                val statusText = when {
                    isCharging -> "CHG"
                    clamped <= 20 -> "LOW"
                    else -> "BAT"
                }
                val statusColor = if (showRedAccent && (isCharging || clamped <= 20)) {
                    NothingWidgetRenderer.NOTHING_RED
                } else {
                    NothingWidgetRenderer.NOTHING_MUTED
                }
                val labelStep = (minSide * 0.0095f).coerceAtLeast(1.1f)
                NothingWidgetRenderer.drawDotMatrixText(
                    canvas = native,
                    text = statusText,
                    centerX = cx,
                    centerY = cy + minSide * 0.145f,
                    dotRadius = labelStep * 0.40f,
                    dotStep = labelStep,
                    color = statusColor,
                    paint = paint,
                )
            }
        }
    }
}

@Composable
private fun LockDotMatrixDatePill(
    width: Dp,
    height: Dp,
    surface: LockSurfaceColors,
    weekdayText: String,
    dayText: String,
    monthText: String,
    showRedAccent: Boolean,
) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(CircleShape)
            .background(surface.fill)
            .border(surface.borderWidth, surface.borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val smallStep = (h * 0.016f).coerceAtLeast(1.3f)
            val largeStep = (h * 0.034f).coerceAtLeast(2.4f)

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                if (showRedAccent) {
                    paint.style = Paint.Style.FILL
                    paint.color = NothingWidgetRenderer.NOTHING_RED
                    native.drawCircle(w * 0.14f, h * 0.5f, (h * 0.048f).coerceAtLeast(3f), paint)
                }

                val metaX = if (showRedAccent) w * 0.35f else w * 0.28f
                NothingWidgetRenderer.drawDotMatrixText(
                    canvas = native,
                    text = weekdayText,
                    centerX = metaX,
                    centerY = h * 0.36f,
                    dotRadius = smallStep * 0.42f,
                    dotStep = smallStep,
                    color = NothingWidgetRenderer.NOTHING_WHITE,
                    paint = paint,
                )
                NothingWidgetRenderer.drawDotMatrixText(
                    canvas = native,
                    text = monthText,
                    centerX = metaX,
                    centerY = h * 0.65f,
                    dotRadius = smallStep * 0.40f,
                    dotStep = smallStep,
                    color = NothingWidgetRenderer.NOTHING_MUTED,
                    paint = paint,
                )

                NothingWidgetRenderer.drawDotMatrixText(
                    canvas = native,
                    text = dayText,
                    centerX = w * 0.72f,
                    centerY = h * 0.50f,
                    dotRadius = largeStep * 0.43f,
                    dotStep = largeStep,
                    color = NothingWidgetRenderer.NOTHING_WHITE,
                    paint = paint,
                )
            }
        }
    }
}

@Composable
private fun LockMiniPhotoCircle(
    size: Dp,
    surface: LockSurfaceColors,
    photoPath: String?,
    filterMode: String,
    hasMultiplePhotos: Boolean,
    showRedAccent: Boolean,
    interactive: Boolean,
    onTap: () -> Unit,
) {
    val photoBitmap = remember(photoPath, filterMode) {
        if (photoPath == null) {
            null
        } else {
            NothingWidgetRenderer.renderPhotoWidgetBitmap(
                widthPx = 192,
                heightPx = 192,
                photoPath = photoPath,
                frameShape = WidgetConfig.SHAPE_CIRCLE,
                filterMode = filterMode,
                showFrame = false,
                showDots = false,
                activeIndex = 0,
                totalPhotos = 1,
                isForRemoteViews = false,
            ).asImageBitmap()
        }
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(surface.fill)
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onTap,
                    )
                } else {
                    Modifier
                },
            )
            .border(surface.borderWidth, surface.borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (hasMultiplePhotos && showRedAccent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFD71921)),
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val minSide = this.size.minDimension
                val cx = this.size.width * 0.5f
                val cy = this.size.height * 0.5f
                val step = (minSide * 0.015f).coerceAtLeast(1.4f)
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    if (showRedAccent) {
                        paint.style = Paint.Style.FILL
                        paint.color = NothingWidgetRenderer.NOTHING_RED
                        native.drawCircle(cx, cy - minSide * 0.14f, (minSide * 0.045f).coerceAtLeast(2.5f), paint)
                    }
                    NothingWidgetRenderer.drawDotMatrixText(
                        canvas = native,
                        text = "PIC",
                        centerX = cx,
                        centerY = if (showRedAccent) cy + minSide * 0.08f else cy,
                        dotRadius = step * 0.42f,
                        dotStep = step,
                        color = NothingWidgetRenderer.NOTHING_MUTED,
                        paint = paint,
                    )
                }
            }
        }
    }
}

@Composable
private fun LockDayProgressRingWidget(
    size: Dp,
    surface: LockSurfaceColors,
    dayProgressPercent: Int,
    showRedAccent: Boolean,
) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(surface.fill)
            .border(surface.borderWidth, surface.borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minSide = this.size.minDimension
            val cx = this.size.width * 0.5f
            val cy = this.size.height * 0.5f
            val ringR = minSide * 0.39f
            val dotR = (minSide * 0.023f).coerceAtLeast(1.8f)
            val clamped = dayProgressPercent.coerceIn(0, 100)
            val dotCount = 24
            val activeDots = ((clamped / 100f) * dotCount).roundToInt().coerceIn(0, dotCount)
            val angleStep = (2.0 * PI) / dotCount.toDouble()
            val startAngle = -PI * 0.5

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                paint.style = Paint.Style.FILL
                for (i in 0 until dotCount) {
                    val angle = startAngle + i * angleStep
                    val dx = cx + (ringR * cos(angle)).toFloat()
                    val dy = cy + (ringR * sin(angle)).toFloat()
                    val isActive = i < activeDots
                    paint.color = when {
                        !isActive -> NothingWidgetRenderer.NOTHING_DIM_DOT
                        showRedAccent && i == (activeDots - 1).coerceAtLeast(0) ->
                            NothingWidgetRenderer.NOTHING_RED
                        else -> NothingWidgetRenderer.NOTHING_WHITE
                    }
                    native.drawCircle(dx, dy, dotR, paint)
                }

                val pctStep = (minSide * 0.017f).coerceAtLeast(1.7f)
                NothingWidgetRenderer.drawDotMatrixText(
                    canvas = native,
                    text = "$clamped%",
                    centerX = cx,
                    centerY = cy - minSide * 0.03f,
                    dotRadius = pctStep * 0.42f,
                    dotStep = pctStep,
                    color = NothingWidgetRenderer.NOTHING_WHITE,
                    paint = paint,
                )

                val labelStep = (minSide * 0.0095f).coerceAtLeast(1.1f)
                NothingWidgetRenderer.drawDotMatrixText(
                    canvas = native,
                    text = "DAY",
                    centerX = cx,
                    centerY = cy + minSide * 0.145f,
                    dotRadius = labelStep * 0.40f,
                    dotStep = labelStep,
                    color = NothingWidgetRenderer.NOTHING_MUTED,
                    paint = paint,
                )
            }
        }
    }
}

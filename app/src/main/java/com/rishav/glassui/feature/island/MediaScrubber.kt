package com.rishav.glassui.feature.island

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val TrackBgColor = Color(0xFF3A3A3C)
private val TimeLabelColor = Color(0xFF98989D)
private val TabularTimeStyle = TextStyle(
    fontSize = 11.sp,
    fontWeight = FontWeight.Medium,
    color = TimeLabelColor,
    fontFeatureSettings = "tnum",
)

@Composable
fun MediaScrubber(
    durationMs: Long,
    positionMs: Long,
    lastUpdateTimeMs: Long,
    playbackSpeed: Float,
    isPlaying: Boolean,
    isExpanded: Boolean,
    isScreenOn: Boolean,
    onSeek: (Long) -> Unit,
    accentColor: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val shouldTick = isExpanded && isPlaying && isScreenOn
    var elapsedMs by remember(positionMs, lastUpdateTimeMs, isPlaying, playbackSpeed, durationMs) {
        mutableLongStateOf(computeElapsed(positionMs, lastUpdateTimeMs, playbackSpeed, isPlaying, durationMs))
    }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(shouldTick, positionMs, lastUpdateTimeMs, playbackSpeed, isPlaying, durationMs, isDragging) {
        if (!isDragging) {
            elapsedMs = computeElapsed(positionMs, lastUpdateTimeMs, playbackSpeed, isPlaying, durationMs)
        }
        if (!shouldTick || isDragging || durationMs <= 0L) return@LaunchedEffect
        while (isActive) {
            delay(1000L)
            elapsedMs = computeElapsed(positionMs, lastUpdateTimeMs, playbackSpeed, isPlaying, durationMs)
        }
    }

    val displayFraction = when {
        durationMs <= 0L -> 0f
        isDragging -> dragFraction
        else -> (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
    val displayElapsedMs = if (isDragging && durationMs > 0L) {
        (dragFraction * durationMs).toLong().coerceIn(0L, durationMs)
    } else {
        elapsedMs
    }
    val remainingText = if (durationMs > 0L) {
        "-${formatTime((durationMs - displayElapsedMs).coerceAtLeast(0L))}"
    } else {
        "--:--"
    }
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "scrubberHeight",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .let { base ->
                    if (durationMs <= 0L) return@let base
                    base
                        .pointerInput(durationMs) {
                            detectTapGestures { offset ->
                                val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                onSeek((fraction * durationMs).toLong().coerceIn(0L, durationMs))
                            }
                        }
                        .pointerInput(durationMs) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    val target = (dragFraction * durationMs).toLong().coerceIn(0L, durationMs)
                                    isDragging = false
                                    elapsedMs = target
                                    onSeek(target)
                                },
                                onDragCancel = {
                                    isDragging = false
                                },
                            )
                        }
                },
        ) {
            val h = trackHeight.toPx()
            val top = (size.height - h) * 0.5f
            val corner = CornerRadius(h * 0.5f)
            drawRoundRect(
                color = TrackBgColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, h),
                cornerRadius = corner,
            )
            val fillWidth = (size.width * displayFraction).coerceIn(0f, size.width)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, top),
                    size = Size(fillWidth, h),
                    cornerRadius = corner,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = formatTime(displayElapsedMs), style = TabularTimeStyle)
            Text(text = remainingText, style = TabularTimeStyle)
        }
    }
}

private fun computeElapsed(
    positionMs: Long,
    lastUpdateTimeMs: Long,
    playbackSpeed: Float,
    isPlaying: Boolean,
    durationMs: Long,
): Long {
    val raw = if (isPlaying && lastUpdateTimeMs > 0L) {
        val delta = (SystemClock.elapsedRealtime() - lastUpdateTimeMs).coerceAtLeast(0L)
        positionMs + (delta * playbackSpeed).toLong()
    } else {
        positionMs
    }
    return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val secStr = if (seconds < 10L) "0$seconds" else seconds.toString()
    return "$minutes:$secStr"
}

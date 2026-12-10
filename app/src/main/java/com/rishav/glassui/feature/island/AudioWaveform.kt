package com.rishav.glassui.feature.island

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.sin

private const val BAR_COUNT = 6
private const val FRAME_DELAY_MS = 45L
private const val PHASE_STEP = 0.14f
private const val PHASE_WRAP = 628.3185f

private val PRIMARY_FREQ = floatArrayOf(0.85f, 1.10f, 1.35f, 1.20f, 0.98f, 0.78f)
private val SECONDARY_FREQ = floatArrayOf(1.45f, 1.75f, 1.55f, 1.85f, 1.60f, 1.35f)
private val PHASE_OFFSETS = floatArrayOf(0.0f, 1.15f, 2.40f, 3.65f, 4.80f, 5.55f)
private val BAR_ENVELOPES = floatArrayOf(0.72f, 0.92f, 1.0f, 0.96f, 0.85f, 0.68f)
private val RESTING_BARS = floatArrayOf(0.24f, 0.36f, 0.45f, 0.40f, 0.32f, 0.22f)

@Suppress("UNUSED_PARAMETER")
@Composable
fun AudioWaveform(
    isPlaying: Boolean,
    isScreenOn: Boolean,
    staticWaveform: Boolean,
    color: Color,
    isExpanded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val animate = isPlaying && isScreenOn && !staticWaveform
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, isScreenOn, staticWaveform) {
        if (!isPlaying || !isScreenOn || staticWaveform) return@LaunchedEffect
        val frameDelayMs = FRAME_DELAY_MS
        val phaseStep = PHASE_STEP
        while (isActive) {
            delay(frameDelayMs)
            phase = (phase + phaseStep) % PHASE_WRAP
        }
    }

    Canvas(modifier = modifier.size(width = 24.dp, height = 16.dp)) {
        val barWidth = size.width / 11f
        val barCorner = CornerRadius(barWidth / 2f, barWidth / 2f)
        val p = phase

        for (i in 0 until BAR_COUNT) {
            val hNorm = if (animate) {
                val primary = sin(p * PRIMARY_FREQ[i] + PHASE_OFFSETS[i])
                val secondary = sin(p * SECONDARY_FREQ[i] + PHASE_OFFSETS[i] * 1.4f)
                val blended = ((primary * 0.72f + secondary * 0.28f) + 1f) * 0.5f
                (0.18f + 0.82f * blended.coerceIn(0f, 1f)) * BAR_ENVELOPES[i]
            } else {
                RESTING_BARS[i]
            }
            val barH = size.height * hNorm
            drawRoundRect(
                color = color,
                topLeft = Offset(x = i * barWidth * 2f, y = (size.height - barH) * 0.5f),
                size = Size(width = barWidth, height = barH),
                cornerRadius = barCorner,
            )
        }
    }
}

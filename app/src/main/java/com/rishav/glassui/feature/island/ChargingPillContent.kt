package com.rishav.glassui.feature.island

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val ChargingGreen = Color(0xFF30D158)
private val BatteryOutlineColor = Color.White.copy(alpha = 0.35f)
private val BoltHaloColor = Color.Black.copy(alpha = 0.45f)

private val PercentTextStyle = TextStyle(
    fontSize = 13.5.sp,
    fontWeight = FontWeight.SemiBold,
    color = ChargingGreen,
    fontFeatureSettings = "tnum",
)

@Composable
fun ChargingPillContent(
    state: ChargingEventState,
    modifier: Modifier = Modifier,
) {
    val entryAlpha = remember { Animatable(0f) }
    val entryScale = remember { Animatable(0.9f) }
    val fillProgress = remember { Animatable(0f) }
    val boltScale = remember { Animatable(0.5f) }

    LaunchedEffect(Unit) {
        launch {
            entryAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            )
        }
        launch {
            entryScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
            )
        }
        launch {
            boltScale.animateTo(
                targetValue = 1f,
                animationSpec = IslandMicroSpecs.boltPopSpring,
            )
        }
    }

    LaunchedEffect(state.level) {
        fillProgress.animateTo(
            targetValue = (state.level / 100f).coerceIn(0f, 1f),
            animationSpec = IslandMicroSpecs.chargingFillTween,
        )
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Charging",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.2).sp,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                val s = entryScale.value
                alpha = entryAlpha.value
                scaleX = s
                scaleY = s
            },
        )

        Spacer(modifier = Modifier.weight(1f))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            RollingDigitsText(
                text = "${state.level}%",
                style = PercentTextStyle,
                color = ChargingGreen,
                modifier = Modifier.graphicsLayer {
                    val s = entryScale.value
                    alpha = entryAlpha.value
                    scaleX = s
                    scaleY = s
                },
            )
            ChargingBatteryCanvas(
                fillFractionProvider = { fillProgress.value },
                boltScaleProvider = { boltScale.value },
            )
        }
    }
}

@Composable
private fun ChargingBatteryCanvas(
    fillFractionProvider: () -> Float,
    boltScaleProvider: () -> Float,
) {
    val density = LocalDensity.current
    val geometry = remember(density) {
        with(density) {
            val totalW = 26.dp.toPx()
            val totalH = 13.dp.toPx()
            val strokeW = 1.1.dp.toPx()
            val nubW = 2.dp.toPx()
            val nubGap = 1.dp.toPx()
            val bodyW = totalW - nubW - nubGap
            val innerPad = strokeW + 1.1.dp.toPx()
            val cx = bodyW * 0.5f
            val cy = totalH * 0.5f
            val bw = bodyW * 0.34f
            val bh = totalH * 0.74f
            val boltPath = Path().apply {
                moveTo(cx + bw * 0.18f, cy - bh * 0.50f)
                lineTo(cx - bw * 0.48f, cy + bh * 0.04f)
                lineTo(cx - bw * 0.04f, cy + bh * 0.04f)
                lineTo(cx - bw * 0.18f, cy + bh * 0.50f)
                lineTo(cx + bw * 0.48f, cy - bh * 0.04f)
                lineTo(cx + bw * 0.04f, cy - bh * 0.04f)
                close()
            }
            BatteryGeometry(
                bodyW = bodyW,
                totalH = totalH,
                strokeW = strokeW,
                nubX = bodyW + nubGap,
                nubW = nubW,
                nubH = totalH * 0.36f,
                outerR = 3.5.dp.toPx(),
                innerPad = innerPad,
                innerMaxW = (bodyW - innerPad * 2f).coerceAtLeast(0f),
                innerH = (totalH - innerPad * 2f).coerceAtLeast(0f),
                innerR = 1.8.dp.toPx(),
                outlineStroke = Stroke(width = strokeW),
                boltHaloStroke = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round),
                bodyCenter = Offset(cx, cy),
                boltPath = boltPath,
            )
        }
    }

    Canvas(modifier = Modifier.size(width = 26.dp, height = 13.dp)) {
        val halfStroke = geometry.strokeW * 0.5f
        val outerCorner = CornerRadius(geometry.outerR, geometry.outerR)
        drawRoundRect(
            color = BatteryOutlineColor,
            topLeft = Offset(halfStroke, halfStroke),
            size = Size(geometry.bodyW - geometry.strokeW, geometry.totalH - geometry.strokeW),
            cornerRadius = outerCorner,
            style = geometry.outlineStroke,
        )

        val nubCorner = CornerRadius(geometry.nubW * 0.5f, geometry.nubW * 0.5f)
        drawRoundRect(
            color = BatteryOutlineColor,
            topLeft = Offset(geometry.nubX, (geometry.totalH - geometry.nubH) * 0.5f),
            size = Size(geometry.nubW, geometry.nubH),
            cornerRadius = nubCorner,
        )

        val fillW = geometry.innerMaxW * fillFractionProvider().coerceIn(0f, 1f)
        if (fillW > 0.5f) {
            val fillR = minOf(geometry.innerR, fillW * 0.5f)
            drawRoundRect(
                color = ChargingGreen,
                topLeft = Offset(geometry.innerPad, geometry.innerPad),
                size = Size(fillW, geometry.innerH),
                cornerRadius = CornerRadius(fillR, fillR),
            )
        }

        val scale = boltScaleProvider().coerceAtLeast(0f)
        if (scale > 0.01f) {
            withTransform({
                scale(scaleX = scale, scaleY = scale, pivot = geometry.bodyCenter)
            }) {
                drawPath(
                    path = geometry.boltPath,
                    color = BoltHaloColor,
                    style = geometry.boltHaloStroke,
                )
                drawPath(
                    path = geometry.boltPath,
                    color = Color.White,
                )
            }
        }
    }
}

private class BatteryGeometry(
    val bodyW: Float,
    val totalH: Float,
    val strokeW: Float,
    val nubX: Float,
    val nubW: Float,
    val nubH: Float,
    val outerR: Float,
    val innerPad: Float,
    val innerMaxW: Float,
    val innerH: Float,
    val innerR: Float,
    val outlineStroke: Stroke,
    val boltHaloStroke: Stroke,
    val bodyCenter: Offset,
    val boltPath: Path,
)

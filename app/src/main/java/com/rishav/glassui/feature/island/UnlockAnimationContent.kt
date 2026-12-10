package com.rishav.glassui.feature.island

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val UnlockGreen = Color(0xFF30D158)

internal const val UNLOCK_PILL_WIDTH_DP = 148
internal const val UNLOCK_PILL_HEIGHT_DP = 38

/**
 * 3-phase 750ms iOS post-unlock Canvas animation (strictly one-shot, auto-cancelled
 * when removed on `ACTION_SCREEN_OFF` or after 750ms window ends):
 * - Phase 1 (0..220ms): Crisp white padlock closed.
 * - Phase 2 (220..580ms): Shackle lifts and hinges open via `unlockShackleSpring`,
 *   tints `#FFFFFF -> #30D158`, and pulses `1.0f -> 1.08f -> 1.0f`.
 * - Phase 3 (580..750ms): Clean optical fade-out into next active surface.
 */
@Composable
internal fun UnlockAnimationPillContent() {
    val alphaAnim = remember { Animatable(0f) }
    val shackleOpen = remember { Animatable(0f) }
    val colorFraction = remember { Animatable(0f) }
    val pulseScale = remember { Animatable(1f) }
    val checkProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // Phase 1 (0..220ms): fade in closed white padlock
        alphaAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        )
        delay(80L)

        // Phase 2 (220..580ms): shackle lift + hinge pivot + emerald tint + settle pulse
        launch {
            shackleOpen.animateTo(
                targetValue = 1f,
                animationSpec = IslandMicroSpecs.unlockShackleSpring,
            )
        }
        launch {
            colorFraction.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            )
        }
        launch {
            pulseScale.animateTo(
                targetValue = 1.08f,
                animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing),
            )
            pulseScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
            )
        }
        launch {
            delay(60L)
            checkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
        }
        delay(360L)

        // Phase 3 (580..750ms): clean optical fade-out
        alphaAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = alphaAnim.value }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(19.dp)) {
            val w = size.width
            val h = size.height
            val open = shackleOpen.value
            val tint = lerp(Color.White, UnlockGreen, colorFraction.value.coerceIn(0f, 1f))
            val pulse = pulseScale.value
            val strokeW = 1.6.dp.toPx()
            val bodyTop = h * 0.44f
            val bodyH = h * 0.44f

            withTransform({
                scale(scaleX = pulse, scaleY = pulse, pivot = center)
            }) {
                // Padlock body
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.20f, bodyTop),
                    size = Size(w * 0.60f, bodyH),
                    cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
                    style = Stroke(width = strokeW),
                )

                // Shackle lifts cleanly and pivots open around right hinge
                val liftY = -h * 0.12f * open
                val swingDeg = -32f * open
                withTransform({
                    translate(left = 0f, top = liftY)
                    rotate(degrees = swingDeg, pivot = Offset(w * 0.70f, bodyTop))
                }) {
                    drawArc(
                        color = tint,
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(w * 0.30f, h * 0.15f),
                        size = Size(w * 0.40f, h * 0.44f),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                    )
                    // Left & right shackle legs down to body top
                    drawLine(
                        color = tint,
                        start = Offset(w * 0.30f, h * 0.37f),
                        end = Offset(w * 0.30f, bodyTop),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = tint,
                        start = Offset(w * 0.70f, h * 0.37f),
                        end = Offset(w * 0.70f, bodyTop),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Canvas(modifier = Modifier.size(16.dp)) {
            val p = checkProgress.value.coerceIn(0f, 1f)
            if (p <= 0.02f) return@Canvas
            val w = size.width
            val h = size.height
            val strokeW = 1.8.dp.toPx()

            val p0 = Offset(w * 0.18f, h * 0.54f)
            val p1 = Offset(w * 0.42f, h * 0.76f)
            val p2 = Offset(w * 0.84f, h * 0.28f)

            val leg1Progress = (p / 0.42f).coerceIn(0f, 1f)
            val leg2Progress = ((p - 0.42f) / 0.58f).coerceIn(0f, 1f)

            val path = Path().apply {
                moveTo(p0.x, p0.y)
                lineTo(
                    p0.x + (p1.x - p0.x) * leg1Progress,
                    p0.y + (p1.y - p0.y) * leg1Progress,
                )
                if (leg2Progress > 0f) {
                    lineTo(
                        p1.x + (p2.x - p1.x) * leg2Progress,
                        p1.y + (p2.y - p1.y) * leg2Progress,
                    )
                }
            }
            drawPath(
                path = path,
                color = UnlockGreen,
                style = Stroke(
                    width = strokeW,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

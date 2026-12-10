package com.rishav.glassui.feature.island

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.core.graphics.get
import kotlinx.coroutines.delay

/**
 * Shared signature micro-animation specs and reusable GPU-first primitives
 * for Part 2 of the iOS Dynamic Island motion overhaul.
 *
 * Every animation settles cleanly to rest (0 FPS at idle) and reads animated
 * state inside `graphicsLayer` / `Canvas` to avoid layout reflows.
 */
object IslandMicroSpecs {
    val iconPopSpring = spring<Float>(
        dampingRatio = 0.58f,
        stiffness = 480f,
    )

    val buttonPressSpring = spring<Float>(
        dampingRatio = 0.55f,
        stiffness = 620f,
    )

    val artBreatheSpring = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = 360f,
    )

    val boltPopSpring = spring<Float>(
        dampingRatio = 0.55f,
        stiffness = 500f,
    )

    val chargingFillTween = tween<Float>(
        durationMillis = 550,
        easing = FastOutSlowInEasing,
    )

    val downloadProgressTween = tween<Float>(
        durationMillis = 320,
        easing = FastOutSlowInEasing,
    )

    val unlockShackleSpring = spring<Float>(
        dampingRatio = 0.58f,
        stiffness = 420f,
    )

    const val PRESS_SCALE_TARGET = 0.82f
    const val ART_PLAYING_SCALE = 1.0f
    const val ART_PAUSED_SCALE = 0.88f
    const val ACCENT_TINT_MS = 450
}

/**
 * Authentic iOS numeric odometer text for live timers, call durations, and percentages.
 * Static punctuation characters remain rock steady; only changing digits animate via
 * a tightly clipped vertical slide + fade.
 */
@Composable
fun RollingDigitsText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val tnumStyle = remember(style) {
        style.copy(fontFeatureSettings = "tnum")
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in text.indices) {
            val ch = text[i]
            val rightSlotKey = text.length - 1 - i
            key(rightSlotKey) {
                if (!ch.isDigit()) {
                    Text(
                        text = ch.toString(),
                        style = tnumStyle,
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                    )
                } else {
                    AnimatedContent(
                        targetState = ch,
                        modifier = Modifier.clipToBounds(),
                        transitionSpec = {
                            (slideInVertically(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                initialOffsetY = { it },
                            ) + fadeIn(tween(180, easing = FastOutSlowInEasing))).togetherWith(
                                slideOutVertically(
                                    animationSpec = tween(140, easing = FastOutSlowInEasing),
                                    targetOffsetY = { -it },
                                ) + fadeOut(tween(140, easing = FastOutSlowInEasing)),
                            ).using(SizeTransform(clip = true))
                        },
                        label = "rollingDigit",
                    ) { digit ->
                        Text(
                            text = digit.toString(),
                            style = tnumStyle,
                            color = color,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tactile iOS press button with GPU-only `0.82f` spring compress and light haptic feedback.
 */
@Composable
fun BouncyIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) IslandMicroSpecs.PRESS_SCALE_TARGET else 1f,
        animationSpec = IslandMicroSpecs.buttonPressSpring,
        label = "bouncyPress",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * One-shot elastic pop-in scale (`0.72f -> 1f`) for freshly shown notification icons
 * and system event glyphs. Settles cleanly to rest at 0 FPS.
 */
@Composable
fun rememberElasticIconPop(key: Any?): State<Float> {
    val scale = remember(key) { Animatable(0.72f) }
    LaunchedEffect(key) {
        scale.snapTo(0.72f)
        scale.animateTo(1.0f, IslandMicroSpecs.iconPopSpring)
    }
    return scale.asState()
}

/**
 * One-shot delayed optical text reveal (`0f -> 1f` after [delayMs]) for GPU-only alpha
 * and `translationY` transitions without layout churn.
 */
@Composable
fun rememberDelayedRevealProgress(
    key: Any?,
    delayMs: Long = 40L,
): State<Float> {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        progress.snapTo(0f)
        if (delayMs > 0L) delay(delayMs)
        progress.animateTo(1.0f, tween(200, easing = FastOutSlowInEasing))
    }
    return progress.asState()
}

/**
 * Zero-dependency pure Kotlin album art accent extractor.
 * Samples an 8x8 grid on an already-downscaled [Bitmap], picks the highest-saturation
 * readable pixel, and boosts contrast cleanly for pure `#000000` AMOLED panels.
 * Intended to be called off the main thread (`Dispatchers.Default`) once per track change.
 */
fun extractVibrantAccent(bitmap: Bitmap?): Color {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0 || bitmap.isRecycled) {
        return Color(0xFF30D158)
    }

    val hsv = FloatArray(3)
    var bestScore = -1f
    var bestH = 0f
    var bestS = 0f
    var bestV = 0f

    val cols = 8
    val rows = 8
    val w = bitmap.width
    val h = bitmap.height

    for (gy in 0 until rows) {
        val py = ((gy + 0.5f) / rows * h).toInt().coerceIn(0, h - 1)
        for (gx in 0 until cols) {
            val px = ((gx + 0.5f) / cols * w).toInt().coerceIn(0, w - 1)
            val pixel = bitmap[px, py]
            if (AndroidColor.alpha(pixel) < 180) continue
            AndroidColor.colorToHSV(pixel, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            // Reject near-black / washed-out / gray samples for chromatic scoring.
            if (sat < 0.22f || value < 0.18f) continue
            val valueWeight = 1f - kotlin.math.abs(value - 0.72f) * 0.5f
            val score = sat * valueWeight
            if (score > bestScore) {
                bestScore = score
                bestH = hsv[0]
                bestS = sat
                bestV = value
            }
        }
    }

    if (bestScore < 0f) {
        return Color.White
    }

    val boostedHsv = floatArrayOf(
        bestH,
        bestS.coerceIn(0.45f, 0.92f),
        bestV.coerceAtLeast(0.82f).coerceAtMost(0.98f),
    )
    return Color(AndroidColor.HSVToColor(boostedHsv))
}

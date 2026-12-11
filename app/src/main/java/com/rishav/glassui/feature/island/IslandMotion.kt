package com.rishav.glassui.feature.island

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

@Immutable
data class IslandTouchPhysics(
    val isPressed: Boolean = false,
    val dragX: Float = 0f,
    val dragY: Float = 0f,
)

/**
 * Calibrated Apple ProMotion 120Hz liquid spring presets.
 */
object IslandMotion {
    const val EXPAND_DAMPING = 0.74f
    const val EXPAND_STIFFNESS = 170f
    const val COLLAPSE_DURATION_MS = 620

    val collapseEasing = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)

    const val PRESS_DOWN_DAMPING = 0.75f
    const val PRESS_DOWN_STIFFNESS = 500f
    const val PRESS_UP_DAMPING = 0.70f
    const val PRESS_UP_STIFFNESS = 260f

    const val VOLUME_DRAG_DAMPING = 0.92f
    const val VOLUME_DRAG_STIFFNESS = 600f

    const val METABALL_DAMPING = 0.65f
    const val METABALL_STIFFNESS = 200f
    const val PULSE_DAMPING = 0.54f
    const val PULSE_STIFFNESS = 290f

    const val MORPH_DAMPING = 0.72f
    const val MORPH_STIFFNESS = 300f
    const val REVEAL_DAMPING = 0.85f
    const val REVEAL_STIFFNESS = 360f

    val expandDpSpring: SpringSpec<Dp> = spring(
        dampingRatio = EXPAND_DAMPING,
        stiffness = EXPAND_STIFFNESS,
        visibilityThreshold = 0.005.dp,
    )

    val collapseDpSpec: FiniteAnimationSpec<Dp> = tween(
        durationMillis = COLLAPSE_DURATION_MS,
        easing = collapseEasing,
    )

    val pressDownSpring: SpringSpec<Float> = spring(
        dampingRatio = PRESS_DOWN_DAMPING,
        stiffness = PRESS_DOWN_STIFFNESS,
    )

    val pressUpSpring: SpringSpec<Float> = spring(
        dampingRatio = PRESS_UP_DAMPING,
        stiffness = PRESS_UP_STIFFNESS,
    )

    val volumeDragSpring: SpringSpec<Float> = spring(
        dampingRatio = VOLUME_DRAG_DAMPING,
        stiffness = VOLUME_DRAG_STIFFNESS,
        visibilityThreshold = 0.005f,
    )

    val jellySpring: SpringSpec<Float> = spring(
        dampingRatio = 0.52f,
        stiffness = 520f,
    )

    val pulseSpring: SpringSpec<Float> = spring(
        dampingRatio = PULSE_DAMPING,
        stiffness = PULSE_STIFFNESS,
    )

    fun stiffnessScale(animationSpeed: String): Float = when (animationSpeed) {
        IslandConfig.ANIMATION_SPEED_SNAPPY -> 1.18f
        IslandConfig.ANIMATION_SPEED_FLUID -> 0.80f
        else -> 1.0f
    }

    fun expandWidthDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = EXPAND_DAMPING,
            stiffness = EXPAND_STIFFNESS * stiffnessScale(animationSpeed),
            visibilityThreshold = 0.005.dp,
        )

    fun expandHeightDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = EXPAND_DAMPING,
            stiffness = EXPAND_STIFFNESS * stiffnessScale(animationSpeed),
            visibilityThreshold = 0.005.dp,
        )

    fun expandCornerDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = EXPAND_DAMPING,
            stiffness = EXPAND_STIFFNESS * stiffnessScale(animationSpeed),
            visibilityThreshold = 0.005.dp,
        )

    fun collapseWidthDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): FiniteAnimationSpec<Dp> =
        tween(
            durationMillis = COLLAPSE_DURATION_MS,
            easing = collapseEasing,
        )

    fun collapseHeightDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): FiniteAnimationSpec<Dp> =
        tween(
            durationMillis = COLLAPSE_DURATION_MS,
            easing = collapseEasing,
        )

    fun collapseCornerDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): FiniteAnimationSpec<Dp> =
        tween(
            durationMillis = COLLAPSE_DURATION_MS,
            easing = collapseEasing,
        )

    fun metaballSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Float> =
        spring(
            dampingRatio = METABALL_DAMPING,
            stiffness = METABALL_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun pulseSpring(animationSpeed: String): SpringSpec<Float> =
        spring(
            dampingRatio = PULSE_DAMPING,
            stiffness = PULSE_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun morphFloatSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Float> =
        spring(
            dampingRatio = MORPH_DAMPING,
            stiffness = MORPH_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun collapseFloatSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): FiniteAnimationSpec<Float> =
        tween(
            durationMillis = COLLAPSE_DURATION_MS,
            easing = collapseEasing,
        )

    fun revealFloatSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Float> =
        spring(
            dampingRatio = REVEAL_DAMPING,
            stiffness = REVEAL_STIFFNESS * stiffnessScale(animationSpeed),
            visibilityThreshold = 0.005f,
        )

    fun revealIntOffsetSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<IntOffset> =
        spring(
            dampingRatio = REVEAL_DAMPING,
            stiffness = REVEAL_STIFFNESS * stiffnessScale(animationSpeed),
        )
}

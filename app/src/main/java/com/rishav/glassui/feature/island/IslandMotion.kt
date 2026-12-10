package com.rishav.glassui.feature.island

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

@Immutable
data class IslandTouchPhysics(
    val isPressed: Boolean = false,
    val dragX: Float = 0f,
    val dragY: Float = 0f,
)

/**
 * Calibrated iOS asymmetric liquid spring motion presets scaled by the animation speed preference.
 */
object IslandMotion {
    const val EXPAND_WIDTH_DAMPING = 0.66f
    const val EXPAND_WIDTH_STIFFNESS = 275f
    const val EXPAND_HEIGHT_DAMPING = 0.68f
    const val EXPAND_HEIGHT_STIFFNESS = 220f
    const val EXPAND_CORNER_DAMPING = 0.74f
    const val EXPAND_CORNER_STIFFNESS = 250f

    const val COLLAPSE_WIDTH_DAMPING = 0.66f
    const val COLLAPSE_WIDTH_STIFFNESS = 195f
    const val COLLAPSE_HEIGHT_DAMPING = 0.70f
    const val COLLAPSE_HEIGHT_STIFFNESS = 245f
    const val COLLAPSE_CORNER_DAMPING = 0.72f
    const val COLLAPSE_CORNER_STIFFNESS = 225f

    const val METABALL_DAMPING = 0.65f
    const val METABALL_STIFFNESS = 200f
    const val PULSE_DAMPING = 0.54f
    const val PULSE_STIFFNESS = 290f

    const val MORPH_DAMPING = 0.72f
    const val MORPH_STIFFNESS = 300f
    const val REVEAL_DAMPING = 0.85f
    const val REVEAL_STIFFNESS = 360f
    const val COLLAPSE_DAMPING = 0.82f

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
            dampingRatio = EXPAND_WIDTH_DAMPING,
            stiffness = EXPAND_WIDTH_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun expandHeightDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = EXPAND_HEIGHT_DAMPING,
            stiffness = EXPAND_HEIGHT_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun expandCornerDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = EXPAND_CORNER_DAMPING,
            stiffness = EXPAND_CORNER_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun collapseWidthDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = COLLAPSE_WIDTH_DAMPING,
            stiffness = COLLAPSE_WIDTH_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun collapseHeightDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = COLLAPSE_HEIGHT_DAMPING,
            stiffness = COLLAPSE_HEIGHT_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun collapseCornerDpSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Dp> =
        spring(
            dampingRatio = COLLAPSE_CORNER_DAMPING,
            stiffness = COLLAPSE_CORNER_STIFFNESS * stiffnessScale(animationSpeed),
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

    fun collapseFloatSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Float> =
        spring(
            dampingRatio = COLLAPSE_DAMPING,
            stiffness = COLLAPSE_CORNER_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun revealFloatSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<Float> =
        spring(
            dampingRatio = REVEAL_DAMPING,
            stiffness = REVEAL_STIFFNESS * stiffnessScale(animationSpeed),
        )

    fun revealIntOffsetSpring(animationSpeed: String = IslandConfig.DEFAULT_ANIMATION_SPEED): SpringSpec<IntOffset> =
        spring(
            dampingRatio = REVEAL_DAMPING,
            stiffness = REVEAL_STIFFNESS * stiffnessScale(animationSpeed),
        )
}

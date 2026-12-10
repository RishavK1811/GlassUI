package com.rishav.glassui.feature.island

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.pow

private const val METABALL_MIN_ACTIVE = 0.02f
private const val METABALL_SNAP_THRESHOLD = 0.90f

/**
 * Lightweight GPU Canvas liquid neck connecting the main collapsed pill to the companion split bubble.
 * Reads separation lazily in DrawScope (zero recompositions) and draws nothing once settled.
 */
@Composable
internal fun MetaballBridge(
    separationProvider: () -> Float,
    mainRightXProvider: () -> Float,
    mainRadiusPxProvider: () -> Float,
    bubbleCenterXProvider: () -> Float,
    bubbleRadiusPxProvider: () -> Float,
    modifier: Modifier = Modifier,
    bubbleOnLeft: Boolean = false,
    mainLeftXProvider: () -> Float = { 0f },
) {
    val bridgePath = remember { Path() }

    Canvas(modifier = modifier) {
        val separation = separationProvider()
        if (separation !in METABALL_MIN_ACTIVE..METABALL_SNAP_THRESHOLD) {
            return@Canvas
        }

        val r1 = mainRadiusPxProvider().coerceAtLeast(1f)
        val r2 = bubbleRadiusPxProvider().coerceAtLeast(1f)
        val centerY = size.height * 0.5f
        val snapT = ((separation - METABALL_MIN_ACTIVE) / (METABALL_SNAP_THRESHOLD - METABALL_MIN_ACTIVE))
            .coerceIn(0f, 1f)
        val spreadFactor = 1f - 0.34f * snapT
        val liquidTension = (1f - snapT).coerceIn(0f, 1f).pow(1.12f)

        val leftX: Float
        val rightX: Float
        val leftHalfH: Float
        val rightHalfH: Float
        val waistHalfH: Float
        if (bubbleOnLeft) {
            val c1x = (mainLeftXProvider() + r1).coerceAtLeast(0f)
            val c2x = bubbleCenterXProvider()
            if (c1x <= c2x + 1f) return@Canvas
            leftX = c2x + r2 * 0.18f
            rightX = (c1x - r1 * 0.18f).coerceAtLeast(leftX + 1f)
            leftHalfH = r2 * spreadFactor
            rightHalfH = r1 * spreadFactor
            waistHalfH = minOf(r1, r2) * 0.92f * liquidTension
        } else {
            val c1x = (mainRightXProvider() - r1).coerceAtLeast(0f)
            val c2x = bubbleCenterXProvider()
            if (c2x <= c1x + 1f) return@Canvas
            leftX = c1x + r1 * 0.18f
            rightX = (c2x - r2 * 0.18f).coerceAtLeast(leftX + 1f)
            leftHalfH = r1 * spreadFactor
            rightHalfH = r2 * spreadFactor
            waistHalfH = minOf(r1, r2) * 0.92f * liquidTension
        }

        val midX = (leftX + rightX) * 0.5f
        val topLeftY = centerY - leftHalfH
        val topRightY = centerY - rightHalfH
        val bottomLeftY = centerY + leftHalfH
        val bottomRightY = centerY + rightHalfH
        val topWaistY = centerY - waistHalfH
        val bottomWaistY = centerY + waistHalfH

        val leftCtrlX = leftX + (midX - leftX) * 0.58f
        val rightCtrlX = midX + (rightX - midX) * 0.42f

        bridgePath.reset()
        bridgePath.moveTo(leftX, topLeftY)
        bridgePath.cubicTo(
            leftCtrlX, topLeftY,
            leftCtrlX, topWaistY,
            midX, topWaistY,
        )
        bridgePath.cubicTo(
            rightCtrlX, topWaistY,
            rightCtrlX, topRightY,
            rightX, topRightY,
        )
        bridgePath.lineTo(rightX, bottomRightY)
        bridgePath.cubicTo(
            rightCtrlX, bottomRightY,
            rightCtrlX, bottomWaistY,
            midX, bottomWaistY,
        )
        bridgePath.cubicTo(
            leftCtrlX, bottomWaistY,
            leftCtrlX, bottomLeftY,
            leftX, bottomLeftY,
        )
        bridgePath.close()

        drawPath(path = bridgePath, color = Color.Black)
    }
}

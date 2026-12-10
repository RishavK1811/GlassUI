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
    isVertical: Boolean = false,
    mainBottomYProvider: () -> Float = { 0f },
    bubbleCenterYProvider: () -> Float = { 0f },
) {
    val bridgePath = remember { Path() }

    Canvas(modifier = modifier) {
        val separation = separationProvider()
        if (separation !in METABALL_MIN_ACTIVE..METABALL_SNAP_THRESHOLD) {
            return@Canvas
        }

        val r1 = mainRadiusPxProvider().coerceAtLeast(1f)
        val r2 = bubbleRadiusPxProvider().coerceAtLeast(1f)
        val snapT = ((separation - METABALL_MIN_ACTIVE) / (METABALL_SNAP_THRESHOLD - METABALL_MIN_ACTIVE))
            .coerceIn(0f, 1f)
        val spreadFactor = 1f - 0.34f * snapT
        val liquidTension = (1f - snapT).coerceIn(0f, 1f).pow(1.12f)
        val waistHalf = minOf(r1, r2) * 0.92f * liquidTension
        val leftHalf = r1 * spreadFactor
        val rightHalf = r2 * spreadFactor

        bridgePath.reset()
        if (isVertical) {
            val c1y = (mainBottomYProvider() - r1).coerceAtLeast(0f)
            val c2y = bubbleCenterYProvider()
            if (c2y <= c1y + 1f) return@Canvas

            val centerX = size.width * 0.5f
            val topY = c1y + r1 * 0.18f
            val bottomY = (c2y - r2 * 0.18f).coerceAtLeast(topY + 1f)
            val midY = (topY + bottomY) * 0.5f

            val topLeftX = centerX - leftHalf
            val topRightX = centerX + leftHalf
            val bottomLeftX = centerX - rightHalf
            val bottomRightX = centerX + rightHalf
            val waistLeftX = centerX - waistHalf
            val waistRightX = centerX + waistHalf

            val topCtrlY = topY + (midY - topY) * 0.58f
            val bottomCtrlY = midY + (bottomY - midY) * 0.42f

            bridgePath.moveTo(topLeftX, topY)
            bridgePath.cubicTo(
                topLeftX, topCtrlY,
                waistLeftX, topCtrlY,
                waistLeftX, midY,
            )
            bridgePath.cubicTo(
                waistLeftX, bottomCtrlY,
                bottomLeftX, bottomCtrlY,
                bottomLeftX, bottomY,
            )
            bridgePath.lineTo(bottomRightX, bottomY)
            bridgePath.cubicTo(
                bottomRightX, bottomCtrlY,
                waistRightX, bottomCtrlY,
                waistRightX, midY,
            )
            bridgePath.cubicTo(
                waistRightX, topCtrlY,
                topRightX, topCtrlY,
                topRightX, topY,
            )
        } else {
            val c1x = (mainRightXProvider() - r1).coerceAtLeast(0f)
            val c2x = bubbleCenterXProvider()
            if (c2x <= c1x + 1f) return@Canvas

            val centerY = size.height * 0.5f
            val leftX = c1x + r1 * 0.18f
            val rightX = (c2x - r2 * 0.18f).coerceAtLeast(leftX + 1f)
            val midX = (leftX + rightX) * 0.5f

            val topLeftY = centerY - leftHalf
            val topRightY = centerY - rightHalf
            val bottomLeftY = centerY + leftHalf
            val bottomRightY = centerY + rightHalf
            val topWaistY = centerY - waistHalf
            val bottomWaistY = centerY + waistHalf

            val leftCtrlX = leftX + (midX - leftX) * 0.58f
            val rightCtrlX = midX + (rightX - midX) * 0.42f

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
        }
        bridgePath.close()

        drawPath(path = bridgePath, color = Color.Black)
    }
}

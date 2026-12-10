package com.rishav.glassui.core.glass

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

enum class PillMorphState {
    HIDDEN,
    COMPACT_IDLE,
    COMPACT_IDLE_WIDGET,
    COMPACT_MEDIA,
    COMPACT_NOTIFICATION,
    COMPACT_LIVE,
    COMPACT_SYSTEM_EVENT,
    COMPACT_UNLOCK,
    COMPACT_CHARGING,
    EXPANDED_IDLE,
    EXPANDED_IDLE_WIDGET,
    EXPANDED_MEDIA,
    EXPANDED_NOTIFICATION,
    EXPANDED_LIVE,
    EXPANDED_SYSTEM_EVENT;

    val isExpanded: Boolean
        get() = this == EXPANDED_IDLE ||
            this == EXPANDED_IDLE_WIDGET ||
            this == EXPANDED_MEDIA ||
            this == EXPANDED_NOTIFICATION ||
            this == EXPANDED_LIVE ||
            this == EXPANDED_SYSTEM_EVENT
}

private val DefaultExpandWidthDpSpring = spring<Dp>(dampingRatio = 0.66f, stiffness = 275f)
private val DefaultExpandHeightDpSpring = spring<Dp>(dampingRatio = 0.68f, stiffness = 220f)
private val DefaultExpandCornerDpSpring = spring<Dp>(dampingRatio = 0.74f, stiffness = 250f)
private val DefaultCollapseWidthDpSpring = spring<Dp>(dampingRatio = 0.66f, stiffness = 195f)
private val DefaultCollapseHeightDpSpring = spring<Dp>(dampingRatio = 0.70f, stiffness = 245f)
private val DefaultCollapseCornerDpSpring = spring<Dp>(dampingRatio = 0.72f, stiffness = 225f)
private val DefaultCollapseFloatSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 225f)
private val DefaultRevealFloatSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 360f)

@Composable
fun GlassPill(
    morphState: PillMorphState,
    collapsedWidth: Dp,
    collapsedHeight: Dp,
    expandedWidth: Dp,
    expandedHeight: Dp,
    expandedCornerRadius: Dp,
    canSwipeHorizontal: Boolean,
    onClick: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit = {},
    onHorizontalSwipe: (totalDragX: Float) -> Unit,
    modifier: Modifier = Modifier,
    expandWidthDpSpec: FiniteAnimationSpec<Dp> = DefaultExpandWidthDpSpring,
    expandHeightDpSpec: FiniteAnimationSpec<Dp> = DefaultExpandHeightDpSpring,
    expandCornerDpSpec: FiniteAnimationSpec<Dp> = DefaultExpandCornerDpSpring,
    collapseWidthDpSpec: FiniteAnimationSpec<Dp> = DefaultCollapseWidthDpSpring,
    collapseHeightDpSpec: FiniteAnimationSpec<Dp> = DefaultCollapseHeightDpSpring,
    collapseCornerDpSpec: FiniteAnimationSpec<Dp> = DefaultCollapseCornerDpSpring,
    collapseFloatSpec: FiniteAnimationSpec<Float> = DefaultCollapseFloatSpring,
    revealFloatSpec: FiniteAnimationSpec<Float> = DefaultRevealFloatSpring,
    pressScaleXProvider: () -> Float = { 1f },
    pressScaleYProvider: () -> Float = { 1f },
    pullXProvider: () -> Float = { 0f },
    pullYProvider: () -> Float = { 0f },
    contentTransformOrigin: TransformOrigin = TransformOrigin(0.5f, 0.0f),
    collapsedContent: @Composable BoxScope.() -> Unit,
    expandedContent: @Composable BoxScope.() -> Unit,
) {
    val isTargetExpanded = morphState.isExpanded
    val targetWidth = when {
        morphState == PillMorphState.HIDDEN -> 0.dp
        isTargetExpanded -> expandedWidth
        else -> collapsedWidth
    }
    val targetHeight = when {
        morphState == PillMorphState.HIDDEN -> 0.dp
        isTargetExpanded -> expandedHeight
        else -> collapsedHeight
    }
    val targetCorner = when {
        morphState == PillMorphState.HIDDEN -> 0.dp
        isTargetExpanded -> expandedCornerRadius
        else -> minOf(collapsedWidth, collapsedHeight) / 2f
    }

    var prevTargetWidth by remember { mutableStateOf(targetWidth) }
    var prevTargetHeight by remember { mutableStateOf(targetHeight) }
    var prevTargetCorner by remember { mutableStateOf(targetCorner) }
    var lastWidthGrowing by remember { mutableStateOf(isTargetExpanded) }
    var lastHeightGrowing by remember { mutableStateOf(isTargetExpanded) }
    var lastCornerGrowing by remember { mutableStateOf(isTargetExpanded) }
    val widthGrowing = when {
        isTargetExpanded -> true
        targetWidth != prevTargetWidth -> targetWidth > prevTargetWidth
        else -> lastWidthGrowing
    }
    val heightGrowing = when {
        isTargetExpanded -> true
        targetHeight != prevTargetHeight -> targetHeight > prevTargetHeight
        else -> lastHeightGrowing
    }
    val cornerGrowing = when {
        isTargetExpanded -> true
        targetCorner != prevTargetCorner -> targetCorner > prevTargetCorner
        else -> lastCornerGrowing
    }
    SideEffect {
        prevTargetWidth = targetWidth
        prevTargetHeight = targetHeight
        prevTargetCorner = targetCorner
        lastWidthGrowing = widthGrowing
        lastHeightGrowing = heightGrowing
        lastCornerGrowing = cornerGrowing
    }

    val widthState = animateDpAsState(
        targetValue = targetWidth,
        animationSpec = if (widthGrowing) expandWidthDpSpec else collapseWidthDpSpec,
        label = "pillWidth",
    )
    val heightState = animateDpAsState(
        targetValue = targetHeight,
        animationSpec = if (heightGrowing) expandHeightDpSpec else collapseHeightDpSpec,
        label = "pillHeight",
    )
    val cornerState = animateDpAsState(
        targetValue = targetCorner,
        animationSpec = if (cornerGrowing) expandCornerDpSpec else collapseCornerDpSpec,
        label = "pillCorner",
    )
    val visibilityAlphaState = animateFloatAsState(
        targetValue = if (morphState == PillMorphState.HIDDEN) 0f else 1f,
        animationSpec = if (morphState != PillMorphState.HIDDEN) {
            tween(durationMillis = 100, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 130, delayMillis = 270, easing = FastOutLinearInEasing)
        },
        label = "pillVis",
    )
    val rimAlphaState = animateFloatAsState(
        targetValue = if (isTargetExpanded) 0.10f else 0.04f,
        animationSpec = if (isTargetExpanded) revealFloatSpec else collapseFloatSpec,
        label = "pillSpecularRim",
    )

    // Authentic iOS optical staging: outgoing implodes upward smoothly over 170ms; incoming settles with 45ms stagger.
    val collapsedOpticalState = animateFloatAsState(
        targetValue = if (isTargetExpanded) 0f else 1f,
        animationSpec = if (isTargetExpanded) {
            tween(durationMillis = 110, easing = FastOutLinearInEasing)
        } else {
            tween(durationMillis = 220, delayMillis = 60, easing = FastOutSlowInEasing)
        },
        label = "pillCollapsedOptical",
    )
    val expandedOpticalState = animateFloatAsState(
        targetValue = if (isTargetExpanded) 1f else 0f,
        animationSpec = if (isTargetExpanded) {
            tween(durationMillis = 220, delayMillis = 45, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 170, easing = FastOutSlowInEasing)
        },
        label = "pillExpandedOptical",
    )

    val isSettledHidden by remember(morphState) {
        derivedStateOf {
            morphState == PillMorphState.HIDDEN &&
                widthState.value < 2.dp &&
                heightState.value < 2.dp &&
                visibilityAlphaState.value <= 0.01f
        }
    }
    if (isSettledHidden) return

    val showCollapsedSlot by remember(isTargetExpanded) {
        derivedStateOf { !isTargetExpanded || collapsedOpticalState.value > 0.01f }
    }
    val showExpandedSlot by remember(isTargetExpanded) {
        derivedStateOf { isTargetExpanded || expandedOpticalState.value > 0.01f }
    }

    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 36.dp.toPx() }
    val revealOffsetPx = with(density) { 10.dp.toPx() }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .layout { measurable, _ ->
                val wPx = widthState.value.roundToPx().coerceAtLeast(1)
                val hPx = heightState.value.roundToPx().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(wPx, hPx))
                layout(wPx, hPx) {
                    placeable.placeRelative(0, 0)
                }
            }
            .graphicsLayer {
                val px = pullXProvider()
                val py = pullYProvider()
                transformOrigin = TransformOrigin(0.5f, 0.0f)
                translationX = px
                translationY = py
                scaleX = pressScaleXProvider() + abs(px) * 0.0025f
                scaleY = pressScaleYProvider() + abs(py) * 0.003f
                alpha = visibilityAlphaState.value.coerceIn(0f, 1f)
                clip = true
                shape = RoundedCornerShape(cornerState.value.coerceAtLeast(0.dp))
            }
            .background(Color.Black)
            .drawWithCache {
                val strokePx = 0.5.dp.toPx()
                onDrawWithContent {
                    drawContent()
                    val rimAlpha = rimAlphaState.value.coerceIn(0f, 0.12f)
                    if (rimAlpha > 0.005f) {
                        val r = cornerState.value.coerceAtLeast(0.dp).toPx()
                        drawRoundRect(
                            color = Color.White.copy(alpha = rimAlpha),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = strokePx),
                        )
                    }
                }
            }
            .let { mod ->
                if (!isTargetExpanded) return@let mod
                mod
                    .pointerInput(morphState) {
                        var dragY = 0f
                        var fired = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragY = 0f
                                fired = false
                            },
                            onVerticalDrag = { _, dragAmount ->
                                dragY += dragAmount
                                if (!fired && dragY < -swipeThresholdPx) {
                                    fired = true
                                    onSwipeUp()
                                } else if (!fired && dragY > swipeThresholdPx) {
                                    fired = true
                                    onSwipeDown()
                                }
                            },
                        )
                    }
                    .let { hMod ->
                        if (!canSwipeHorizontal) return@let hMod
                        hMod.pointerInput(morphState, canSwipeHorizontal) {
                            var totalDragX = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { totalDragX = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    totalDragX += dragAmount
                                },
                                onDragEnd = {
                                    if (abs(totalDragX) > swipeThresholdPx) {
                                        onHorizontalSwipe(totalDragX)
                                    }
                                    totalDragX = 0f
                                },
                                onDragCancel = { totalDragX = 0f },
                            )
                        }
                    }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (showCollapsedSlot) {
            Box(
                modifier = Modifier
                    .requiredWidth(collapsedWidth)
                    .requiredSize(width = collapsedWidth, height = collapsedHeight)
                    .graphicsLayer {
                        val p = collapsedOpticalState.value.coerceIn(0f, 1f)
                        alpha = p
                        val s = if (isTargetExpanded) 0.90f + 0.10f * p else 0.92f + 0.08f * p
                        scaleX = s
                        scaleY = s
                        translationY = -(1f - p) * (revealOffsetPx * 0.35f)
                    },
                content = collapsedContent,
            )
        }

        if (showExpandedSlot) {
            Box(
                modifier = Modifier
                    .requiredWidth(expandedWidth)
                    .requiredSize(width = expandedWidth, height = expandedHeight)
                    .graphicsLayer {
                        val p = expandedOpticalState.value.coerceIn(0f, 1f)
                        alpha = p
                        transformOrigin = contentTransformOrigin
                        val s = if (isTargetExpanded) 0.92f + 0.08f * p else 0.85f + 0.15f * p
                        scaleX = s
                        scaleY = s
                        translationY = if (isTargetExpanded) (1f - p) * revealOffsetPx else 0f
                    },
                content = expandedContent,
            )
        }
    }
}

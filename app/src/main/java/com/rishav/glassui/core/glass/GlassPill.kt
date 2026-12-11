package com.rishav.glassui.core.glass

import android.view.Surface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.rishav.glassui.feature.island.IslandAnchorEdge
import com.rishav.glassui.feature.island.IslandMotion
import com.rishav.glassui.feature.island.IslandPreferences
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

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

private val CollapseEasing = CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)

private val DefaultExpandDpSpec = spring<Dp>(
    dampingRatio = 0.74f,
    stiffness = 170f,
    visibilityThreshold = 0.005.dp,
)

private val DefaultCollapseDpSpec = tween<Dp>(
    durationMillis = 620,
    easing = CollapseEasing,
)

private val DefaultCollapseFloatSpec = tween<Float>(
    durationMillis = 620,
    easing = CollapseEasing,
)

private val DefaultRevealFloatSpec = spring<Float>(
    dampingRatio = 0.74f,
    stiffness = 170f,
    visibilityThreshold = 0.005f,
)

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
    customCornerRadiusDp: Dp? = null,
    autoCornerRadius: Boolean = true,
    collapsedShiftXDp: Dp = 0.dp,
    collapsedShiftYDp: Dp = 0.dp,
    expandedShiftXDp: Dp = 0.dp,
    expandedShiftYDp: Dp = 0.dp,
    applySlotOpticalGraphics: Boolean = true,
    isVerticalSidePill: Boolean = false,
    anchorEdge: IslandAnchorEdge = IslandAnchorEdge.TOP_CENTER,
    displayRotation: Int = Surface.ROTATION_0,
    landscapePositionMode: String = IslandPreferences.DEFAULT_LANDSCAPE_POSITION_MODE,
    onCollapseAnimationSettled: () -> Unit = {},
    expandWidthDpSpec: FiniteAnimationSpec<Dp> = DefaultExpandDpSpec,
    expandHeightDpSpec: FiniteAnimationSpec<Dp> = DefaultExpandDpSpec,
    expandCornerDpSpec: FiniteAnimationSpec<Dp> = DefaultExpandDpSpec,
    collapseWidthDpSpec: FiniteAnimationSpec<Dp> = DefaultCollapseDpSpec,
    collapseHeightDpSpec: FiniteAnimationSpec<Dp> = DefaultCollapseDpSpec,
    collapseCornerDpSpec: FiniteAnimationSpec<Dp> = DefaultCollapseDpSpec,
    collapseFloatSpec: FiniteAnimationSpec<Float> = DefaultCollapseFloatSpec,
    revealFloatSpec: FiniteAnimationSpec<Float> = DefaultRevealFloatSpec,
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
        isTargetExpanded -> if (!autoCornerRadius && customCornerRadiusDp != null) {
            customCornerRadiusDp
        } else {
            expandedCornerRadius.coerceAtLeast(42.dp)
        }
        else -> if (!autoCornerRadius && customCornerRadiusDp != null) {
            customCornerRadiusDp.coerceAtMost(minOf(collapsedWidth, collapsedHeight) / 2f)
        } else {
            minOf(collapsedWidth, collapsedHeight) / 2f
        }
    }
    val targetShiftX = if (isTargetExpanded) expandedShiftXDp else collapsedShiftXDp
    val targetShiftY = if (isTargetExpanded) expandedShiftYDp else collapsedShiftYDp

    val widthState = remember { Animatable(targetWidth, Dp.VectorConverter) }
    val heightState = remember { Animatable(targetHeight, Dp.VectorConverter) }
    val cornerState = remember { Animatable(targetCorner, Dp.VectorConverter) }
    val animatedShiftXState = remember { Animatable(targetShiftX, Dp.VectorConverter) }
    val animatedShiftYState = remember { Animatable(targetShiftY, Dp.VectorConverter) }

    val onCollapseSettledState = rememberUpdatedState(onCollapseAnimationSettled)
    LaunchedEffect(targetWidth, targetHeight, targetCorner, targetShiftX, targetShiftY, isTargetExpanded) {
        val widthGrowing = isTargetExpanded || targetWidth > widthState.value + 0.1.dp
        val heightGrowing = isTargetExpanded || targetHeight > heightState.value + 0.1.dp
        val cornerGrowing = isTargetExpanded || targetCorner > cornerState.value + 0.1.dp
        val anyShrinking = targetWidth < widthState.value - 0.1.dp ||
            targetHeight < heightState.value - 0.1.dp
        val isCollapsingMotion = !isTargetExpanded && (
            anyShrinking ||
                (!widthGrowing && !heightGrowing)
            )

        val widthSpec = if (widthGrowing) expandWidthDpSpec else collapseWidthDpSpec
        val heightSpec = if (heightGrowing) expandHeightDpSpec else collapseHeightDpSpec
        val cornerSpec = if (cornerGrowing) expandCornerDpSpec else collapseCornerDpSpec
        val shiftSpec = if (isCollapsingMotion) {
            collapseWidthDpSpec
        } else {
            expandWidthDpSpec
        }

        coroutineScope {
            launch {
                if (widthState.value != targetWidth) {
                    widthState.animateTo(targetWidth, animationSpec = widthSpec)
                }
            }
            launch {
                if (heightState.value != targetHeight) {
                    heightState.animateTo(targetHeight, animationSpec = heightSpec)
                }
            }
            launch {
                if (cornerState.value != targetCorner) {
                    cornerState.animateTo(targetCorner, animationSpec = cornerSpec)
                }
            }
            launch {
                if (animatedShiftXState.value != targetShiftX) {
                    animatedShiftXState.animateTo(targetShiftX, animationSpec = shiftSpec)
                }
            }
            launch {
                if (animatedShiftYState.value != targetShiftY) {
                    animatedShiftYState.animateTo(targetShiftY, animationSpec = shiftSpec)
                }
            }
        }

        if (!isTargetExpanded || anyShrinking) {
            onCollapseSettledState.value()
        }
    }

    val visibilityAlphaState = animateFloatAsState(
        targetValue = if (morphState == PillMorphState.HIDDEN) 0f else 1f,
        animationSpec = if (morphState != PillMorphState.HIDDEN) {
            tween(durationMillis = 100, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 130, delayMillis = 270, easing = FastOutLinearInEasing)
        },
        label = "pillVis",
    )

    // Content slot lifecycle & optical cross-fade: wait 55ms then 220ms in on open; 180ms out on close.
    val collapsedOpticalState = animateFloatAsState(
        targetValue = if (isTargetExpanded) 0f else 1f,
        animationSpec = if (isTargetExpanded) {
            tween(durationMillis = 180, easing = FastOutLinearInEasing)
        } else {
            tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing)
        },
        label = "pillCollapsedOptical",
    )
    val expandedOpticalState = animateFloatAsState(
        targetValue = if (isTargetExpanded) 1f else 0f,
        animationSpec = if (isTargetExpanded) {
            tween(durationMillis = 220, delayMillis = 55, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 180, easing = FastOutLinearInEasing)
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
        derivedStateOf { !isTargetExpanded || collapsedOpticalState.value > 0.001f }
    }
    val showExpandedSlot by remember(isTargetExpanded) {
        derivedStateOf { isTargetExpanded || expandedOpticalState.value > 0.001f }
    }

    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 36.dp.toPx() }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1.0f,
        animationSpec = if (isPressed) {
            IslandMotion.pressDownSpring
        } else {
            IslandMotion.pressUpSpring
        },
        label = "pillPressScale",
    )

    val dynamicRoundedShape = remember {
        object : Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: LayoutDirection,
                density: Density,
            ): Outline {
                val maxCornerDp = minOf(widthState.value.value, heightState.value.value) / 2f
                val clampedCornerDp = cornerState.value.value.coerceIn(0f, maxCornerDp.coerceAtLeast(0f))
                val radiusPx = with(density) { clampedCornerDp.dp.toPx() }
                    .coerceIn(0f, minOf(size.width, size.height) / 2f)
                return Outline.Rounded(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    ),
                )
            }
        }
    }

    val rootAlignment = when {
        isVerticalSidePill && anchorEdge == IslandAnchorEdge.LEFT_CUTOUT -> Alignment.CenterStart
        isVerticalSidePill && anchorEdge == IslandAnchorEdge.RIGHT_CUTOUT -> Alignment.CenterEnd
        else -> Alignment.TopCenter
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = rootAlignment,
    ) {
        Box(
            modifier = modifier
                .layout { measurable, _ ->
                    val wPx = widthState.value.roundToPx().coerceAtLeast(0)
                    val hPx = heightState.value.roundToPx().coerceAtLeast(0)
                    val placeable = measurable.measure(Constraints.fixed(wPx, hPx))
                    layout(wPx, hPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .graphicsLayer {
                    val px = pullXProvider()
                    val py = pullYProvider()
                    val shiftX = animatedShiftXState.value.toPx()
                    val shiftY = animatedShiftYState.value.toPx()
                    rotationZ = 0f
                    transformOrigin = contentTransformOrigin
                    translationX = px + shiftX
                    translationY = py + shiftY
                    scaleX = pressScale * pressScaleXProvider() + abs(px) * 0.0025f
                    scaleY = pressScale * pressScaleYProvider() + abs(py) * 0.003f
                    alpha = visibilityAlphaState.value.coerceIn(0f, 1f)
                    clip = true
                    shape = dynamicRoundedShape
                }
                .background(Color.Black, dynamicRoundedShape)
                .drawWithCache {
                    val strokePx = 0.8.dp.toPx()
                    val halfStroke = strokePx * 0.5f
                    onDrawWithContent {
                        drawContent()
                        if (size.width >= 1f && size.height >= 1f) {
                            val maxCornerDp = minOf(widthState.value.value, heightState.value.value) / 2f
                            val clampedCornerDp = cornerState.value.value.coerceIn(0f, maxCornerDp.coerceAtLeast(0f))
                            val r = clampedCornerDp.dp.toPx().coerceIn(0f, minOf(size.width, size.height) / 2f)
                            val insetR = (r - halfStroke).coerceAtLeast(0f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.14f),
                                topLeft = Offset(halfStroke, halfStroke),
                                size = Size(
                                    width = (size.width - strokePx).coerceAtLeast(0f),
                                    height = (size.height - strokePx).coerceAtLeast(0f),
                                ),
                                cornerRadius = CornerRadius(insetR, insetR),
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
                .let { mod ->
                    if (morphState == PillMorphState.COMPACT_SYSTEM_EVENT || morphState == PillMorphState.EXPANDED_SYSTEM_EVENT) {
                        mod
                    } else {
                        mod.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (showCollapsedSlot) {
                Box(
                    modifier = Modifier
                        .requiredWidth(collapsedWidth)
                        .requiredSize(width = collapsedWidth, height = collapsedHeight)
                        .then(
                            if (applySlotOpticalGraphics) {
                                Modifier.graphicsLayer {
                                    val p = collapsedOpticalState.value.coerceIn(0f, 1f)
                                    alpha = p
                                    val s = 0.88f + 0.12f * p
                                    scaleX = s
                                    scaleY = s
                                }
                            } else {
                                Modifier
                            },
                        ),
                    content = collapsedContent,
                )
            }

            if (showExpandedSlot) {
                Box(
                    modifier = Modifier
                        .requiredWidth(expandedWidth)
                        .requiredSize(width = expandedWidth, height = expandedHeight)
                        .then(
                            if (applySlotOpticalGraphics) {
                                Modifier.graphicsLayer {
                                    val p = expandedOpticalState.value.coerceIn(0f, 1f)
                                    alpha = p
                                    transformOrigin = contentTransformOrigin
                                    val s = 0.88f + 0.12f * p
                                    scaleX = s
                                    scaleY = s
                                }
                            } else {
                                Modifier
                            },
                        ),
                    content = expandedContent,
                )
            }
        }
    }
}

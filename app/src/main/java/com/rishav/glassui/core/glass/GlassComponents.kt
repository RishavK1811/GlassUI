package com.rishav.glassui.core.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rishav.glassui.ui.theme.AppleColors
import kotlin.math.roundToInt

private val GroupShape = RoundedCornerShape(20.dp)
private val IconBadgeShape = RoundedCornerShape(7.dp)
private val SegmentedTrackShape = RoundedCornerShape(9.dp)
private val SegmentedThumbShape = RoundedCornerShape(7.dp)
private val SwitchSpring = spring<Dp>(dampingRatio = 0.82f, stiffness = 500f)
private val RowPressSpec = tween<Color>(durationMillis = 90)

private val TabularValueStyle = TextStyle(
    fontSize = 14.sp,
    fontWeight = FontWeight.Normal,
    color = AppleColors.LabelSecondary,
    fontFeatureSettings = "tnum",
)

@Composable
fun AppleIconBadge(
    icon: ImageVector,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(29.dp)
            .clip(IconBadgeShape)
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
fun AppleSettingsGroup(
    title: String? = null,
    footer: String? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank() || trailingAction != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title.uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp,
                        color = AppleColors.LabelSecondary,
                        maxLines = 1,
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (trailingAction != null) {
                    trailingAction()
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(GroupShape)
                .background(AppleColors.CardSurface)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            AppleColors.GlassBorderTop,
                            AppleColors.GlassBorderBottom,
                        ),
                    ),
                    shape = GroupShape,
                ),
            content = content,
        )

        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = AppleColors.LabelTertiary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

@Composable
fun AppleHairlineDivider(
    hasLeadingIcon: Boolean = true,
    insetStart: Dp = if (hasLeadingIcon) 59.dp else 16.dp,
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = insetStart),
        thickness = 0.5.dp,
        color = AppleColors.Separator,
    )
}

@Composable
fun AppleSettingsRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleMaxLines: Int = 1,
    valueText: String? = null,
    valueColor: Color = AppleColors.LabelSecondary,
    showChevron: Boolean = true,
    icon: ImageVector? = null,
    iconColor: Color = AppleColors.Blue,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressed) AppleColors.SurfaceElevated else Color.Transparent,
        animationSpec = RowPressSpec,
        label = "appleRowPress",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .background(rowBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    onClick()
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            AppleIconBadge(icon = icon, containerColor = iconColor)
            Spacer(modifier = Modifier.width(14.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = AppleColors.LabelPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = AppleColors.LabelSecondary,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (valueText != null || showChevron) {
            Spacer(modifier = Modifier.width(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (valueText != null) {
                    Text(
                        text = valueText,
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            color = valueColor,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                }
                if (showChevron) {
                    Icon(
                        imageVector = AppleIcons.ChevronRight,
                        contentDescription = null,
                        tint = AppleColors.LabelTertiary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun AppleSettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleMaxLines: Int = 1,
    icon: ImageVector? = null,
    iconColor: Color = AppleColors.Blue,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val rowBg by animateColorAsState(
        targetValue = if (pressed) AppleColors.SurfaceElevated else Color.Transparent,
        animationSpec = RowPressSpec,
        label = "appleToggleRowPress",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .background(rowBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            AppleIconBadge(icon = icon, containerColor = iconColor)
            Spacer(modifier = Modifier.width(14.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = AppleColors.LabelPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = AppleColors.LabelSecondary,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        AppleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
fun AppleActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AppleColors.Blue,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressed) AppleColors.SurfaceElevated else Color.Transparent,
        animationSpec = RowPressSpec,
        label = "appleActionRowPress",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .background(rowBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    onClick()
                },
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) AppleColors.Green else AppleColors.SwitchOff,
        label = "appleSwitchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = SwitchSpring,
        label = "appleSwitchThumb",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            )
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .size(27.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@Composable
fun AppleSliderRow(
    label: String,
    value: Int,
    range: IntRange,
    valueText: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestRange by rememberUpdatedState(range)
    val latestValue by rememberUpdatedState(value)

    val span = (range.last - range.first).coerceAtLeast(1)
    val fraction = ((value - range.first).toFloat() / span.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                color = AppleColors.LabelPrimary,
            )
            Text(
                text = valueText,
                style = TabularValueStyle,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(range) {
                    val thumbPad = 11.dp.toPx()
                    fun computeStep(x: Float): Int {
                        val usable = (size.width.toFloat() - thumbPad * 2f).coerceAtLeast(1f)
                        val f = ((x - thumbPad) / usable).coerceIn(0f, 1f)
                        val r = latestRange
                        val s = (r.last - r.first).coerceAtLeast(1)
                        return (r.first + (f * s).roundToInt()).coerceIn(r)
                    }
                    detectTapGestures { offset ->
                        val next = computeStep(offset.x)
                        if (next != latestValue) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnChange(next)
                        }
                    }
                }
                .pointerInput(range) {
                    val thumbPad = 11.dp.toPx()
                    var lastEmitted = latestValue
                    fun computeStep(x: Float): Int {
                        val usable = (size.width.toFloat() - thumbPad * 2f).coerceAtLeast(1f)
                        val f = ((x - thumbPad) / usable).coerceIn(0f, 1f)
                        val r = latestRange
                        val s = (r.last - r.first).coerceAtLeast(1)
                        return (r.first + (f * s).roundToInt()).coerceIn(r)
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            lastEmitted = latestValue
                            val next = computeStep(offset.x)
                            if (next != lastEmitted) {
                                lastEmitted = next
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnChange(next)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val next = computeStep(change.position.x)
                            if (next != lastEmitted) {
                                lastEmitted = next
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnChange(next)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                val trackH = 4.dp.toPx()
                val thumbRadius = 11.dp.toPx()
                val trackTop = (size.height - trackH) * 0.5f
                val trackCorner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                val usableW = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
                val thumbX = thumbRadius + fraction * usableW

                drawRoundRect(
                    color = AppleColors.Separator,
                    topLeft = Offset(thumbRadius, trackTop),
                    size = Size(usableW, trackH),
                    cornerRadius = trackCorner,
                )

                val fillW = (thumbX - thumbRadius).coerceAtLeast(0f)
                if (fillW > 0.5f) {
                    drawRoundRect(
                        color = AppleColors.Blue,
                        topLeft = Offset(thumbRadius, trackTop),
                        size = Size(fillW, trackH),
                        cornerRadius = trackCorner,
                    )
                }

                drawCircle(
                    color = Color.White,
                    radius = thumbRadius,
                    center = Offset(thumbX, size.height * 0.5f),
                )
            }
        }
    }
}

@Composable
fun <T> AppleSegmentedControl(
    options: List<T>,
    isSelected: (T) -> Boolean,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val selectedIndex = options.indexOfFirst(isSelected).takeIf { it >= 0 } ?: 0

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(SegmentedTrackShape)
            .background(AppleColors.SurfaceElevated)
            .padding(2.dp),
    ) {
        val segmentWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = SwitchSpring,
            label = "appleSegmentThumb",
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .width(segmentWidth)
                .height(30.dp)
                .clip(SegmentedThumbShape)
                .background(AppleColors.LabelTertiary),
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEach { option ->
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(SegmentedThumbShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(option) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelFor(option),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppleColors.LabelPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun AppleSubScreenScaffold(
    title: String,
    backLabel: String = "GlassUI",
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val dividerAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "appleSubHeaderDivider",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppleColors.Background)
                .statusBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                val backInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 12.dp)
                        .clip(CircleShape)
                        .background(AppleColors.ElevatedSurface)
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(AppleColors.GlassBorderTop, AppleColors.GlassBorderBottom)
                            ),
                            shape = CircleShape,
                        )
                        .clickable(
                            interactionSource = backInteraction,
                            indication = null,
                            onClick = onBack,
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = AppleIcons.ChevronLeft,
                        contentDescription = backLabel,
                        tint = AppleColors.IceWhite,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = backLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppleColors.IceWhite,
                        maxLines = 1,
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 120.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        color = AppleColors.LabelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "GLASS UI",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp,
                        color = AppleColors.LabelSecondary,
                        maxLines = 1,
                    )
                }

                if (trailingAction != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 12.dp),
                    ) {
                        trailingAction()
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = AppleColors.SurfaceElevated,
                modifier = Modifier.graphicsLayer { alpha = dividerAlpha },
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 18.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            content = content,
        )
    }
}

private val SearchFieldShape = RoundedCornerShape(10.dp)

@Composable
fun AppleSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    containerColor: Color = AppleColors.SurfaceGrouped,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(SearchFieldShape)
            .background(containerColor)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(modifier = Modifier.size(15.dp)) {
            val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            val radius = size.minDimension * 0.34f
            val center = Offset(size.width * 0.42f, size.height * 0.42f)
            drawCircle(
                color = AppleColors.LabelSecondary,
                radius = radius,
                center = center,
                style = stroke,
            )
            drawLine(
                color = AppleColors.LabelSecondary,
                start = Offset(size.width * 0.68f, size.height * 0.68f),
                end = Offset(size.width * 0.90f, size.height * 0.90f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    fontSize = 15.sp,
                    color = AppleColors.LabelSecondary,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    color = AppleColors.LabelPrimary,
                ),
                cursorBrush = SolidColor(AppleColors.Blue),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (query.isNotEmpty()) {
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(AppleColors.LabelTertiary)
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = null,
                        onClick = { onQueryChange("") },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(8.dp)) {
                    val sw = 1.6.dp.toPx()
                    drawLine(
                        color = containerColor,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height),
                        strokeWidth = sw,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = containerColor,
                        start = Offset(size.width, 0f),
                        end = Offset(0f, size.height),
                        strokeWidth = sw,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

package com.rishav.glassui.feature.island

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val SysRed = Color(0xFFFF453A)
private val SysAmber = Color(0xFFFF9F0A)
private val SysYellow = Color(0xFFFFD60A)
private val SysGreen = Color(0xFF30D158)
private val SysBlue = Color(0xFF0A84FF)
private val SysViolet = Color(0xFFBF5AF2)
private val SysMuted = Color(0xFF98989D)

internal fun compactSystemEventWidthDp(event: SystemEventState): Int = when (event) {
    is SystemEventState.AudioDeviceEvent -> 236
    is SystemEventState.LowBatteryEvent -> 216
    is SystemEventState.BatterySaverEvent -> 214
    is SystemEventState.DndEvent -> 208
    is SystemEventState.FlashlightEvent -> 164
    is SystemEventState.VolumeEvent -> 214
    is SystemEventState.SystemBadgeEvent -> when (event.type) {
        SystemBadgeType.SCREEN_RECORDING -> 186
        SystemBadgeType.AUDIO_RECORDING -> 182
        SystemBadgeType.HOTSPOT -> 174
        SystemBadgeType.VPN -> 158
    }
}

internal fun expandedSystemEventHeightDp(): Int = 108

@Composable
internal fun CollapsedSystemEventPill(event: SystemEventState) {
    val glyphScale = rememberElasticIconPop(key = event)

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (event) {
            is SystemEventState.AudioDeviceEvent -> {
                val accent = if (event.isConnected) SysBlue else SysMuted
                Row(
                    modifier = Modifier.widthIn(max = 102.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val s = glyphScale.value
                            scaleX = s
                            scaleY = s
                        },
                    ) {
                        if (event.isBluetooth) {
                            BluetoothGlyph(tint = accent, size = 15.dp)
                        } else {
                            HeadphoneGlyph(tint = accent, size = 15.dp)
                        }
                    }
                    Text(
                        text = event.deviceName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = if (event.isConnected) "Connected" else "Removed",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                )
            }

            is SystemEventState.LowBatteryEvent -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val s = glyphScale.value
                            scaleX = s
                            scaleY = s
                        },
                    ) {
                        LowBatteryGlyph(tint = SysRed, size = 18.dp)
                    }
                    Text(
                        text = "Low Battery",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                RollingDigitsText(
                    text = "${event.level}%",
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = SysRed,
                )
            }

            is SystemEventState.BatterySaverEvent -> {
                val tint = if (event.enabled) SysAmber else SysMuted
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val s = glyphScale.value
                            scaleX = s
                            scaleY = s
                        },
                    ) {
                        SaverShieldGlyph(tint = tint, size = 15.dp)
                    }
                    Text(
                        text = "Battery Saver",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = if (event.enabled) "On" else "Off",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                )
            }

            is SystemEventState.DndEvent -> {
                val tint = if (event.enabled) SysViolet else SysMuted
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val s = glyphScale.value
                            scaleX = s
                            scaleY = s
                        },
                    ) {
                        MoonGlyph(tint = tint, size = 14.dp)
                    }
                    Text(
                        text = "Do Not Disturb",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = if (event.enabled) "On" else "Off",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                )
            }

            is SystemEventState.FlashlightEvent -> {
                Box(
                    modifier = Modifier.graphicsLayer {
                        val s = glyphScale.value
                        scaleX = s
                        scaleY = s
                    },
                ) {
                    TorchGlyph(tint = SysYellow, size = 16.dp)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "On",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SysYellow,
                    maxLines = 1,
                )
            }

            is SystemEventState.SystemBadgeEvent -> {
                val tint = badgeTintFor(event.type)
                Box(
                    modifier = Modifier.graphicsLayer {
                        val s = glyphScale.value
                        scaleX = s
                        scaleY = s
                    },
                ) {
                    SystemBadgeGlyph(type = event.type, tint = tint, size = 15.dp)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = event.label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            is SystemEventState.VolumeEvent -> {
                VolumePillContent(event = event)
            }
        }
    }
}

@Composable
internal fun ExpandedSystemEventCard(
    event: SystemEventState,
    isDeviceLocked: Boolean,
    onTurnTorchOff: () -> Unit,
    onCollapse: () -> Unit,
) {
    when (event) {
        is SystemEventState.FlashlightEvent -> {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(enabled = !isDeviceLocked) {
                        onTurnTorchOff()
                        onCollapse()
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(SysYellow.copy(alpha = 0.16f))
                        .border(0.5.dp, SysYellow.copy(alpha = 0.4f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    TorchGlyph(tint = SysYellow, size = 20.dp)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Flashlight On",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Text(
                        text = if (isDeviceLocked) "Unlock device to turn off" else "Tap to turn off",
                        fontSize = 12.5.sp,
                        color = SysMuted,
                        maxLines = 1,
                    )
                }
                if (!isDeviceLocked) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SysYellow,
                    ) {
                        Text(
                            text = "Off",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        is SystemEventState.SystemBadgeEvent -> {
            val tint = badgeTintFor(event.type)
            val title = when (event.type) {
                SystemBadgeType.SCREEN_RECORDING -> "Screen Recording"
                SystemBadgeType.AUDIO_RECORDING -> "Audio Recording"
                SystemBadgeType.HOTSPOT -> "Personal Hotspot"
                SystemBadgeType.VPN -> "VPN Connected"
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onCollapse)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(tint.copy(alpha = 0.16f))
                        .border(0.5.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    SystemBadgeGlyph(type = event.type, tint = tint, size = 20.dp)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        color = Color.White,
                        maxLines = 1,
                    )
                    Text(
                        text = "Active system indicator",
                        fontSize = 12.5.sp,
                        color = SysMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        else -> Box(modifier = Modifier.fillMaxSize())
    }
}

@Composable
internal fun SplitBubbleSystemEventIcon(event: SystemEventState) {
    when (event) {
        is SystemEventState.FlashlightEvent -> TorchGlyph(tint = SysYellow, size = 17.dp)
        is SystemEventState.SystemBadgeEvent -> SystemBadgeGlyph(
            type = event.type,
            tint = badgeTintFor(event.type),
            size = 16.dp,
        )
        else -> Unit
    }
}

private fun badgeTintFor(type: SystemBadgeType): Color = when (type) {
    SystemBadgeType.SCREEN_RECORDING,
    SystemBadgeType.AUDIO_RECORDING,
    -> SysRed
    SystemBadgeType.HOTSPOT -> SysGreen
    SystemBadgeType.VPN -> SysBlue
}

@Composable
private fun SystemBadgeGlyph(
    type: SystemBadgeType,
    tint: Color,
    size: Dp,
) {
    when (type) {
        SystemBadgeType.SCREEN_RECORDING -> ScreenRecGlyph(tint = tint, size = size)
        SystemBadgeType.AUDIO_RECORDING -> MicGlyph(tint = tint, size = size)
        SystemBadgeType.HOTSPOT -> HotspotGlyph(tint = tint, size = size)
        SystemBadgeType.VPN -> VpnShieldGlyph(tint = tint, size = size)
    }
}

@Composable
private fun TorchGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.4.dp.toPx()
        // Flashlight head
        val head = Path().apply {
            moveTo(w * 0.24f, h * 0.26f)
            lineTo(w * 0.76f, h * 0.26f)
            lineTo(w * 0.64f, h * 0.48f)
            lineTo(w * 0.36f, h * 0.48f)
            close()
        }
        drawPath(path = head, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.38f, h * 0.48f),
            size = Size(w * 0.24f, h * 0.40f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = stroke),
        )
        // Light rays
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.06f),
            end = Offset(w * 0.50f, h * 0.16f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.26f, h * 0.10f),
            end = Offset(w * 0.34f, h * 0.18f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.74f, h * 0.10f),
            end = Offset(w * 0.66f, h * 0.18f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ScreenRecGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val r = this.size.minDimension * 0.42f
        drawCircle(
            color = tint.copy(alpha = 0.45f),
            radius = r,
            style = Stroke(width = 1.4.dp.toPx()),
        )
        drawCircle(
            color = tint,
            radius = r * 0.54f,
        )
    }
}

@Composable
private fun MicGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.4.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.34f, h * 0.12f),
            size = Size(w * 0.32f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(width = stroke),
        )
        drawArc(
            color = tint,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.20f, h * 0.26f),
            size = Size(w * 0.60f, h * 0.48f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.74f),
            end = Offset(w * 0.50f, h * 0.90f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun HotspotGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.4.dp.toPx()
        drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.50f, h * 0.56f))
        drawArc(
            color = tint,
            startAngle = 140f,
            sweepAngle = 260f,
            useCenter = false,
            topLeft = Offset(w * 0.24f, h * 0.28f),
            size = Size(w * 0.52f, h * 0.52f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = tint,
            startAngle = 145f,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(w * 0.08f, h * 0.12f),
            size = Size(w * 0.84f, h * 0.84f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun VpnShieldGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.4.dp.toPx()
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.84f, h * 0.24f)
            lineTo(w * 0.80f, h * 0.58f)
            quadraticTo(w * 0.72f, h * 0.80f, w * 0.50f, h * 0.90f)
            quadraticTo(w * 0.28f, h * 0.80f, w * 0.20f, h * 0.58f)
            lineTo(w * 0.16f, h * 0.24f)
            close()
        }
        drawPath(path = path, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))
    }
}

@Composable
private fun BluetoothGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.4.dp.toPx()
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.30f)
            lineTo(w * 0.72f, h * 0.68f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.72f, h * 0.32f)
            lineTo(w * 0.28f, h * 0.70f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun HeadphoneGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.4.dp.toPx()
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.16f, h * 0.16f),
            size = Size(w * 0.68f, h * 0.72f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.52f),
            size = Size(w * 0.20f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.68f, h * 0.52f),
            size = Size(w * 0.20f, h * 0.32f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        )
    }
}

@Composable
private fun LowBatteryGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(width = size, height = size * 0.6f)) {
        val stroke = 1.2.dp.toPx()
        val nubW = 1.6.dp.toPx()
        val gap = 1.dp.toPx()
        val bodyW = this.size.width - nubW - gap
        drawRoundRect(
            color = tint.copy(alpha = 0.5f),
            topLeft = Offset(stroke * 0.5f, stroke * 0.5f),
            size = Size(bodyW - stroke, this.size.height - stroke),
            cornerRadius = CornerRadius(2.4.dp.toPx(), 2.4.dp.toPx()),
            style = Stroke(width = stroke),
        )
        drawRoundRect(
            color = tint.copy(alpha = 0.5f),
            topLeft = Offset(bodyW + gap, this.size.height * 0.3f),
            size = Size(nubW, this.size.height * 0.4f),
            cornerRadius = CornerRadius(nubW * 0.5f, nubW * 0.5f),
        )
        val innerPad = stroke + 1.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(innerPad, innerPad),
            size = Size(((bodyW - innerPad * 2f) * 0.22f).coerceAtLeast(2.dp.toPx()), (this.size.height - innerPad * 2f).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
        )
    }
}

@Composable
private fun SaverShieldGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val bolt = Path().apply {
            moveTo(w * 0.56f, h * 0.12f)
            lineTo(w * 0.26f, h * 0.54f)
            lineTo(w * 0.48f, h * 0.54f)
            lineTo(w * 0.44f, h * 0.88f)
            lineTo(w * 0.74f, h * 0.46f)
            lineTo(w * 0.52f, h * 0.46f)
            close()
        }
        drawPath(
            path = bolt,
            color = tint,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun MoonGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.62f, h * 0.14f)
            cubicTo(w * 0.28f, h * 0.18f, w * 0.16f, h * 0.56f, w * 0.36f, h * 0.78f)
            cubicTo(w * 0.56f, h * 0.96f, w * 0.86f, h * 0.82f, w * 0.88f, h * 0.62f)
            cubicTo(w * 0.66f, h * 0.68f, w * 0.48f, h * 0.44f, w * 0.62f, h * 0.14f)
            close()
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
internal fun VolumePillContent(
    event: SystemEventState.VolumeEvent,
    pillHeightDp: Dp = 36.dp,
) {
    val context = LocalContext.current
    val systemEvents = remember(context) { SystemEventTracker(context) }
    val haptic = LocalHapticFeedback.current

    val targetFraction = event.fraction.coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f),
        label = "volumeFill",
    )
    val effectiveMuted = event.isMuted || event.currentVolume <= 0
    val iconColor = if (effectiveMuted) SysMuted else SysBlue

    var lastHapticStep by remember { mutableStateOf(-1) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable {
                    systemEvents.toggleMute()
                },
            contentAlignment = Alignment.Center,
        ) {
            if (effectiveMuted) {
                VolumeMuteGlyph(tint = iconColor, size = 15.dp)
            } else {
                VolumeSpeakerGlyph(tint = iconColor, size = 15.dp)
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { offset ->
                            systemEvents.pauseVolumeDismissTimer()
                            val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                            systemEvents.setVolumeFraction(fraction)
                            val step = (fraction * 15).roundToInt()
                            if (step != lastHapticStep) {
                                lastHapticStep = step
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            tryAwaitRelease()
                            systemEvents.restartVolumeDismissTimer()
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            systemEvents.pauseVolumeDismissTimer()
                            val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                            systemEvents.setVolumeFraction(fraction)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                            systemEvents.setVolumeFraction(fraction)
                            val step = (fraction * 15).roundToInt()
                            if (step != lastHapticStep) {
                                lastHapticStep = step
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            systemEvents.restartVolumeDismissTimer()
                        },
                        onDragCancel = {
                            systemEvents.restartVolumeDismissTimer()
                        }
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.15f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedFraction)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (effectiveMuted) SysMuted else SysBlue),
                )
            }
        }

        Text(
            text = "${(animatedFraction * 100).roundToInt()}%",
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

@Composable
private fun VolumeSpeakerGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.1f, h * 0.35f)
            lineTo(w * 0.35f, h * 0.35f)
            lineTo(w * 0.65f, h * 0.15f)
            lineTo(w * 0.65f, h * 0.85f)
            lineTo(w * 0.35f, h * 0.65f)
            lineTo(w * 0.1f, h * 0.65f)
            close()
        }
        drawPath(path = path, color = tint)
    }
}

@Composable
private fun VolumeMuteGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.1f, h * 0.35f)
            lineTo(w * 0.35f, h * 0.35f)
            lineTo(w * 0.65f, h * 0.15f)
            lineTo(w * 0.65f, h * 0.85f)
            lineTo(w * 0.35f, h * 0.65f)
            lineTo(w * 0.1f, h * 0.65f)
            close()
        }
        drawPath(path = path, color = tint)
        drawLine(
            color = tint,
            start = Offset(w * 0.75f, h * 0.35f),
            end = Offset(w * 0.95f, h * 0.65f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.95f, h * 0.35f),
            end = Offset(w * 0.75f, h * 0.65f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

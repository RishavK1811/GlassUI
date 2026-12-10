package com.rishav.glassui.feature.island

import android.media.AudioManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

internal const val VOLUME_PILL_WIDTH_DP = 260
internal const val VOLUME_PILL_HEIGHT_DP = 44
internal const val VOLUME_ICON_ZONE_DP = 46
internal const val VOLUME_TRACK_START_DP = 48
internal const val VOLUME_TRACK_END_MARGIN_DP = 54

internal fun compactSystemEventWidthDp(event: SystemEventState): Int = when (event) {
    is SystemEventState.VolumeEvent -> VOLUME_PILL_WIDTH_DP
    is SystemEventState.AudioDeviceEvent -> 236
    is SystemEventState.LowBatteryEvent -> 216
    is SystemEventState.BatterySaverEvent -> 214
    is SystemEventState.DndEvent -> 208
    is SystemEventState.FlashlightEvent -> 164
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
    if (event is SystemEventState.VolumeEvent) {
        VolumePillContent(event = event)
        return
    }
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

            is SystemEventState.VolumeEvent -> Unit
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
internal fun VolumePillContent(event: SystemEventState.VolumeEvent) {
    val targetFraction = event.fraction.coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "volumeLiquidFill",
    )
    val effectiveMuted = event.isMuted || event.currentVolume <= 0
    val streamAccent = when (event.streamType) {
        AudioManager.STREAM_VOICE_CALL -> SysGreen
        AudioManager.STREAM_ALARM, AudioManager.STREAM_RING -> SysAmber
        else -> Color.White
    }
    val iconTint = if (effectiveMuted) Color(0xFFFF6961) else streamAccent

    val muteShakeDeg = remember { Animatable(0f) }
    var wasMuted by remember { mutableStateOf(effectiveMuted) }
    var prevEdgeSignal by remember { androidx.compose.runtime.mutableIntStateOf(event.edgeBounceSignal) }
    LaunchedEffect(effectiveMuted, event.edgeBounceSignal) {
        val enteredMute = !wasMuted && effectiveMuted
        val pressedAtZero = event.edgeBounceSignal > prevEdgeSignal && event.currentVolume <= 0
        wasMuted = effectiveMuted
        prevEdgeSignal = event.edgeBounceSignal
        if (enteredMute || pressedAtZero) {
            muteShakeDeg.snapTo(0f)
            muteShakeDeg.animateTo(-9f, tween(durationMillis = 48, easing = FastOutSlowInEasing))
            muteShakeDeg.animateTo(8f, tween(durationMillis = 56, easing = FastOutSlowInEasing))
            muteShakeDeg.animateTo(-4f, tween(durationMillis = 48, easing = FastOutSlowInEasing))
            muteShakeDeg.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 460f))
        }
    }

    val slashProgress by animateFloatAsState(
        targetValue = if (effectiveMuted) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f),
        label = "volumeMuteSlash",
    )
    val waveLevel = when {
        effectiveMuted -> 0
        targetFraction <= 0.34f -> 1
        targetFraction <= 0.68f -> 2
        else -> 3
    }
    val wave1Alpha by animateFloatAsState(
        targetValue = if (waveLevel >= 1) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "volWave1",
    )
    val wave2Alpha by animateFloatAsState(
        targetValue = if (waveLevel >= 2) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "volWave2",
    )
    val wave3Alpha by animateFloatAsState(
        targetValue = if (waveLevel >= 3) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "volWave3",
    )

    val percentText = "${(animatedFraction * 100f).roundToInt().coerceIn(0, 100)}%"

    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(VOLUME_ICON_ZONE_DP.dp)
                .fillMaxHeight()
                .graphicsLayer {
                    rotationZ = muteShakeDeg.value
                },
            contentAlignment = Alignment.Center,
        ) {
            VolumeStreamGlyph(
                streamType = event.streamType,
                tint = iconTint,
                slashProgress = slashProgress,
                wave1Alpha = wave1Alpha,
                wave2Alpha = wave2Alpha,
                wave3Alpha = wave3Alpha,
                size = 20.dp,
            )
        }
        Spacer(modifier = Modifier.width((VOLUME_TRACK_START_DP - VOLUME_ICON_ZONE_DP).dp))
        FluidVolumeBar(
            fraction = animatedFraction,
            muted = effectiveMuted,
            streamType = event.streamType,
            modifier = Modifier
                .weight(1f)
                .height(12.dp),
        )
        Box(
            modifier = Modifier
                .width(VOLUME_TRACK_END_MARGIN_DP.dp)
                .fillMaxHeight()
                .padding(start = 6.dp, end = 12.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = percentText,
                style = TextStyle(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (effectiveMuted) Color(0xFF8E8E93) else Color.White,
                    fontFeatureSettings = "tnum",
                ),
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun FluidVolumeBar(
    fraction: Float,
    muted: Boolean,
    streamType: Int,
    modifier: Modifier = Modifier,
) {
    val fillColors = when {
        muted -> listOf(Color(0xFF48484A), Color(0xFF6E6E73))
        streamType == AudioManager.STREAM_VOICE_CALL -> listOf(Color(0xFF28B94E), Color(0xFF63E682))
        streamType == AudioManager.STREAM_ALARM || streamType == AudioManager.STREAM_RING ->
            listOf(Color(0xFFE68A00), Color(0xFFFFCA66))
        else -> listOf(Color(0xFFD0D0D7), Color.White)
    }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF252528)),
    ) {
        val w = size.width
        val h = size.height
        val radius = CornerRadius(h / 2f, h / 2f)

        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped > 0.004f) {
            val fillWidth = (w * clamped).coerceAtLeast((h * 0.85f).coerceAtMost(w))
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = fillColors,
                    startX = 0f,
                    endX = fillWidth,
                ),
                topLeft = Offset.Zero,
                size = Size(fillWidth, h),
                cornerRadius = radius,
            )
            // Soft top liquid specular sheen inside the active fill (zero blur/shadow).
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (muted) 0.14f else 0.42f),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = h * 0.58f,
                ),
                topLeft = Offset.Zero,
                size = Size(fillWidth, h * 0.58f),
                cornerRadius = radius,
            )
        }

        drawRoundRect(
            color = Color.White.copy(alpha = 0.09f),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = radius,
            style = Stroke(width = 0.75.dp.toPx()),
        )
    }
}

@Composable
private fun VolumeStreamGlyph(
    streamType: Int,
    tint: Color,
    slashProgress: Float,
    wave1Alpha: Float,
    wave2Alpha: Float,
    wave3Alpha: Float,
    size: Dp,
) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokePx = 1.6.dp.toPx()

        when (streamType) {
            AudioManager.STREAM_RING -> {
                val bellBody = Path().apply {
                    moveTo(w * 0.25f, h * 0.66f)
                    cubicTo(w * 0.27f, h * 0.34f, w * 0.34f, h * 0.22f, w * 0.50f, h * 0.22f)
                    cubicTo(w * 0.66f, h * 0.22f, w * 0.73f, h * 0.34f, w * 0.75f, h * 0.66f)
                    lineTo(w * 0.82f, h * 0.74f)
                    lineTo(w * 0.18f, h * 0.74f)
                    close()
                }
                drawPath(path = bellBody, color = tint)
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.13f),
                    end = Offset(w * 0.50f, h * 0.22f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.08f,
                    center = Offset(w * 0.50f, h * 0.84f),
                )
                if (wave2Alpha > 0.02f) {
                    drawArc(
                        color = tint.copy(alpha = wave2Alpha * 0.85f),
                        startAngle = -55f,
                        sweepAngle = 35f,
                        useCenter = false,
                        topLeft = Offset(w * 0.12f, h * 0.16f),
                        size = Size(w * 0.76f, h * 0.76f),
                        style = Stroke(width = strokePx * 0.85f, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = tint.copy(alpha = wave2Alpha * 0.85f),
                        startAngle = -160f,
                        sweepAngle = 35f,
                        useCenter = false,
                        topLeft = Offset(w * 0.12f, h * 0.16f),
                        size = Size(w * 0.76f, h * 0.76f),
                        style = Stroke(width = strokePx * 0.85f, cap = StrokeCap.Round),
                    )
                }
            }

            AudioManager.STREAM_VOICE_CALL -> {
                val handset = Path().apply {
                    moveTo(w * 0.22f, h * 0.28f)
                    cubicTo(w * 0.18f, h * 0.44f, w * 0.34f, h * 0.76f, w * 0.62f, h * 0.80f)
                    lineTo(w * 0.74f, h * 0.70f)
                    lineTo(w * 0.60f, h * 0.58f)
                    lineTo(w * 0.52f, h * 0.63f)
                    cubicTo(w * 0.42f, h * 0.58f, w * 0.36f, h * 0.48f, w * 0.35f, h * 0.39f)
                    lineTo(w * 0.42f, h * 0.32f)
                    lineTo(w * 0.30f, h * 0.20f)
                    close()
                }
                drawPath(path = handset, color = tint)
                val arcCenterX = w * 0.54f
                val arcCenterY = h * 0.46f
                listOf(wave1Alpha to 0.18f, wave2Alpha to 0.29f).forEach { (alpha, rad) ->
                    if (alpha > 0.02f) {
                        val r = w * rad
                        drawArc(
                            color = tint.copy(alpha = alpha),
                            startAngle = -75f,
                            sweepAngle = 70f,
                            useCenter = false,
                            topLeft = Offset(arcCenterX - r, arcCenterY - r),
                            size = Size(r * 2f, r * 2f),
                            style = Stroke(width = strokePx * 0.85f, cap = StrokeCap.Round),
                        )
                    }
                }
            }

            AudioManager.STREAM_ALARM -> {
                val r = w * 0.30f
                val cx = w * 0.50f
                val cy = h * 0.56f
                drawCircle(
                    color = tint,
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = strokePx),
                )
                // Top twin alarm ears.
                drawLine(
                    color = tint,
                    start = Offset(w * 0.18f, h * 0.28f),
                    end = Offset(w * 0.30f, h * 0.18f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.82f, h * 0.28f),
                    end = Offset(w * 0.70f, h * 0.18f),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                // Clock hands.
                drawLine(
                    color = tint,
                    start = Offset(cx, cy),
                    end = Offset(cx, cy - r * 0.56f),
                    strokeWidth = strokePx * 0.85f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(cx, cy),
                    end = Offset(cx + r * 0.44f, cy + r * 0.16f),
                    strokeWidth = strokePx * 0.85f,
                    cap = StrokeCap.Round,
                )
            }

            else -> {
                // Dynamic 4-state Speaker icon (Muted / Low 1-wave / Med 2-waves / High 3-waves).
                val speakerBody = Path().apply {
                    moveTo(w * 0.14f, h * 0.38f)
                    lineTo(w * 0.29f, h * 0.38f)
                    lineTo(w * 0.49f, h * 0.21f)
                    lineTo(w * 0.49f, h * 0.79f)
                    lineTo(w * 0.29f, h * 0.62f)
                    lineTo(w * 0.14f, h * 0.62f)
                    close()
                }
                drawPath(path = speakerBody, color = tint)

                val waveCenter = Offset(w * 0.45f, h * 0.50f)
                listOf(
                    wave1Alpha to w * 0.19f,
                    wave2Alpha to w * 0.30f,
                    wave3Alpha to w * 0.41f,
                ).forEach { (alpha, rad) ->
                    if (alpha > 0.02f) {
                        val grow = 0.86f + 0.14f * alpha
                        val effR = rad * grow
                        drawArc(
                            color = tint.copy(alpha = alpha),
                            startAngle = -42f,
                            sweepAngle = 84f,
                            useCenter = false,
                            topLeft = Offset(waveCenter.x - effR, waveCenter.y - effR),
                            size = Size(effR * 2f, effR * 2f),
                            style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Round),
                        )
                    }
                }
            }
        }

        if (slashProgress > 0.02f) {
            val sx = w * 0.17f
            val sy = h * 0.17f
            val ex = sx + (w * 0.66f) * slashProgress
            val ey = sy + (h * 0.66f) * slashProgress
            drawLine(
                color = Color.Black,
                start = Offset(sx - 1.dp.toPx(), sy + 1.dp.toPx()),
                end = Offset(ex - 1.dp.toPx(), ey + 1.dp.toPx()),
                strokeWidth = strokePx * 1.9f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = strokePx * 1.15f,
                cap = StrokeCap.Round,
            )
        }
    }
}

package com.rishav.glassui.feature.island

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

private val IdleMutedColor = Color(0xFF98989D)
private val IdleGreen = Color(0xFF30D158)
private val IdleRed = Color(0xFFFF453A)
private val IdleAmber = Color(0xFFFF9F0A)
private val IdleViolet = Color(0xFFBF5AF2)
private val IdleChipSurface = Color(0xFF1A1A1D)

internal fun compactIdleWidgetWidthDp(config: IslandConfig): Int {
    val offset = config.pillWidth - IslandConfig.DEFAULT_PILL_WIDTH
    return (214 + offset).coerceIn(194, 268)
}

internal fun expandedIdleWidgetHeightDp(config: IslandConfig): Int =
    if (config.enableIdleBattery || config.enableIdleAlarm) 128 else 96

@Composable
internal fun CollapsedIdleWidgetPill(
    snapshot: IdleWidgetSnapshot,
    mode: IdleWidgetMode,
    config: IslandConfig,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (mode) {
            IdleWidgetMode.CLOCK -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (snapshot.isDndActive) {
                        IdleMoonIcon(tint = IdleViolet, sizeDp = 12)
                    }
                    Text(
                        text = snapshot.timeText,
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                            color = Color.White,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                val rightText = when {
                    config.enableIdleClock -> snapshot.dateText
                    config.enableIdleBattery -> "${snapshot.batteryPercent}%"
                    else -> snapshot.nextAlarmText ?: "No alarm"
                }
                Text(
                    text = rightText,
                    style = TextStyle(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = IdleMutedColor,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IdleWidgetMode.BATTERY -> {
                val batteryTint = batteryTintFor(snapshot.batteryPercent)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IdleBatteryIcon(percent = snapshot.batteryPercent, tint = batteryTint)
                    Text(
                        text = "Battery",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${snapshot.batteryPercent}%",
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = batteryTint,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
            }

            IdleWidgetMode.ALARM -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IdleAlarmIcon(tint = IdleAmber)
                    Text(
                        text = "Alarm",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = snapshot.nextAlarmText ?: "Off",
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (snapshot.nextAlarmText != null) IdleAmber else IdleMutedColor,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun ExpandedIdleWidgetCard(
    snapshot: IdleWidgetSnapshot,
    config: IslandConfig,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = snapshot.timeText,
                    style = TextStyle(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        color = Color.White,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
                Text(
                    text = snapshot.dateText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = IdleMutedColor,
                    maxLines = 1,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (snapshot.isDndActive) IdleViolet.copy(alpha = 0.16f) else IdleChipSurface,
                    )
                    .border(
                        0.5.dp,
                        if (snapshot.isDndActive) IdleViolet.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.1f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                IdleMoonIcon(
                    tint = if (snapshot.isDndActive) IdleViolet else IdleMutedColor,
                    sizeDp = 12,
                )
                Text(
                    text = if (snapshot.isDndActive) "DND On" else "DND Off",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (snapshot.isDndActive) IdleViolet else IdleMutedColor,
                    maxLines = 1,
                )
            }
        }

        if (config.enableIdleBattery || config.enableIdleAlarm) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (config.enableIdleBattery) {
                    val tint = batteryTintFor(snapshot.batteryPercent)
                    IdleInfoBadge(
                        modifier = Modifier.weight(1f),
                        icon = { IdleBatteryIcon(percent = snapshot.batteryPercent, tint = tint) },
                        label = "${snapshot.batteryPercent}%",
                        labelColor = Color.White,
                    )
                }
                if (config.enableIdleAlarm) {
                    IdleInfoBadge(
                        modifier = Modifier.weight(1f),
                        icon = {
                            IdleAlarmIcon(
                                tint = if (snapshot.nextAlarmText != null) IdleAmber else IdleMutedColor,
                            )
                        },
                        label = snapshot.nextAlarmText ?: "No alarm",
                        labelColor = if (snapshot.nextAlarmText != null) Color.White else IdleMutedColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleInfoBadge(
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
    label: String,
    labelColor: Color,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(IdleChipSurface)
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon()
        Text(
            text = label,
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun batteryTintFor(percent: Int): Color = when {
    percent <= 20 -> IdleRed
    percent <= 40 -> IdleAmber
    else -> IdleGreen
}

@Composable
private fun IdleBatteryIcon(
    percent: Int,
    tint: Color,
) {
    Canvas(modifier = Modifier.size(width = 20.dp, height = 11.dp)) {
        val strokeW = 1.1.dp.toPx()
        val nubW = 1.8.dp.toPx()
        val gap = 1.dp.toPx()
        val bodyW = size.width - nubW - gap
        drawRoundRect(
            color = tint.copy(alpha = 0.5f),
            topLeft = Offset(strokeW * 0.5f, strokeW * 0.5f),
            size = Size(bodyW - strokeW, size.height - strokeW),
            cornerRadius = CornerRadius(2.8.dp.toPx(), 2.8.dp.toPx()),
            style = Stroke(width = strokeW),
        )
        drawRoundRect(
            color = tint.copy(alpha = 0.5f),
            topLeft = Offset(bodyW + gap, size.height * 0.3f),
            size = Size(nubW, size.height * 0.4f),
            cornerRadius = CornerRadius(nubW * 0.5f, nubW * 0.5f),
        )
        val innerPad = strokeW + 1.dp.toPx()
        val maxW = (bodyW - innerPad * 2f).coerceAtLeast(0f)
        val fillW = maxW * (percent / 100f).coerceIn(0.08f, 1f)
        drawRoundRect(
            color = tint,
            topLeft = Offset(innerPad, innerPad),
            size = Size(fillW, (size.height - innerPad * 2f).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
        )
    }
}

@Composable
private fun IdleAlarmIcon(tint: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val c = Offset(size.width * 0.5f, size.height * 0.54f)
        val r = size.minDimension * 0.34f
        val stroke = 1.4.dp.toPx()
        drawCircle(
            color = tint,
            radius = r,
            center = c,
            style = Stroke(width = stroke),
        )
        // Top alarm ears
        val earOffset = r * 0.85f
        drawArc(
            color = tint,
            startAngle = 200f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(c.x - earOffset * 1.25f, c.y - earOffset * 1.25f),
            size = Size(earOffset * 0.8f, earOffset * 0.8f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = tint,
            startAngle = 270f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(c.x + earOffset * 0.45f, c.y - earOffset * 1.25f),
            size = Size(earOffset * 0.8f, earOffset * 0.8f),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        // Hands
        drawLine(
            color = tint,
            start = c,
            end = Offset(c.x, c.y - r * 0.52f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        val handAngle = Math.toRadians(35.0)
        drawLine(
            color = tint,
            start = c,
            end = Offset(c.x + (r * 0.45f * cos(handAngle)).toFloat(), c.y + (r * 0.45f * sin(handAngle)).toFloat()),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun IdleMoonIcon(
    tint: Color,
    sizeDp: Int,
) {
    Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val w = size.width
        val h = size.height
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
            style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

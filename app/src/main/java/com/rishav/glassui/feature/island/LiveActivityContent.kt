package com.rishav.glassui.feature.island

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rishav.glassui.core.system.sendCallPendingIntent
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

private val IosGreen = Color(0xFF30D158)
private val IosRed = Color(0xFFFF453A)
private val IosOrange = Color(0xFFFF9F0A)
private val IosBlue = Color(0xFF0A84FF)
private val MutedText = Color(0xFF98989D)
private val SecondaryText = Color(0xFFD1D1D6)
private val DarkPillSurface = Color(0xFF2C2C2E)
private val TrackSurface = Color(0xFF2C2C2E)
private val FallbackTileBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF283044), Color(0xFF12151E)),
)

internal fun compactLiveWidthDp(
    activity: LiveActivityState,
    isDeviceLocked: Boolean = false,
): Int = if (isDeviceLocked) {
    when (activity) {
        is LiveActivityState.CallActivity -> 208
        is LiveActivityState.TimerActivity -> 206
        is LiveActivityState.RideDeliveryActivity,
        is LiveActivityState.NavigationActivity,
        is LiveActivityState.DownloadActivity -> 246
    }
} else {
    when (activity) {
        is LiveActivityState.CallActivity -> 224
        is LiveActivityState.TimerActivity -> 206
        is LiveActivityState.RideDeliveryActivity -> 228
        is LiveActivityState.NavigationActivity -> 224
        is LiveActivityState.DownloadActivity -> 214
    }
}

internal fun expandedLiveHeightDp(
    activity: LiveActivityState,
    isDeviceLocked: Boolean = false,
): Int = if (isDeviceLocked &&
    activity !is LiveActivityState.TimerActivity &&
    activity !is LiveActivityState.CallActivity
) {
    104
} else {
    when (activity) {
        is LiveActivityState.CallActivity -> 142
        is LiveActivityState.TimerActivity -> 136
        is LiveActivityState.RideDeliveryActivity -> if (activity.progress != null) 144 else 128
        is LiveActivityState.NavigationActivity -> 136
        is LiveActivityState.DownloadActivity -> 124
    }
}

@Composable
internal fun CollapsedLiveActivityPill(
    activity: LiveActivityState,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
) {
    if (isDeviceLocked && activity !is LiveActivityState.TimerActivity) {
        when (activity) {
            is LiveActivityState.CallActivity -> RedactedCallCollapsedPill(activity)
            is LiveActivityState.RideDeliveryActivity -> RedactedLiveCollapsedPill(
                appIcon = activity.appIcon,
                appName = activity.appName,
            )
            is LiveActivityState.NavigationActivity -> RedactedLiveCollapsedPill(
                appIcon = activity.appIcon,
                appName = activity.appName,
            )
            is LiveActivityState.DownloadActivity -> RedactedLiveCollapsedPill(
                appIcon = activity.appIcon,
                appName = activity.appName,
            )
            is LiveActivityState.TimerActivity -> Unit
        }
        return
    }

    when (activity) {
        is LiveActivityState.CallActivity -> CollapsedCallPill(
            activity = activity,
            isScreenOn = isScreenOn,
            isDeviceLocked = isDeviceLocked,
        )
        is LiveActivityState.TimerActivity -> CollapsedTimerPill(
            activity = activity,
            isScreenOn = isScreenOn,
            isDeviceLocked = isDeviceLocked,
        )
        is LiveActivityState.RideDeliveryActivity -> CollapsedRideDeliveryPill(activity)
        is LiveActivityState.NavigationActivity -> CollapsedNavigationPill(activity)
        is LiveActivityState.DownloadActivity -> CollapsedDownloadPill(activity)
    }
}

@Composable
internal fun ExpandedLiveActivityCard(
    activity: LiveActivityState,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
    onAction: (IslandNotificationAction) -> Unit,
    onOpen: () -> Unit,
    onCollapse: () -> Unit = {},
) {
    if (isDeviceLocked &&
        activity !is LiveActivityState.TimerActivity &&
        activity !is LiveActivityState.CallActivity
    ) {
        when (activity) {
            is LiveActivityState.RideDeliveryActivity -> RedactedLiveExpandedCard(
                appIcon = activity.appIcon,
                title = "Live update from ${activity.appName}",
                subtitle = "Unlock device to view details",
            )
            is LiveActivityState.NavigationActivity -> RedactedLiveExpandedCard(
                appIcon = activity.appIcon,
                title = "Live update from ${activity.appName}",
                subtitle = "Unlock device to view details",
            )
            is LiveActivityState.DownloadActivity -> RedactedLiveExpandedCard(
                appIcon = activity.appIcon,
                title = "Live update from ${activity.appName}",
                subtitle = "Unlock device to view details",
            )
            is LiveActivityState.CallActivity,
            is LiveActivityState.TimerActivity,
            -> Unit
        }
        return
    }

    when (activity) {
        is LiveActivityState.CallActivity -> ExpandedCallCard(
            activity = activity,
            isScreenOn = isScreenOn,
            isDeviceLocked = isDeviceLocked,
            onOpen = onOpen,
            onCollapse = onCollapse,
        )
        is LiveActivityState.TimerActivity -> ExpandedTimerCard(
            activity = activity,
            isScreenOn = isScreenOn,
            isDeviceLocked = isDeviceLocked,
            onAction = onAction,
            onOpen = onOpen,
        )
        is LiveActivityState.RideDeliveryActivity -> ExpandedRideDeliveryCard(
            activity = activity,
            onOpen = onOpen,
        )
        is LiveActivityState.NavigationActivity -> ExpandedNavigationCard(
            activity = activity,
            onOpen = onOpen,
        )
        is LiveActivityState.DownloadActivity -> ExpandedDownloadCard(
            activity = activity,
            onOpen = onOpen,
        )
    }
}

@Composable
internal fun SplitBubbleLiveIcon(
    activity: LiveActivityState,
    isDeviceLocked: Boolean = false,
) {
    when (activity) {
        is LiveActivityState.CallActivity -> if (isDeviceLocked) {
            MiniAppThumb(bitmap = activity.appIcon, size = 20.dp)
        } else {
            PhoneGlyph(color = IosGreen, size = 17.dp)
        }
        is LiveActivityState.TimerActivity -> TimerRingGlyph(color = IosOrange, size = 19.dp)
        is LiveActivityState.RideDeliveryActivity -> MiniAppThumb(bitmap = activity.appIcon, size = 20.dp)
        is LiveActivityState.NavigationActivity -> {
            if (!isDeviceLocked && activity.turnIcon != null) {
                MiniAppThumb(bitmap = activity.turnIcon, size = 20.dp)
            } else if (activity.appIcon != null) {
                MiniAppThumb(bitmap = activity.appIcon, size = 20.dp)
            } else {
                TurnArrowGlyph(color = IosGreen, size = 18.dp)
            }
        }
        is LiveActivityState.DownloadActivity -> {
            if (isDeviceLocked) {
                MiniAppThumb(bitmap = activity.appIcon, size = 20.dp)
            } else {
                val fraction = if (activity.maxProgress > 0 && !activity.isIndeterminate) {
                    (activity.progress.toFloat() / activity.maxProgress.toFloat()).coerceIn(0f, 1f)
                } else {
                    0.35f
                }
                CircularProgressRing(fraction = fraction, color = IosBlue, size = 20.dp)
            }
        }
    }
}

@Composable
private fun RedactedCallCollapsedPill(activity: LiveActivityState.CallActivity) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniAppThumb(bitmap = activity.appIcon, size = 20.dp)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = if (activity.isIncoming) "Incoming call" else "Ongoing call",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = IosGreen,
            maxLines = 1,
        )
    }
}

@Composable
private fun RedactedLiveCollapsedPill(
    appIcon: ImageBitmap?,
    appName: String,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniAppThumb(bitmap = appIcon, size = 20.dp)
        Text(
            text = "Live update from $appName",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RedactedLiveExpandedCard(
    appIcon: ImageBitmap?,
    title: String,
    subtitle: String,
    titleColor: Color = Color.White,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniAppThumb(bitmap = appIcon, size = 42.dp, cornerRadius = 11.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = MutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CollapsedCallPill(
    activity: LiveActivityState.CallActivity,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
) {
    val context = LocalContext.current
    val liveTracker = remember(context) { LiveActivityTracker(context) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MiniAppThumb(bitmap = activity.appIcon, size = 20.dp, cornerRadius = 6.dp)
        Text(
            text = if (activity.isIncoming) "Incoming" else "Calling...",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = IosGreen,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )

        if (activity.isIncoming) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(IosGreen)
                    .clickable { liveTracker.answerCall(activity.key, activity.answerIntent) },
                contentAlignment = Alignment.Center,
            ) {
                PhoneGlyph(color = Color.White, size = 12.dp)
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(IosRed)
                    .clickable { liveTracker.declineCall(activity.key, activity.declineIntent) },
                contentAlignment = Alignment.Center,
            ) {
                HangUpGlyph(color = Color.White, size = 12.dp)
            }
        } else {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(IosRed)
                    .clickable { liveTracker.declineCall(activity.key, activity.declineIntent) },
                contentAlignment = Alignment.Center,
            ) {
                HangUpGlyph(color = Color.White, size = 12.dp)
            }
        }
    }
}

@Composable
private fun CollapsedTimerPill(
    activity: LiveActivityState.TimerActivity,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
) {
    val timerText = rememberLiveChronometerText(
        baseTimeMs = activity.baseTimeMs,
        isCountDown = activity.isCountDown,
        isPaused = activity.isPaused,
        pausedFallback = activity.pausedDisplayText,
        shouldTick = isScreenOn && !isDeviceLocked && !activity.isPaused,
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimerRingGlyph(color = IosOrange, size = 17.dp)
        Spacer(modifier = Modifier.weight(1f))
        RollingDigitsText(
            text = timerText,
            style = TextStyle(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = IosOrange,
        )
    }
}

@Composable
private fun CollapsedRideDeliveryPill(activity: LiveActivityState.RideDeliveryActivity) {
    val accent = Color(activity.accentHex)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniAppThumb(bitmap = activity.appIcon, size = 20.dp)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = activity.etaBadge,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CollapsedNavigationPill(activity: LiveActivityState.NavigationActivity) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (activity.turnIcon != null) {
            MiniAppThumb(bitmap = activity.turnIcon, size = 20.dp)
        } else {
            TurnArrowGlyph(color = IosGreen, size = 17.dp)
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = activity.distanceText,
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CollapsedDownloadPill(activity: LiveActivityState.DownloadActivity) {
    val pct = if (activity.maxProgress > 0 && !activity.isIndeterminate) {
        ((activity.progress * 100f) / activity.maxProgress).roundToInt().coerceIn(0, 100)
    } else {
        0
    }
    val fraction = if (activity.maxProgress > 0 && !activity.isIndeterminate) {
        (activity.progress.toFloat() / activity.maxProgress.toFloat()).coerceIn(0f, 1f)
    } else {
        0.35f
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniAppThumb(bitmap = activity.appIcon, size = 20.dp)
        Spacer(modifier = Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressRing(fraction = fraction, color = IosBlue, size = 18.dp)
            if (activity.isIndeterminate) {
                Text(
                    text = "...",
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
            } else {
                RollingDigitsText(
                    text = "$pct%",
                    style = TextStyle(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ExpandedCallCard(
    activity: LiveActivityState.CallActivity,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
    onOpen: () -> Unit,
    onCollapse: () -> Unit,
) {
    val context = LocalContext.current
    val liveTracker = remember(context) { LiveActivityTracker(context) }
    val displayTitle = if (isDeviceLocked) {
        if (activity.isIncoming) "Incoming call" else "Calling..."
    } else {
        activity.callerName
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniAppThumb(bitmap = activity.appIcon, size = 42.dp, cornerRadius = 12.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayTitle,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (activity.isIncoming) "Incoming call from ${activity.appName}" else "Calling via ${activity.appName}...",
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = IosGreen,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (activity.isIncoming) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .clickable { liveTracker.answerCall(activity.key, activity.answerIntent) },
                    color = IosGreen,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        PhoneGlyph(color = Color.White, size = 16.dp)
                        Text(
                            text = "Answer",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .clickable { liveTracker.declineCall(activity.key, activity.declineIntent) },
                    color = IosRed,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        HangUpGlyph(color = Color.White, size = 16.dp)
                        Text(
                            text = "Decline",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            } else {
                var isMuted by remember { mutableStateOf(false) }
                var isSpeaker by remember { mutableStateOf(false) }

                Surface(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable {
                            isMuted = !isMuted
                            liveTracker.toggleMute(activity.key, activity.muteIntent)
                        },
                    color = if (isMuted) Color.White else DarkPillSurface,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Mute",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isMuted) Color.Black else Color.White,
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable {
                            isSpeaker = !isSpeaker
                            liveTracker.toggleSpeaker(activity.key, activity.speakerIntent)
                        },
                    color = if (isSpeaker) Color.White else DarkPillSurface,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Spkr",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSpeaker) Color.Black else Color.White,
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .height(42.dp)
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .clickable { liveTracker.declineCall(activity.key, activity.declineIntent) },
                    color = IosRed,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        HangUpGlyph(color = Color.White, size = 16.dp)
                        Text(
                            text = "End",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedTimerCard(
    activity: LiveActivityState.TimerActivity,
    isScreenOn: Boolean,
    isDeviceLocked: Boolean,
    onAction: (IslandNotificationAction) -> Unit,
    onOpen: () -> Unit,
) {
    val displayTime = rememberLiveChronometerText(
        baseTimeMs = activity.baseTimeMs,
        isCountDown = activity.isCountDown,
        isPaused = activity.isPaused,
        pausedFallback = activity.pausedDisplayText,
        shouldTick = isScreenOn && !isDeviceLocked && !activity.isPaused,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .let { if (isDeviceLocked) it else it.clickable(onClick = onOpen) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                TimerRingGlyph(color = IosOrange, size = 26.dp)
                Text(
                    text = activity.label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            RollingDigitsText(
                text = displayTime,
                style = TextStyle(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                ),
                color = IosOrange,
            )
        }

        if (!isDeviceLocked && activity.actions.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                activity.actions.forEachIndexed { idx, action ->
                    val isPrimary = idx == 0
                    BouncyIconButton(onClick = { onAction(action) }) {
                        Surface(
                            modifier = Modifier.height(34.dp),
                            shape = CircleShape,
                            color = if (isPrimary) IosOrange.copy(alpha = 0.22f) else DarkPillSurface,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = action.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isPrimary) IosOrange else Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedRideDeliveryCard(
    activity: LiveActivityState.RideDeliveryActivity,
    onOpen: () -> Unit,
) {
    val accent = Color(activity.accentHex)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniAppThumb(bitmap = activity.appIcon, size = 42.dp, cornerRadius = 11.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = activity.brandName,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                )
                Text(
                    text = activity.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (activity.subtitle.isNotBlank()) {
                    Text(
                        text = activity.subtitle,
                        fontSize = 12.5.sp,
                        color = SecondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.16f),
            ) {
                Text(
                    text = activity.etaBadge,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (activity.progress != null) {
            LinearProgressTrack(fraction = activity.progress, fillColor = accent)
        }
    }
}

@Composable
private fun ExpandedNavigationCard(
    activity: LiveActivityState.NavigationActivity,
    onOpen: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (activity.turnIcon != null) {
                MiniAppThumb(bitmap = activity.turnIcon, size = 44.dp, cornerRadius = 11.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(IosGreen.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    TurnArrowGlyph(color = IosGreen, size = 24.dp)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = activity.distanceText,
                    style = TextStyle(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
                Text(
                    text = activity.maneuverText,
                    fontSize = 13.5.sp,
                    color = SecondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Text(
            text = "ETA • ${activity.etaText}",
            style = TextStyle(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = IosGreen,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExpandedDownloadCard(
    activity: LiveActivityState.DownloadActivity,
    onOpen: () -> Unit,
) {
    val pct = if (activity.maxProgress > 0 && !activity.isIndeterminate) {
        ((activity.progress * 100f) / activity.maxProgress).roundToInt().coerceIn(0, 100)
    } else {
        0
    }
    val fraction = if (activity.maxProgress > 0 && !activity.isIndeterminate) {
        (activity.progress.toFloat() / activity.maxProgress.toFloat()).coerceIn(0f, 1f)
    } else {
        0.4f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniAppThumb(bitmap = activity.appIcon, size = 40.dp, cornerRadius = 11.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = activity.title,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = activity.statusDetail,
                    fontSize = 12.sp,
                    color = MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (activity.isIndeterminate) {
                Text(
                    text = "...",
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = IosBlue,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
            } else {
                RollingDigitsText(
                    text = "$pct%",
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = IosBlue,
                )
            }
        }

        LinearProgressTrack(fraction = fraction, fillColor = IosBlue)
    }
}

@Composable
private fun LinearProgressTrack(
    fraction: Float,
    fillColor: Color,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = IslandMicroSpecs.downloadProgressTween,
        label = "liveBarProgress",
    )
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp),
    ) {
        val corner = CornerRadius(size.height * 0.5f, size.height * 0.5f)
        drawRoundRect(
            color = TrackSurface,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )
        val fillW = (size.width * animated).coerceIn(0f, size.width)
        if (fillW > 0.5f) {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset.Zero,
                size = Size(fillW, size.height),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
private fun CircularProgressRing(
    fraction: Float,
    color: Color,
    size: Dp,
) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = IslandMicroSpecs.downloadProgressTween,
        label = "liveRingProgress",
    )
    Canvas(modifier = Modifier.size(size)) {
        val strokeW = 2.2.dp.toPx()
        val inset = strokeW * 0.5f
        val arcSize = Size(this.size.width - strokeW, this.size.height - strokeW)
        drawArc(
            color = TrackSurface,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeW),
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * animated,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun PhoneGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.24f, h * 0.16f)
            lineTo(w * 0.38f, h * 0.16f)
            lineTo(w * 0.44f, h * 0.36f)
            lineTo(w * 0.34f, h * 0.46f)
            quadraticTo(w * 0.42f, h * 0.62f, w * 0.54f, h * 0.66f)
            lineTo(w * 0.64f, h * 0.56f)
            lineTo(w * 0.84f, h * 0.62f)
            lineTo(w * 0.84f, h * 0.78f)
            quadraticTo(w * 0.84f, h * 0.88f, w * 0.70f, h * 0.86f)
            quadraticTo(w * 0.22f, h * 0.78f, w * 0.14f, h * 0.30f)
            quadraticTo(w * 0.12f, h * 0.16f, w * 0.24f, h * 0.16f)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
private fun HangUpGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.10f, h * 0.54f)
            quadraticTo(w * 0.50f, h * 0.26f, w * 0.90f, h * 0.54f)
            quadraticTo(w * 0.94f, h * 0.60f, w * 0.90f, h * 0.70f)
            lineTo(w * 0.72f, h * 0.72f)
            quadraticTo(w * 0.66f, h * 0.72f, w * 0.64f, h * 0.64f)
            lineTo(w * 0.63f, h * 0.56f)
            quadraticTo(w * 0.50f, h * 0.50f, w * 0.37f, h * 0.56f)
            lineTo(w * 0.36f, h * 0.64f)
            quadraticTo(w * 0.34f, h * 0.72f, w * 0.28f, h * 0.72f)
            lineTo(w * 0.10f, h * 0.70f)
            quadraticTo(w * 0.06f, h * 0.60f, w * 0.10f, h * 0.54f)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
private fun TimerRingGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(
            color = color,
            radius = w * 0.36f,
            center = Offset(w * 0.5f, h * 0.54f),
            style = stroke,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.42f, h * 0.10f),
            end = Offset(w * 0.58f, h * 0.10f),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.54f),
            end = Offset(w * 0.50f, h * 0.32f),
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.50f, h * 0.54f),
            end = Offset(w * 0.66f, h * 0.60f),
            strokeWidth = 1.7.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun TurnArrowGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val stem = Path().apply {
            moveTo(w * 0.34f, h * 0.84f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.76f, h * 0.38f)
        }
        drawPath(path = stem, color = color, style = stroke)
        val head = Path().apply {
            moveTo(w * 0.58f, h * 0.20f)
            lineTo(w * 0.78f, h * 0.38f)
            lineTo(w * 0.58f, h * 0.56f)
        }
        drawPath(path = head, color = color, style = stroke)
    }
}

@Composable
private fun MiniAppThumb(
    bitmap: ImageBitmap?,
    size: Dp,
    cornerRadius: Dp = 6.dp,
) {
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val modifier = Modifier
        .size(size)
        .clip(shape)
        .border(0.5.dp, Color.White.copy(alpha = 0.14f), shape)

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier.background(FallbackTileBrush))
    }
}

@Composable
private fun rememberLiveChronometerText(
    baseTimeMs: Long,
    isCountDown: Boolean,
    isPaused: Boolean,
    pausedFallback: String,
    shouldTick: Boolean,
): String {
    var nowElapsedMs by remember(baseTimeMs, isPaused) {
        mutableLongStateOf(SystemClock.elapsedRealtime())
    }
    LaunchedEffect(shouldTick, baseTimeMs, isPaused) {
        if (!shouldTick || isPaused) return@LaunchedEffect
        nowElapsedMs = SystemClock.elapsedRealtime()
        while (isActive) {
            delay(1000L)
            nowElapsedMs = SystemClock.elapsedRealtime()
        }
    }
    if (isPaused) return pausedFallback
    val deltaMs = if (isCountDown) {
        (baseTimeMs - nowElapsedMs).coerceAtLeast(0L)
    } else {
        (nowElapsedMs - baseTimeMs).coerceAtLeast(0L)
    }
    return formatChrono(deltaMs)
}

private fun formatChrono(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    val secStr = if (secs < 10L) "0$secs" else secs.toString()
    return if (hours > 0L) {
        val minStr = if (mins < 10L) "0$mins" else mins.toString()
        "$hours:$minStr:$secStr"
    } else {
        "$mins:$secStr"
    }
}

package com.rishav.glassui.ui.home

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rishav.glassui.core.glass.AppleHairlineDivider
import com.rishav.glassui.core.glass.AppleIcons
import com.rishav.glassui.core.glass.AppleSearchBar
import com.rishav.glassui.core.glass.AppleSettingsGroup
import com.rishav.glassui.core.glass.AppleSettingsRow
import com.rishav.glassui.core.system.SystemPopupController
import com.rishav.glassui.feature.island.IslandNotificationListener
import com.rishav.glassui.feature.island.IslandOverlayService
import com.rishav.glassui.feature.island.IslandPreferences
import com.rishav.glassui.ui.theme.AppleColors

enum class SettingsRoute {
    HOME,
    LAYOUT,
    LIVE_ACTIVITIES,
    SYSTEM_IDLE,
    WIDGETS,
    LOCK_WIDGETS,
    PRIVACY,
    PERMISSIONS,
}

@Composable
fun GlassAppScreen(
    initialRoute: SettingsRoute = SettingsRoute.HOME,
    routeToken: Int = 0,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferences = remember(context) { IslandPreferences.getInstance(context) }

    val islandConfig by preferences.config.collectAsStateWithLifecycle()
    val blockedPackages by preferences.blockedPackages.collectAsStateWithLifecycle()

    var currentRoute by rememberSaveable { mutableStateOf(initialRoute) }
    var status by remember { mutableStateOf(readPermissionStatus(context)) }
    var hasWriteSecureSettings by remember {
        mutableStateOf(SystemPopupController.hasPermission(context))
    }
    var isPopupHidden by remember {
        mutableStateOf(SystemPopupController.isSystemPopupHidden(context))
    }
    var showBlocklistSheet by remember { mutableStateOf(false) }

    LaunchedEffect(initialRoute, routeToken) {
        if (initialRoute != SettingsRoute.HOME) {
            currentRoute = initialRoute
        }
    }

    LaunchedEffect(context, preferences) {
        SystemPopupController.syncDefaultOnAppOpen(context, preferences)
        hasWriteSecureSettings = SystemPopupController.hasPermission(context)
        isPopupHidden = SystemPopupController.isSystemPopupHidden(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                SystemPopupController.syncDefaultOnAppOpen(context, preferences)
                status = readPermissionStatus(context)
                hasWriteSecureSettings = SystemPopupController.hasPermission(context)
                isPopupHidden = SystemPopupController.isSystemPopupHidden(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = currentRoute != SettingsRoute.HOME) {
        currentRoute = SettingsRoute.HOME
    }

    val coreActive = status.accessibilityService && status.notificationAccess
    val activeLiveCount = listOf(
        islandConfig.enableCalls,
        islandConfig.enableTimers,
        islandConfig.enableRidesDelivery,
        islandConfig.enableNavigation,
        islandConfig.enableDownloads,
        islandConfig.enableSplitBubble,
    ).count { it }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleColors.Background),
    ) {
        AnimatedContent(
            targetState = currentRoute,
            transitionSpec = {
                val slideSpec = tween<IntOffset>(durationMillis = 280, easing = FastOutSlowInEasing)
                val fadeSpec = tween<Float>(durationMillis = 280, easing = FastOutSlowInEasing)
                if (targetState != SettingsRoute.HOME && initialState == SettingsRoute.HOME) {
                    slideInHorizontally(animationSpec = slideSpec) { it } togetherWith
                        (slideOutHorizontally(animationSpec = slideSpec) { -it / 3 } +
                            fadeOut(animationSpec = fadeSpec, targetAlpha = 0.65f))
                } else {
                    (slideInHorizontally(animationSpec = slideSpec) { -it / 3 } +
                        fadeIn(animationSpec = fadeSpec, initialAlpha = 0.65f)) togetherWith
                        slideOutHorizontally(animationSpec = slideSpec) { it }
                }
            },
            label = "appleSettingsNavigation",
        ) { route ->
            when (route) {
                SettingsRoute.HOME -> SettingsHubScreen(
                    coreActive = coreActive,
                    activeLiveCount = activeLiveCount,
                    blockedCount = blockedPackages.size,
                    onNavigate = { currentRoute = it },
                )

                SettingsRoute.LAYOUT -> IslandLayoutScreen(
                    context = context,
                    config = islandConfig,
                    preferences = preferences,
                    onBack = { currentRoute = SettingsRoute.HOME },
                )

                SettingsRoute.LIVE_ACTIVITIES -> LiveActivitiesScreen(
                    config = islandConfig,
                    preferences = preferences,
                    onBack = { currentRoute = SettingsRoute.HOME },
                )

                SettingsRoute.SYSTEM_IDLE -> SystemIdleScreen(
                    config = islandConfig,
                    preferences = preferences,
                    onBack = { currentRoute = SettingsRoute.HOME },
                )

                SettingsRoute.WIDGETS -> WidgetsHubScreen(
                    context = context,
                    initialTab = WidgetsTab.HOME_SCREEN,
                    onOpenPermissions = { currentRoute = SettingsRoute.PERMISSIONS },
                    onBack = { currentRoute = SettingsRoute.HOME },
                )

                SettingsRoute.LOCK_WIDGETS -> WidgetsHubScreen(
                    context = context,
                    initialTab = WidgetsTab.LOCK_SCREEN,
                    onOpenPermissions = { currentRoute = SettingsRoute.PERMISSIONS },
                    onBack = { currentRoute = SettingsRoute.HOME },
                )

                SettingsRoute.PRIVACY -> PrivacySecurityScreen(
                    context = context,
                    config = islandConfig,
                    blockedCount = blockedPackages.size,
                    hasWriteSecureSettings = hasWriteSecureSettings,
                    isPopupHidden = isPopupHidden,
                    preferences = preferences,
                    onOpenBlocklist = { showBlocklistSheet = true },
                    onPopupStateChanged = { granted, hidden ->
                        hasWriteSecureSettings = granted
                        isPopupHidden = hidden
                    },
                    onBack = { currentRoute = SettingsRoute.HOME },
                )

                SettingsRoute.PERMISSIONS -> PermissionsSetupScreen(
                    context = context,
                    status = status,
                    onBack = { currentRoute = SettingsRoute.HOME },
                )
            }
        }

        if (showBlocklistSheet) {
            PrivacyBlocklistSheet(
                blockedPackages = blockedPackages,
                onTogglePackage = preferences::toggleBlockedPackage,
                onAddBlockedPackages = preferences::addBlockedPackages,
                onClearBlockedPackages = preferences::clearBlockedPackages,
                onDismiss = { showBlocklistSheet = false },
            )
        }
    }
}

@Immutable
private data class SettingsSearchEntry(
    val title: String,
    val section: String,
    val keywords: String,
    val route: SettingsRoute,
    val icon: ImageVector,
    val iconColor: Color,
)

private val SettingsSearchIndex: List<SettingsSearchEntry> by lazy {
    listOf(
        SettingsSearchEntry(
            title = "Island Layout & Presets",
            section = "Island Layout",
            keywords = "compact standard wide size width height position offset",
            route = SettingsRoute.LAYOUT,
            icon = AppleIcons.PillWidget,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Send Test Notification",
            section = "Island Layout",
            keywords = "preview alert test banner spring",
            route = SettingsRoute.LAYOUT,
            icon = AppleIcons.Bell,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Animation Speed",
            section = "Island Layout",
            keywords = "motion snappy balanced fluid liquid speed",
            route = SettingsRoute.LAYOUT,
            icon = AppleIcons.Waveform,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Hide When Idle",
            section = "Island Layout",
            keywords = "idle auto hide pill",
            route = SettingsRoute.LAYOUT,
            icon = AppleIcons.EyeOff,
            iconColor = AppleColors.Gray,
        ),
        SettingsSearchEntry(
            title = "Invert Swipe Direction",
            section = "Island Layout",
            keywords = "swipe left right gesture",
            route = SettingsRoute.LAYOUT,
            icon = AppleIcons.Swap,
            iconColor = AppleColors.Indigo,
        ),
        SettingsSearchEntry(
            title = "Battery-Saver Waveform (Static)",
            section = "Island Layout",
            keywords = "static waveform music fps battery",
            route = SettingsRoute.LAYOUT,
            icon = AppleIcons.Waveform,
            iconColor = AppleColors.Purple,
        ),
        SettingsSearchEntry(
            title = "Landscape Mode",
            section = "Island Layout",
            keywords = "landscape camera cutout rotation horizontal top hide fullscreen",
            route = SettingsRoute.LAYOUT,
            icon = AppleIcons.LandscapeScreen,
            iconColor = AppleColors.Orange,
        ),
        SettingsSearchEntry(
            title = "Calls & VoIP",
            section = "Live Activities",
            keywords = "call phone whatsapp incoming ongoing",
            route = SettingsRoute.LIVE_ACTIVITIES,
            icon = AppleIcons.Phone,
            iconColor = AppleColors.Green,
        ),
        SettingsSearchEntry(
            title = "Timers & Stopwatches",
            section = "Live Activities",
            keywords = "timer clock countdown stopwatch alarm",
            route = SettingsRoute.LIVE_ACTIVITIES,
            icon = AppleIcons.Timer,
            iconColor = AppleColors.Orange,
        ),
        SettingsSearchEntry(
            title = "Rides & Deliveries",
            section = "Live Activities",
            keywords = "uber ola rapido swiggy zomato blinkit zepto delivery eta",
            route = SettingsRoute.LIVE_ACTIVITIES,
            icon = AppleIcons.Car,
            iconColor = AppleColors.Teal,
        ),
        SettingsSearchEntry(
            title = "Maps Navigation",
            section = "Live Activities",
            keywords = "maps turn direction navigation distance",
            route = SettingsRoute.LIVE_ACTIVITIES,
            icon = AppleIcons.NavArrow,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Live Downloads",
            section = "Live Activities",
            keywords = "download progress play store install",
            route = SettingsRoute.LIVE_ACTIVITIES,
            icon = AppleIcons.Download,
            iconColor = AppleColors.Indigo,
        ),
        SettingsSearchEntry(
            title = "Companion Split-Bubble",
            section = "Live Activities",
            keywords = "split bubble secondary metaball dual",
            route = SettingsRoute.LIVE_ACTIVITIES,
            icon = AppleIcons.SplitBubble,
            iconColor = AppleColors.Purple,
        ),
        SettingsSearchEntry(
            title = "Bluetooth & Audio Devices",
            section = "System & Idle",
            keywords = "bluetooth earbuds headphones airpods audio",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.Bluetooth,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Low Battery & Saver",
            section = "System & Idle",
            keywords = "low battery power saver charging",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.LowBattery,
            iconColor = AppleColors.Red,
        ),
        SettingsSearchEntry(
            title = "Flashlight Indicator",
            section = "System & Idle",
            keywords = "torch flashlight light",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.Flashlight,
            iconColor = AppleColors.Orange,
        ),
        SettingsSearchEntry(
            title = "Recording, Hotspot & VPN",
            section = "System & Idle",
            keywords = "screen audio recording hotspot vpn badge",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.Radar,
            iconColor = AppleColors.Teal,
        ),
        SettingsSearchEntry(
            title = "Unlock Animation",
            section = "System & Idle",
            keywords = "unlock padlock shackle lock",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.Unlock,
            iconColor = AppleColors.Green,
        ),
        SettingsSearchEntry(
            title = "Show Offline Idle Pill",
            section = "System & Idle",
            keywords = "idle pill widget clock battery alarm",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.PillWidget,
            iconColor = AppleColors.Purple,
        ),
        SettingsSearchEntry(
            title = "Clock & Date",
            section = "System & Idle",
            keywords = "idle widget clock time date",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.Clock,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Battery Level",
            section = "System & Idle",
            keywords = "idle widget battery level percentage",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.BoltBattery,
            iconColor = AppleColors.Green,
        ),
        SettingsSearchEntry(
            title = "Next Alarm",
            section = "System & Idle",
            keywords = "idle widget next alarm schedule",
            route = SettingsRoute.SYSTEM_IDLE,
            icon = AppleIcons.Alarm,
            iconColor = AppleColors.Orange,
        ),
        SettingsSearchEntry(
            title = "Privacy Blocklist",
            section = "Privacy & Security",
            keywords = "blocklist hidden apps upi banking otp privacy",
            route = SettingsRoute.PRIVACY,
            icon = AppleIcons.Shield,
            iconColor = AppleColors.Indigo,
        ),
        SettingsSearchEntry(
            title = "Hide Completely on Lock Screen",
            section = "Privacy & Security",
            keywords = "lock screen lockscreen redacted privacy music",
            route = SettingsRoute.PRIVACY,
            icon = AppleIcons.Lock,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Hide System Pop-ups",
            section = "Privacy & Security",
            keywords = "popup pop-up heads up banners adb system",
            route = SettingsRoute.PRIVACY,
            icon = AppleIcons.Layers,
            iconColor = AppleColors.Orange,
        ),
        SettingsSearchEntry(
            title = "Per-App Floating Banners",
            section = "Privacy & Security",
            keywords = "floating notification channels app settings",
            route = SettingsRoute.PRIVACY,
            icon = AppleIcons.Tune,
            iconColor = AppleColors.Gray,
        ),
        SettingsSearchEntry(
            title = "Permissions & Setup",
            section = "Permissions",
            keywords = "permissions setup status",
            route = SettingsRoute.PERMISSIONS,
            icon = AppleIcons.Accessibility,
            iconColor = AppleColors.Gray,
        ),
        SettingsSearchEntry(
            title = "Notification Access",
            section = "Permissions",
            keywords = "notification listener access permission",
            route = SettingsRoute.PERMISSIONS,
            icon = AppleIcons.Bell,
            iconColor = AppleColors.Red,
        ),
        SettingsSearchEntry(
            title = "Accessibility Service",
            section = "Permissions",
            keywords = "accessibility overlay service permission",
            route = SettingsRoute.PERMISSIONS,
            icon = AppleIcons.Accessibility,
            iconColor = AppleColors.Blue,
        ),
        SettingsSearchEntry(
            title = "Battery Unrestricted",
            section = "Permissions",
            keywords = "battery optimization background unrestricted",
            route = SettingsRoute.PERMISSIONS,
            icon = AppleIcons.BoltBattery,
            iconColor = AppleColors.Green,
        ),
        SettingsSearchEntry(
            title = "Nothing Widgets",
            section = "Nothing Widgets",
            keywords = "nothing widgets home screen clock battery photo frame",
            route = SettingsRoute.WIDGETS,
            icon = AppleIcons.WidgetGrid,
            iconColor = Color(0xFFD71921),
        ),
        SettingsSearchEntry(
            title = "Photo Widget",
            section = "Nothing Widgets",
            keywords = "photo frame widget gallery monochrome circle squircle rounded",
            route = SettingsRoute.WIDGETS,
            icon = AppleIcons.PhotoFrame,
            iconColor = Color(0xFFD71921),
        ),
        SettingsSearchEntry(
            title = "Clock Widget",
            section = "Nothing Widgets",
            keywords = "dot matrix clock widget time 24h red accent",
            route = SettingsRoute.WIDGETS,
            icon = AppleIcons.Clock,
            iconColor = Color(0xFFD71921),
        ),
        SettingsSearchEntry(
            title = "Battery Widget",
            section = "Nothing Widgets",
            keywords = "battery ring widget circular dot percentage charging",
            route = SettingsRoute.WIDGETS,
            icon = AppleIcons.BoltBattery,
            iconColor = Color(0xFFD71921),
        ),
        SettingsSearchEntry(
            title = "Lock Screen Widgets",
            section = "Nothing Widgets",
            keywords = "lock screen lockscreen widgets battery date photo day progress glass amoled",
            route = SettingsRoute.LOCK_WIDGETS,
            icon = AppleIcons.Lock,
            iconColor = Color(0xFFD71921),
        ),
    )
}

@Composable
private fun SettingsHubScreen(
    coreActive: Boolean,
    activeLiveCount: Int,
    blockedCount: Int,
    onNavigate: (SettingsRoute) -> Unit,
) {
    val listState = rememberLazyListState()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val trimmedQuery = remember(searchQuery) { searchQuery.trim() }
    val isSearching = trimmedQuery.isNotEmpty()
    val searchMatches by remember(trimmedQuery) {
        derivedStateOf {
            if (trimmedQuery.isEmpty()) {
                emptyList()
            } else {
                SettingsSearchIndex.filter { entry ->
                    entry.title.contains(trimmedQuery, ignoreCase = true) ||
                        entry.section.contains(trimmedQuery, ignoreCase = true) ||
                        entry.keywords.contains(trimmedQuery, ignoreCase = true)
                }
            }
        }
    }

    val collapseThresholdPx = with(LocalDensity.current) { 36.dp.toPx().toInt() }
    val showCollapsedTitle by remember(collapseThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > collapseThresholdPx
        }
    }
    val topBarAlpha by animateFloatAsState(
        targetValue = if (showCollapsedTitle) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "collapsedBarAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleColors.Background),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item(key = "largeHeaderAndSearch") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "GLASS UI",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp,
                            color = AppleColors.LabelPrimary,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (coreActive) AppleColors.MatrixGreen.copy(alpha = 0.16f) else AppleColors.NothingRed.copy(alpha = 0.16f))
                                .border(
                                    width = 1.dp,
                                    color = if (coreActive) AppleColors.MatrixGreen.copy(alpha = 0.4f) else AppleColors.NothingRed.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (coreActive) "ACTIVE" else "STANDBY",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.2.sp,
                                color = if (coreActive) AppleColors.MatrixGreen else AppleColors.NothingRed,
                            )
                        }
                    }
                    AppleSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = "Search settings & controls...",
                        containerColor = AppleColors.CardSurface,
                    )
                }
            }

            if (isSearching) {
                item(key = "searchResults") {
                    if (searchMatches.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp)
                                .animateItem(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No settings found",
                                fontSize = 15.sp,
                                color = AppleColors.LabelSecondary,
                            )
                        }
                    } else {
                        AppleSettingsGroup(modifier = Modifier.animateItem()) {
                            searchMatches.forEachIndexed { idx, entry ->
                                AppleSettingsRow(
                                    title = entry.title,
                                    subtitle = entry.section,
                                    icon = entry.icon,
                                    iconColor = entry.iconColor,
                                    onClick = {
                                        searchQuery = ""
                                        onNavigate(entry.route)
                                    },
                                )
                                if (idx < searchMatches.lastIndex) {
                                    AppleHairlineDivider(hasLeadingIcon = true)
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "heroStatusCard") {
                    HeroIslandStatusCard(
                        coreActive = coreActive,
                        onClick = { onNavigate(SettingsRoute.PERMISSIONS) },
                        modifier = Modifier.animateItem(),
                    )
                }

                item(key = "bentoRow1") {
                    Row(
                        modifier = Modifier.fillMaxWidth().animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BentoFeatureCard(
                            title = "Island Layout",
                            subtitle = "Position & Custom Sizes",
                            icon = AppleIcons.PillWidget,
                            iconColor = AppleColors.Blue,
                            onClick = { onNavigate(SettingsRoute.LAYOUT) },
                            modifier = Modifier.weight(1f),
                            badgeText = "CUSTOM",
                        )
                        BentoFeatureCard(
                            title = "Live Activities",
                            subtitle = "VoIP, Timers & Rides",
                            icon = AppleIcons.Timer,
                            iconColor = AppleColors.Orange,
                            onClick = { onNavigate(SettingsRoute.LIVE_ACTIVITIES) },
                            modifier = Modifier.weight(1f),
                            badgeText = "$activeLiveCount ON",
                        )
                    }
                }

                item(key = "bentoRow2") {
                    Row(
                        modifier = Modifier.fillMaxWidth().animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BentoFeatureCard(
                            title = "System & Idle",
                            subtitle = "Audio, Battery & Clock",
                            icon = AppleIcons.Radar,
                            iconColor = AppleColors.Purple,
                            onClick = { onNavigate(SettingsRoute.SYSTEM_IDLE) },
                            modifier = Modifier.weight(1f),
                        )
                        BentoFeatureCard(
                            title = "Nothing Widgets",
                            subtitle = "Clock, Battery & Photo",
                            icon = AppleIcons.WidgetGrid,
                            iconColor = AppleColors.NothingRed,
                            onClick = { onNavigate(SettingsRoute.WIDGETS) },
                            modifier = Modifier.weight(1f),
                            badgeText = "WIDGETS",
                        )
                    }
                }

                item(key = "bentoRow3") {
                    Row(
                        modifier = Modifier.fillMaxWidth().animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BentoFeatureCard(
                            title = "Privacy & Block",
                            subtitle = "Screen Share & OTPs",
                            icon = AppleIcons.Shield,
                            iconColor = AppleColors.MatrixGreen,
                            onClick = { onNavigate(SettingsRoute.PRIVACY) },
                            modifier = Modifier.weight(1f),
                            badgeText = if (blockedCount > 0) "$blockedCount HIDDEN" else "PROTECTED",
                        )
                        BentoFeatureCard(
                            title = "Permissions",
                            subtitle = "Service Setup Status",
                            icon = AppleIcons.Accessibility,
                            iconColor = AppleColors.MutedSlate,
                            onClick = { onNavigate(SettingsRoute.PERMISSIONS) },
                            modifier = Modifier.weight(1f),
                            badgeText = if (coreActive) "READY" else "ACTION",
                        )
                    }
                }

                item(key = "footer") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "GlassUI · Nothing OS Engine · 100% Offline",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp,
                        color = AppleColors.LabelTertiary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (topBarAlpha > 0.01f) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = topBarAlpha }
                    .background(AppleColors.Background)
                    .statusBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "GlassUI",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        color = AppleColors.LabelPrimary,
                    )
                }
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = AppleColors.SurfaceElevated,
                )
            }
        }
    }
}

@Composable
private fun HeroIslandStatusCard(
    coreActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val cardShape = RoundedCornerShape(20.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1.0f,
        animationSpec = tween(durationMillis = 90),
        label = "heroPressScale",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(cardShape)
            .background(AppleColors.CardSurface)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(AppleColors.GlassBorderTop, AppleColors.GlassBorderBottom)
                ),
                shape = cardShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    onClick()
                },
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 130.dp, height = 34.dp)
                .clip(CircleShape)
                .background(Color.Black)
                .border(
                    width = 0.8.dp,
                    color = Color.White.copy(alpha = 0.12f),
                    shape = CircleShape,
                )
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF07080B)),
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (coreActive) AppleColors.MatrixGreen else AppleColors.NothingRed),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(width = 2.dp, height = 8.dp).clip(CircleShape).background(AppleColors.IceWhite))
                    Box(modifier = Modifier.size(width = 2.dp, height = 12.dp).clip(CircleShape).background(AppleColors.IceWhite))
                    Box(modifier = Modifier.size(width = 2.dp, height = 6.dp).clip(CircleShape).background(AppleColors.IceWhite))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Dynamic Island Service",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppleColors.LabelPrimary,
                )
                Text(
                    text = if (coreActive) "Active · On-Device Processing" else "Tap to finish setup & permissions",
                    fontSize = 13.sp,
                    color = if (coreActive) AppleColors.MatrixGreen else AppleColors.Orange,
                )
            }
            Icon(
                imageVector = AppleIcons.ChevronRight,
                contentDescription = null,
                tint = AppleColors.LabelSecondary,
                modifier = Modifier.size(16.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("120HZ", "0% IDLE DRAIN", "OFFLINE").forEach { tag ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppleColors.ElevatedSurface)
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tag,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp,
                        color = AppleColors.LabelSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = tween(durationMillis = 90),
        label = "bentoPressScale",
    )
    val cardShape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(cardShape)
            .background(AppleColors.CardSurface)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(AppleColors.GlassBorderTop, AppleColors.GlassBorderBottom)
                ),
                shape = cardShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    onClick()
                },
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AppleColors.ElevatedSurface)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = AppleColors.LabelSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppleColors.LabelPrimary,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = AppleColors.LabelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun readPermissionStatus(context: Context): PermissionStatus {
    val pkg = context.packageName
    val notificationManager = context.getSystemService(NotificationManager::class.java)
    val notificationAccess = notificationManager?.isNotificationListenerAccessGranted(
        ComponentName(context, IslandNotificationListener::class.java),
    ) == true

    val accessibilityService = IslandOverlayService.isIslandAccessibilityEnabled(context)

    val powerManager = context.getSystemService(PowerManager::class.java)
    val batteryUnrestricted = powerManager?.isIgnoringBatteryOptimizations(pkg) == true

    return PermissionStatus(
        notificationAccess = notificationAccess,
        accessibilityService = accessibilityService,
        batteryUnrestricted = batteryUnrestricted,
    )
}

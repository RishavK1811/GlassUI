package com.rishav.glassui.ui.home

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rishav.glassui.core.glass.AppleActionRow
import com.rishav.glassui.core.glass.AppleHairlineDivider
import com.rishav.glassui.core.glass.AppleIcons
import com.rishav.glassui.core.glass.AppleSegmentedControl
import com.rishav.glassui.core.glass.AppleSettingsGroup
import com.rishav.glassui.core.glass.AppleSettingsRow
import com.rishav.glassui.core.glass.AppleSettingsToggleRow
import com.rishav.glassui.core.glass.AppleSliderRow
import com.rishav.glassui.core.glass.AppleSubScreenScaffold
import com.rishav.glassui.feature.island.IslandOverlayService
import com.rishav.glassui.feature.widgets.LockScreenWidgetStrip
import com.rishav.glassui.feature.widgets.LockWidgetConfig
import com.rishav.glassui.feature.widgets.LockWidgetSnapshot
import com.rishav.glassui.feature.widgets.NothingBatteryWidgetProvider
import com.rishav.glassui.feature.widgets.NothingClockWidgetProvider
import com.rishav.glassui.feature.widgets.NothingPhotoWidgetProvider
import com.rishav.glassui.feature.widgets.NothingWidgetRenderer
import com.rishav.glassui.feature.widgets.WidgetConfig
import com.rishav.glassui.feature.widgets.WidgetPrefs
import com.rishav.glassui.feature.widgets.readLockWidgetSnapshot
import com.rishav.glassui.ui.theme.AppleColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class WidgetsTab(val label: String) {
    HOME_SCREEN("Home Screen"),
    LOCK_SCREEN("Lock Screen"),
}

private val NothingRed = Color(0xFFD71921)
private val NothingCardBg = Color(0xFF161618)
private val NothingBorder = Color(0xFF2C2C2E)
private val LockMockupBg = Color(0xFF08080A)
private const val PIN_FALLBACK_MESSAGE = "Long-press your home screen -> Widgets -> GlassUI"

@Composable
internal fun WidgetsHubScreen(
    context: Context,
    initialTab: WidgetsTab = WidgetsTab.HOME_SCREEN,
    onOpenPermissions: () -> Unit = {},
    onBack: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember(context) { WidgetPrefs.getInstance(context) }
    val homeConfig by prefs.config.collectAsStateWithLifecycle()
    val lockConfig by prefs.lockConfig.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var batterySnapshot by remember {
        mutableStateOf(NothingBatteryWidgetProvider.readLiveBatterySnapshot(context))
    }
    var lockSnapshot by remember {
        mutableStateOf(readLockWidgetSnapshot(context))
    }
    var isAccessibilityEnabled by remember {
        mutableStateOf(IslandOverlayService.isIslandAccessibilityEnabled(context))
    }
    var isImportingHomePhotos by remember { mutableStateOf(false) }
    var isImportingLockPhotos by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        batterySnapshot = NothingBatteryWidgetProvider.readLiveBatterySnapshot(context)
        lockSnapshot = readLockWidgetSnapshot(context)
        isAccessibilityEnabled = IslandOverlayService.isIslandAccessibilityEnabled(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityEnabled = IslandOverlayService.isIslandAccessibilityEnabled(context)
                batterySnapshot = NothingBatteryWidgetProvider.readLiveBatterySnapshot(context)
                lockSnapshot = readLockWidgetSnapshot(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val homePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(WidgetConfig.MAX_PHOTOS),
    ) { uris ->
        if (uris.isEmpty() || isImportingHomePhotos) return@rememberLauncherForActivityResult
        scope.launch {
            isImportingHomePhotos = true
            val imported = withContext(Dispatchers.IO) {
                prefs.importPhotosFromUris(uris)
            }
            if (imported.isNotEmpty()) {
                prefs.setPhotoPaths(imported, activeIndex = 0)
                NothingPhotoWidgetProvider.refreshAll(context)
            }
            isImportingHomePhotos = false
        }
    }

    val lockPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(WidgetConfig.MAX_PHOTOS),
    ) { uris ->
        if (uris.isEmpty() || isImportingLockPhotos) return@rememberLauncherForActivityResult
        scope.launch {
            isImportingLockPhotos = true
            val imported = withContext(Dispatchers.IO) {
                prefs.importLockPhotosFromUris(uris)
            }
            if (imported.isNotEmpty()) {
                prefs.setLockPhotoPaths(imported, activeIndex = 0)
            }
            isImportingLockPhotos = false
        }
    }

    fun pinWidget(providerClass: Class<out AppWidgetProvider>) {
        requestPinWidget(
            context = context,
            providerClass = providerClass,
            onFallbackMessage = {
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(PIN_FALLBACK_MESSAGE)
                }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleColors.Background),
    ) {
        AppleSubScreenScaffold(
            title = "Nothing Widgets",
            onBack = onBack,
        ) {
            item(key = "widgetsModeTabs") {
                AppleSegmentedControl(
                    options = WidgetsTab.entries,
                    isSelected = { it == selectedTab },
                    labelFor = { it.label },
                    onSelect = { tab ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = tab
                    },
                )
            }

            if (selectedTab == WidgetsTab.HOME_SCREEN) {
                item(key = "widgetPreviews") {
                    AppleSettingsGroup(
                        title = "WIDGET PREVIEWS",
                        footer = "100% offline widgets rendered natively with zero background polling or extra permissions.",
                    ) {
                        ClockPreviewCard(
                            use24Hour = homeConfig.clockUse24Hour,
                            showRedAccent = homeConfig.showRedAccent,
                            onAddToHome = { pinWidget(NothingClockWidgetProvider::class.java) },
                        )
                        AppleHairlineDivider(hasLeadingIcon = false)
                        BatteryPreviewCard(
                            levelPercent = batterySnapshot.first,
                            isCharging = batterySnapshot.second,
                            showRedAccent = homeConfig.showRedAccent,
                            onRefresh = {
                                batterySnapshot = NothingBatteryWidgetProvider.readLiveBatterySnapshot(context)
                                NothingBatteryWidgetProvider.refreshAll(context)
                            },
                            onAddToHome = { pinWidget(NothingBatteryWidgetProvider::class.java) },
                        )
                        AppleHairlineDivider(hasLeadingIcon = false)
                        PhotoPreviewCard(
                            config = homeConfig,
                            onCyclePreview = {
                                if (homeConfig.photoPaths.size > 1) {
                                    prefs.cycleNextPhoto()
                                    NothingPhotoWidgetProvider.refreshAll(context)
                                }
                            },
                            onAddToHome = { pinWidget(NothingPhotoWidgetProvider::class.java) },
                        )
                    }
                }

                item(key = "photoFrameSettings") {
                    AppleSettingsGroup(
                        title = "PHOTO FRAME SETTINGS",
                        footer = "Photos are downscaled to private storage so home screen frames stay crisp with zero storage permissions.",
                    ) {
                        AppleSettingsRow(
                            title = "Select Photos (Up to 5)",
                            subtitle = if (isImportingHomePhotos) {
                                "Optimizing photos..."
                            } else if (homeConfig.photoPaths.isEmpty()) {
                                "Tap to pick up to 5 photos"
                            } else if (homeConfig.photoTapAction == WidgetConfig.TAP_CYCLE && homeConfig.photoPaths.size > 1) {
                                "Tap left/right on widget to cycle"
                            } else {
                                "Tap widget on Home to open settings"
                            },
                            valueText = "${homeConfig.photoPaths.size}/5",
                            icon = AppleIcons.PhotoFrame,
                            iconColor = NothingRed,
                            onClick = {
                                if (!isImportingHomePhotos) {
                                    homePhotoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                            },
                        )
                        AppleHairlineDivider(hasLeadingIcon = false)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Frame Shape",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = AppleColors.LabelPrimary,
                                maxLines = 1,
                            )
                            AppleSegmentedControl(
                                options = WidgetConfig.PHOTO_SHAPE_OPTIONS,
                                isSelected = { it == homeConfig.photoFrameShape },
                                labelFor = { it },
                                onSelect = { shape ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    prefs.update(photoFrameShape = shape)
                                    NothingPhotoWidgetProvider.refreshAll(context)
                                },
                            )
                        }
                        AppleHairlineDivider(hasLeadingIcon = false)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Filter",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = AppleColors.LabelPrimary,
                                maxLines = 1,
                            )
                            AppleSegmentedControl(
                                options = WidgetConfig.PHOTO_FILTER_OPTIONS,
                                isSelected = { it == homeConfig.photoFilterMode },
                                labelFor = { it },
                                onSelect = { mode ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    prefs.update(photoFilterMode = mode)
                                    NothingPhotoWidgetProvider.refreshAll(context)
                                },
                            )
                        }
                        AppleHairlineDivider(hasLeadingIcon = false)
                        AppleSettingsToggleRow(
                            title = "Nothing Frame Bezel",
                            checked = homeConfig.photoShowFrame,
                            icon = AppleIcons.Layers,
                            iconColor = AppleColors.Gray,
                            onCheckedChange = { enabled ->
                                prefs.update(photoShowFrame = enabled)
                                NothingPhotoWidgetProvider.refreshAll(context)
                            },
                        )
                        AppleHairlineDivider(hasLeadingIcon = true)
                        AppleSettingsToggleRow(
                            title = "Page Indicator Dots",
                            checked = homeConfig.photoShowDots,
                            icon = AppleIcons.SplitBubble,
                            iconColor = NothingRed,
                            onCheckedChange = { enabled ->
                                prefs.update(photoShowDots = enabled)
                                NothingPhotoWidgetProvider.refreshAll(context)
                            },
                        )
                        AppleHairlineDivider(hasLeadingIcon = false)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Tap Behavior",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = AppleColors.LabelPrimary,
                                maxLines = 1,
                            )
                            AppleSegmentedControl(
                                options = WidgetConfig.PHOTO_TAP_OPTIONS,
                                isSelected = { it == homeConfig.photoTapAction },
                                labelFor = { option ->
                                    if (option == WidgetConfig.TAP_CYCLE) "Cycle Photos" else "Open Settings"
                                },
                                onSelect = { action ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    prefs.update(photoTapAction = action)
                                    NothingPhotoWidgetProvider.refreshAll(context)
                                },
                            )
                        }
                        if (homeConfig.photoPaths.isNotEmpty()) {
                            AppleHairlineDivider(hasLeadingIcon = false)
                            AppleActionRow(
                                title = "Clear Photos",
                                color = AppleColors.Red,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            prefs.clearPhotos()
                                        }
                                        NothingPhotoWidgetProvider.refreshAll(context)
                                    }
                                },
                            )
                        }
                    }
                }

                item(key = "clockSettings") {
                    AppleSettingsGroup(
                        title = "CLOCK SETTINGS",
                        footer = "Uses Android TextClock to refresh every minute at 0% CPU.",
                    ) {
                        AppleSettingsToggleRow(
                            title = "Red Accent Dot",
                            checked = homeConfig.showRedAccent,
                            icon = AppleIcons.Clock,
                            iconColor = NothingRed,
                            onCheckedChange = { enabled ->
                                prefs.update(showRedAccent = enabled)
                                NothingClockWidgetProvider.refreshAll(context)
                                NothingBatteryWidgetProvider.refreshAll(context)
                            },
                        )
                        AppleHairlineDivider(hasLeadingIcon = true)
                        AppleSettingsToggleRow(
                            title = "24-Hour Format",
                            checked = homeConfig.clockUse24Hour,
                            icon = AppleIcons.Timer,
                            iconColor = AppleColors.Gray,
                            onCheckedChange = { enabled ->
                                prefs.update(clockUse24Hour = enabled)
                                NothingClockWidgetProvider.refreshAll(context)
                            },
                        )
                    }
                }
            } else {
                item(key = "lockPreview") {
                    AppleSettingsGroup(
                        title = "LOCK SCREEN PREVIEW",
                        footer = "Shown strictly while locked with screen awake. Detaches immediately on screen off or unlock for 0.0% idle CPU.",
                    ) {
                        LockScreenMockupPreviewCard(
                            config = lockConfig,
                            snapshot = lockSnapshot,
                            onCyclePhoto = {
                                if (lockConfig.photoPaths.size > 1) {
                                    prefs.cycleNextLockPhoto()
                                }
                            },
                        )
                    }
                }

                item(key = "lockMasterToggle") {
                    AppleSettingsGroup {
                        AppleSettingsToggleRow(
                            title = "Enable Lock Screen Widgets",
                            checked = lockConfig.enabled,
                            icon = AppleIcons.Lock,
                            iconColor = NothingRed,
                            onCheckedChange = { enabled ->
                                prefs.updateLock(enabled = enabled)
                            },
                        )
                        if (!isAccessibilityEnabled) {
                            AppleHairlineDivider(hasLeadingIcon = true)
                            AppleSettingsRow(
                                title = "Accessibility Service Required",
                                subtitle = "Enable GlassUI Accessibility Service to display Lock Screen widgets",
                                subtitleMaxLines = 2,
                                valueText = "Setup",
                                valueColor = AppleColors.Orange,
                                icon = AppleIcons.Accessibility,
                                iconColor = AppleColors.Orange,
                                onClick = onOpenPermissions,
                            )
                        }
                    }
                }

                item(key = "lockSlots") {
                    AppleSettingsGroup(title = "ACTIVE LOCK SLOTS") {
                        AppleSettingsToggleRow(
                            title = "Battery Ring",
                            checked = lockConfig.slotBattery,
                            icon = AppleIcons.BoltBattery,
                            iconColor = AppleColors.Green,
                            onCheckedChange = { prefs.updateLock(slotBattery = it) },
                        )
                        AppleHairlineDivider(hasLeadingIcon = true)
                        AppleSettingsToggleRow(
                            title = "Dot-Matrix Date",
                            checked = lockConfig.slotDate,
                            icon = AppleIcons.Clock,
                            iconColor = NothingRed,
                            onCheckedChange = { prefs.updateLock(slotDate = it) },
                        )
                        AppleHairlineDivider(hasLeadingIcon = true)
                        AppleSettingsToggleRow(
                            title = "Mini Photo Circle",
                            checked = lockConfig.slotPhoto,
                            icon = AppleIcons.PhotoFrame,
                            iconColor = AppleColors.Blue,
                            onCheckedChange = { prefs.updateLock(slotPhoto = it) },
                        )
                        AppleHairlineDivider(hasLeadingIcon = true)
                        AppleSettingsToggleRow(
                            title = "Day Progress Ring",
                            checked = lockConfig.slotDayProgress,
                            icon = AppleIcons.Timer,
                            iconColor = AppleColors.Orange,
                            onCheckedChange = { prefs.updateLock(slotDayProgress = it) },
                        )
                    }
                }

                item(key = "lockAppearance") {
                    AppleSettingsGroup(title = "LOCK SCREEN APPEARANCE") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Surface Style",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = AppleColors.LabelPrimary,
                                maxLines = 1,
                            )
                            AppleSegmentedControl(
                                options = LockWidgetConfig.SURFACE_STYLE_OPTIONS,
                                isSelected = { it == lockConfig.surfaceStyle },
                                labelFor = { it },
                                onSelect = { style ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    prefs.updateLock(surfaceStyle = style)
                                },
                            )
                        }
                        AppleHairlineDivider(hasLeadingIcon = false)
                        val yPct = (lockConfig.yOffsetPercent * 100f).roundToInt().coerceIn(15, 65)
                        AppleSliderRow(
                            label = "Vertical Position (Y-Offset)",
                            value = yPct,
                            range = 15..65,
                            valueText = "$yPct%",
                            onValueChange = { pct ->
                                prefs.updateLock(yOffsetPercent = pct / 100f)
                            },
                        )
                        AppleHairlineDivider(hasLeadingIcon = false)
                        val scalePct = (lockConfig.widgetScale * 100f).roundToInt().coerceIn(80, 120)
                        AppleSliderRow(
                            label = "Widget Size (Scale)",
                            value = scalePct,
                            range = 80..120,
                            valueText = "$scalePct%",
                            onValueChange = { pct ->
                                prefs.updateLock(widgetScale = pct / 100f)
                            },
                        )
                        AppleHairlineDivider(hasLeadingIcon = false)
                        AppleSettingsToggleRow(
                            title = "Nothing Red Accent Dot",
                            checked = lockConfig.showRedAccent,
                            icon = AppleIcons.SplitBubble,
                            iconColor = NothingRed,
                            onCheckedChange = { prefs.updateLock(showRedAccent = it) },
                        )
                        AppleHairlineDivider(hasLeadingIcon = true)
                        AppleSettingsToggleRow(
                            title = "Tap Photo to Cycle on Lock Screen",
                            subtitle = "Off keeps lock screen 100% touch pass-through",
                            subtitleMaxLines = 2,
                            checked = lockConfig.interactivePhotoTap,
                            icon = AppleIcons.Lock,
                            iconColor = AppleColors.Gray,
                            onCheckedChange = { prefs.updateLock(interactivePhotoTap = it) },
                        )
                    }
                }

                item(key = "lockPhotoSettings") {
                    AppleSettingsGroup(
                        title = "LOCK SCREEN PHOTO SETTINGS",
                        footer = "Separate from Home Screen photos. Downscaled to 360px private WebP storage with zero storage permissions.",
                    ) {
                        AppleSettingsRow(
                            title = "Select Lock Screen Photos (Up to 5)",
                            subtitle = if (isImportingLockPhotos) {
                                "Optimizing lock screen photos..."
                            } else if (lockConfig.photoPaths.isEmpty()) {
                                "Tap to pick up to 5 lock screen photos"
                            } else {
                                "Stored separately from Home Screen photos"
                            },
                            valueText = "${lockConfig.photoPaths.size}/5",
                            icon = AppleIcons.PhotoFrame,
                            iconColor = NothingRed,
                            onClick = {
                                if (!isImportingLockPhotos) {
                                    lockPhotoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                            },
                        )
                        AppleHairlineDivider(hasLeadingIcon = false)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Lock Photo Filter",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = AppleColors.LabelPrimary,
                                maxLines = 1,
                            )
                            AppleSegmentedControl(
                                options = WidgetConfig.PHOTO_FILTER_OPTIONS,
                                isSelected = { it == lockConfig.photoFilterMode },
                                labelFor = { it },
                                onSelect = { mode ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    prefs.updateLock(photoFilterMode = mode)
                                },
                            )
                        }
                        if (lockConfig.photoPaths.isNotEmpty()) {
                            AppleHairlineDivider(hasLeadingIcon = false)
                            AppleActionRow(
                                title = "Clear Lock Screen Photos",
                                color = AppleColors.Red,
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            prefs.clearLockPhotos()
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) { data ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppleColors.SurfaceGrouped)
                    .border(0.5.dp, NothingBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = data.visuals.message,
                    fontSize = 13.sp,
                    color = AppleColors.LabelPrimary,
                )
            }
        }
    }
}

@Composable
private fun LockScreenMockupPreviewCard(
    config: LockWidgetConfig,
    snapshot: LockWidgetSnapshot,
    onCyclePhoto: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LockMockupBg)
            .border(0.5.dp, NothingBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = AppleIcons.Lock,
                contentDescription = null,
                tint = AppleColors.LabelSecondary,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "09:41",
                fontSize = 40.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-1.2).sp,
                color = AppleColors.LabelPrimary,
                maxLines = 1,
            )
        }

        if (!config.hasAnyActiveSlot) {
            Text(
                text = "Enable at least one slot below",
                fontSize = 12.sp,
                color = AppleColors.LabelSecondary,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            val slotCount = listOf(
                config.slotBattery,
                config.slotDate,
                config.slotPhoto,
                config.slotDayProgress,
            ).count { it }
            val estimatedStripDp = (if (config.slotDate) 132f else 0f) +
                ((slotCount - if (config.slotDate) 1 else 0) * 64f) +
                ((slotCount - 1).coerceAtLeast(0) * 12f)
            val scaledWidthDp = estimatedStripDp * config.widgetScale

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val fitScale = if (scaledWidthDp > maxWidth.value && scaledWidthDp > 0f) {
                    (maxWidth.value / scaledWidthDp).coerceIn(0.65f, 1f)
                } else {
                    1f
                }
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = fitScale
                        scaleY = fitScale
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    LockScreenWidgetStrip(
                        config = config,
                        snapshot = snapshot,
                        onPhotoTap = onCyclePhoto,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
    }
}

@Composable
private fun ClockPreviewCard(
    use24Hour: Boolean,
    showRedAccent: Boolean,
    onAddToHome: () -> Unit,
) {
    val headerBitmap = remember(showRedAccent) {
        NothingWidgetRenderer.renderClockHeaderBitmap(
            label = "CLOCK",
            showRedAccent = showRedAccent,
        ).asImageBitmap()
    }
    val now = remember(use24Hour) { Date() }
    val timeText = remember(use24Hour, now) {
        val pattern = if (use24Hour) "HH:mm" else "hh:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(now)
    }
    val amPmText = remember(use24Hour, now) {
        if (use24Hour) "" else SimpleDateFormat("a", Locale.getDefault()).format(now).uppercase(Locale.getDefault())
    }
    val dateText = remember(now) {
        SimpleDateFormat("EEE dd MMM", Locale.getDefault()).format(now).uppercase(Locale.getDefault())
    }

    WidgetPreviewRow(
        title = "Dot-Matrix Clock",
        subtitle = "2x2 & 4x2 · 0% CPU TextClock",
        onAddToHome = onAddToHome,
        preview = {
            Column(
                modifier = Modifier
                    .size(106.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(NothingCardBg)
                    .border(0.5.dp, NothingBorder, RoundedCornerShape(22.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppleColors.Background)
                        .border(0.5.dp, NothingBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Image(
                        bitmap = headerBitmap,
                        contentDescription = null,
                        modifier = Modifier.size(width = 38.dp, height = 10.dp),
                        contentScale = ContentScale.Fit,
                    )
                    Text(
                        text = dateText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppleColors.LabelSecondary,
                        maxLines = 1,
                    )
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = timeText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = AppleColors.LabelPrimary,
                        maxLines = 1,
                    )
                    if (!use24Hour) {
                        Text(
                            text = amPmText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = NothingRed,
                            maxLines = 1,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun BatteryPreviewCard(
    levelPercent: Int,
    isCharging: Boolean,
    showRedAccent: Boolean,
    onRefresh: () -> Unit,
    onAddToHome: () -> Unit,
) {
    val previewBitmap = remember(levelPercent, isCharging, showRedAccent) {
        NothingWidgetRenderer.renderBatteryWidgetBitmap(
            widthPx = 240,
            heightPx = 240,
            levelPercent = levelPercent,
            isCharging = isCharging,
            showRedAccent = showRedAccent,
        ).asImageBitmap()
    }
    val statusLabel = if (isCharging) "Charging · $levelPercent%" else "2x2 · $levelPercent% live"
    val previewInteraction = remember { MutableInteractionSource() }

    WidgetPreviewRow(
        title = "Battery Ring",
        subtitle = statusLabel,
        onAddToHome = onAddToHome,
        preview = {
            Image(
                bitmap = previewBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(106.dp)
                    .clickable(
                        interactionSource = previewInteraction,
                        indication = null,
                        onClick = onRefresh,
                    ),
            )
        },
    )
}

@Composable
private fun PhotoPreviewCard(
    config: WidgetConfig,
    onCyclePreview: () -> Unit,
    onAddToHome: () -> Unit,
) {
    val previewBitmap = remember(
        config.activePhotoPath,
        config.photoFrameShape,
        config.photoFilterMode,
        config.photoShowFrame,
        config.photoShowDots,
        config.activePhotoIndex,
        config.photoPaths.size,
    ) {
        NothingWidgetRenderer.renderPhotoWidgetBitmap(
            widthPx = 260,
            heightPx = 260,
            photoPath = config.activePhotoPath,
            frameShape = config.photoFrameShape,
            filterMode = config.photoFilterMode,
            showFrame = config.photoShowFrame,
            showDots = config.photoShowDots,
            activeIndex = config.activePhotoIndex,
            totalPhotos = config.photoPaths.size,
            isForRemoteViews = false,
        ).asImageBitmap()
    }
    val subtitle = if (config.photoPaths.isEmpty()) {
        "2x2 & 4x2 · No photos selected"
    } else {
        "${config.photoPaths.size}/5 · ${config.photoFrameShape} · ${config.photoFilterMode}"
    }
    val previewInteraction = remember { MutableInteractionSource() }

    WidgetPreviewRow(
        title = "Photo Frame",
        subtitle = subtitle,
        onAddToHome = onAddToHome,
        preview = {
            Image(
                bitmap = previewBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(106.dp)
                    .clickable(
                        interactionSource = previewInteraction,
                        indication = null,
                        onClick = onCyclePreview,
                    ),
            )
        },
    )
}

@Composable
private fun WidgetPreviewRow(
    title: String,
    subtitle: String,
    onAddToHome: () -> Unit,
    preview: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val buttonInteraction = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        preview()

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppleColors.LabelPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = AppleColors.LabelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AppleColors.LabelPrimary)
                    .clickable(
                        interactionSource = buttonInteraction,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                            onAddToHome()
                        },
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = "Add to Home",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppleColors.Background,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun requestPinWidget(
    context: Context,
    providerClass: Class<out AppWidgetProvider>,
    onFallbackMessage: () -> Unit,
) {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) {
        onFallbackMessage()
        return
    }
    val component = ComponentName(context, providerClass)
    val pinned = runCatching {
        manager.requestPinAppWidget(component, null, null)
    }.getOrDefault(false)
    if (!pinned) {
        onFallbackMessage()
    }
}

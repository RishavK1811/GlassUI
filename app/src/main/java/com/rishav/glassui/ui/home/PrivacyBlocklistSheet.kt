package com.rishav.glassui.ui.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import com.rishav.glassui.core.glass.AppleHairlineDivider
import com.rishav.glassui.core.glass.AppleIcons
import com.rishav.glassui.core.glass.AppleSearchBar
import com.rishav.glassui.core.glass.AppleSegmentedControl
import com.rishav.glassui.core.glass.AppleSwitch
import com.rishav.glassui.feature.island.IslandPreferences
import com.rishav.glassui.ui.theme.AppleColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val MAX_SHEET_ICON_PX = 72
private val SheetTopShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
private val ListGroupShape = RoundedCornerShape(12.dp)
private val AppIconShape = RoundedCornerShape(8.dp)
private val GrabberColor = Color(0xFF48484A)
private val SheetListSurface = Color(0xFF141416)

private enum class BlocklistFilter {
    ALL,
    HIDDEN,
}

@Immutable
private data class InstalledAppEntry(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivacyBlocklistSheet(
    blockedPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    onAddBlockedPackages: (Set<String>) -> Unit,
    onClearBlockedPackages: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var installedApps by remember { mutableStateOf<List<InstalledAppEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(BlocklistFilter.ALL) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            loadLauncherApps(context)
        }
        installedApps = loaded
        isLoading = false
    }

    val financePackages by remember {
        derivedStateOf {
            installedApps
                .asSequence()
                .map { it.packageName }
                .filter { IslandPreferences.isFinancePackage(it) }
                .toSet()
        }
    }

    val allFinanceBlocked by remember(blockedPackages) {
        derivedStateOf {
            financePackages.isNotEmpty() && financePackages.all { it in blockedPackages }
        }
    }

    val visibleApps by remember(blockedPackages, filterTab) {
        derivedStateOf {
            val q = searchQuery.trim()
            installedApps
                .asSequence()
                .filter { app ->
                    val matchesFilter = filterTab == BlocklistFilter.ALL || app.packageName in blockedPackages
                    val matchesQuery = q.isEmpty() ||
                        app.label.contains(q, ignoreCase = true) ||
                        app.packageName.contains(q, ignoreCase = true)
                    matchesFilter && matchesQuery
                }
                .sortedWith(
                    compareByDescending<InstalledAppEntry> { it.packageName in blockedPackages }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label },
                )
                .toList()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetTopShape,
        containerColor = AppleColors.SurfaceGrouped,
        contentColor = AppleColors.LabelPrimary,
        scrimColor = Color(0x99000000),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 5.dp)
                    .clip(CircleShape)
                    .background(GrabberColor),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 0.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Privacy Blocklist",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    color = AppleColors.LabelPrimary,
                    modifier = Modifier.align(Alignment.Center),
                )
                val doneInteraction = remember { MutableInteractionSource() }
                Text(
                    text = "Done",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppleColors.Blue,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .clickable(
                            interactionSource = doneInteraction,
                            indication = null,
                            onClick = onDismiss,
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            AppleSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "Search apps",
                containerColor = AppleColors.SurfaceElevated,
            )

            AppleSegmentedControl(
                options = BlocklistFilter.entries,
                isSelected = { it == filterTab },
                labelFor = { tab ->
                    when (tab) {
                        BlocklistFilter.ALL -> "All Apps"
                        BlocklistFilter.HIDDEN -> "Hidden (${blockedPackages.size})"
                    }
                },
                onSelect = { filterTab = it },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val blockInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = blockInteraction,
                            indication = null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                                onAddBlockedPackages(financePackages)
                            },
                        )
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = AppleIcons.Shield,
                        contentDescription = null,
                        tint = AppleColors.Blue,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (allFinanceBlocked) "UPI & Banking Blocked" else "Block UPI & Banking",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppleColors.Blue,
                    )
                }

                if (blockedPackages.isNotEmpty()) {
                    val clearInteraction = remember { MutableInteractionSource() }
                    Text(
                        text = "Clear All",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppleColors.Red,
                        modifier = Modifier
                            .clickable(
                                interactionSource = clearInteraction,
                                indication = null,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClearBlockedPackages()
                                },
                            )
                            .padding(vertical = 4.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(ListGroupShape)
                    .background(SheetListSurface),
            ) {
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = AppleColors.LabelSecondary,
                            )
                        }
                    }

                    visibleApps.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (filterTab == BlocklistFilter.HIDDEN) {
                                    "No hidden apps yet"
                                } else {
                                    "No matching apps found"
                                },
                                fontSize = 14.sp,
                                color = AppleColors.LabelSecondary,
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 4.dp),
                        ) {
                            itemsIndexed(
                                items = visibleApps,
                                key = { _, app -> app.packageName },
                            ) { index, app ->
                                val blocked = app.packageName in blockedPackages
                                AppBlocklistRow(
                                    app = app,
                                    blocked = blocked,
                                    onToggle = { onTogglePackage(app.packageName) },
                                    modifier = Modifier.animateItem(),
                                )
                                if (index < visibleApps.lastIndex) {
                                    AppleHairlineDivider(insetStart = 60.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppBlocklistRow(
    app: InstalledAppEntry,
    blocked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (app.icon != null) {
            Image(
                bitmap = app.icon,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(32.dp)
                    .clip(AppIconShape),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(AppIconShape)
                    .background(AppleColors.SurfaceElevated),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = app.label.take(1).uppercase(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = AppleColors.LabelPrimary,
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = AppleColors.LabelPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (blocked) "Blocked" else app.packageName,
                fontSize = 12.sp,
                color = AppleColors.LabelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AppleSwitch(
            checked = blocked,
            onCheckedChange = { onToggle() },
        )
    }
}

private fun loadLauncherApps(context: Context): List<InstalledAppEntry> {
    val pm = context.packageManager
    val selfPkg = context.packageName
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, 0)
    }

    return resolved
        .asSequence()
        .mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            val pkg = activityInfo.packageName ?: return@mapNotNull null
            if (pkg == selfPkg) return@mapNotNull null
            val label = runCatching { info.loadLabel(pm).toString().trim() }
                .getOrNull()
                ?.ifBlank { pkg }
                ?: pkg
            val icon = runCatching { info.loadIcon(pm) }.getOrNull()?.let(::drawableToThumb)
            InstalledAppEntry(label = label, packageName = pkg, icon = icon)
        }
        .distinctBy { it.packageName }
        .toList()
}

private fun drawableToThumb(drawable: Drawable): ImageBitmap? = runCatching {
    val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: MAX_SHEET_ICON_PX
    val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: MAX_SHEET_ICON_PX
    val maxSide = maxOf(intrinsicW, intrinsicH)
    val scale = if (maxSide > MAX_SHEET_ICON_PX) MAX_SHEET_ICON_PX.toFloat() / maxSide else 1f
    val w = (intrinsicW * scale).roundToInt().coerceIn(1, MAX_SHEET_ICON_PX)
    val h = (intrinsicH * scale).roundToInt().coerceIn(1, MAX_SHEET_ICON_PX)

    val bitmap = createBitmap(w, h)
    val canvas = AndroidCanvas(bitmap)
    drawable.setBounds(0, 0, w, h)
    drawable.draw(canvas)
    bitmap.asImageBitmap()
}.getOrNull()

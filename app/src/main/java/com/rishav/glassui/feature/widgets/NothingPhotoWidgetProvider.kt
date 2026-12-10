package com.rishav.glassui.feature.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.rishav.glassui.MainActivity
import com.rishav.glassui.R
import com.rishav.glassui.ui.home.SettingsRoute
import kotlin.math.roundToInt

class NothingPhotoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        runCatching {
            updateWidgets(context, appWidgetManager, appWidgetIds)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        runCatching {
            updateWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            super.onReceive(context, intent)
            when (intent.action) {
                ACTION_PREV_PHOTO -> {
                    WidgetPrefs.getInstance(context).cyclePrevPhoto()
                    refreshAll(context)
                }

                ACTION_NEXT_PHOTO -> {
                    WidgetPrefs.getInstance(context).cycleNextPhoto()
                    refreshAll(context)
                }
            }
        }
    }

    companion object {
        private const val ACTION_PREV_PHOTO = "com.rishav.glassui.widgets.ACTION_PREV_PHOTO"
        private const val ACTION_NEXT_PHOTO = "com.rishav.glassui.widgets.ACTION_NEXT_PHOTO"
        private const val REQUEST_CODE_OPEN_HUB = 204
        private const val REQUEST_CODE_PREV = 205
        private const val REQUEST_CODE_NEXT = 206

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, NothingPhotoWidgetProvider::class.java),
                )
                if (ids.isNotEmpty()) {
                    updateWidgets(context, manager, ids)
                }
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val config = WidgetPrefs.getInstance(context).config.value
            val activePath = config.activePhotoPath
            val density = context.resources.displayMetrics.density
            val useSplitCycle = config.photoTapAction == WidgetConfig.TAP_CYCLE &&
                config.photoPaths.size > 1 &&
                activePath != null

            val openHubPending = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_HUB,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_SETTINGS_ROUTE, SettingsRoute.WIDGETS.name)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val prevPending = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_PREV,
                Intent(context, NothingPhotoWidgetProvider::class.java).apply {
                    action = ACTION_PREV_PHOTO
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val nextPending = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_NEXT,
                Intent(context, NothingPhotoWidgetProvider::class.java).apply {
                    action = ACTION_NEXT_PHOTO
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            appWidgetIds.forEach { appWidgetId ->
                runCatching {
                    val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                    val wDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceAtLeast(110)
                    val hDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(110)
                    val widthPx = (wDp * density).roundToInt().coerceAtLeast(220)
                    val heightPx = (hDp * density).roundToInt().coerceAtLeast(220)

                    val bitmap = NothingWidgetRenderer.renderPhotoWidgetBitmap(
                        widthPx = widthPx,
                        heightPx = heightPx,
                        photoPath = activePath,
                        frameShape = config.photoFrameShape,
                        filterMode = config.photoFilterMode,
                        showFrame = config.photoShowFrame,
                        showDots = config.photoShowDots,
                        activeIndex = config.activePhotoIndex,
                        totalPhotos = config.photoPaths.size,
                        isForRemoteViews = true,
                    )

                    val views = RemoteViews(context.packageName, R.layout.widget_nothing_photo).apply {
                        setImageViewBitmap(R.id.photo_widget_image, bitmap)
                        if (useSplitCycle) {
                            setViewVisibility(R.id.tap_zones_container, View.VISIBLE)
                            setOnClickPendingIntent(R.id.photo_widget_root, nextPending)
                            setOnClickPendingIntent(R.id.left_tap_zone, prevPending)
                            setOnClickPendingIntent(R.id.right_tap_zone, nextPending)
                        } else {
                            setViewVisibility(R.id.tap_zones_container, View.GONE)
                            setOnClickPendingIntent(R.id.photo_widget_root, openHubPending)
                        }
                    }
                    appWidgetManager.updateAppWidget(appWidgetId, views)
                }
            }
        }
    }
}

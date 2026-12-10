package com.rishav.glassui.feature.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.widget.RemoteViews
import com.rishav.glassui.R
import kotlin.math.roundToInt

class NothingBatteryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        updateWidgets(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            ACTION_REFRESH_BATTERY,
            -> refreshAll(context)
        }
    }

    companion object {
        private const val ACTION_REFRESH_BATTERY = "com.rishav.glassui.widgets.ACTION_REFRESH_BATTERY"
        private const val REQUEST_CODE_REFRESH = 202

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NothingBatteryWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateWidgets(context, manager, ids)
            }
        }

        fun readLiveBatterySnapshot(context: Context): Pair<Int, Boolean> {
            val sticky = context.applicationContext.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            )
            val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val percent = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale.toFloat()).roundToInt().coerceIn(0, 100)
            } else {
                0
            }
            val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged > 0
            return percent to charging
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val (levelPercent, isCharging) = readLiveBatterySnapshot(context)
            val showRedAccent = WidgetPrefs.getInstance(context).config.value.showRedAccent
            val density = context.resources.displayMetrics.density

            val refreshIntent = Intent(context, NothingBatteryWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_BATTERY
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_REFRESH,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            appWidgetIds.forEach { appWidgetId ->
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160).coerceAtLeast(110)
                val maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(110)
                val sidePx = (minOf(minWidthDp, maxHeightDp) * density).roundToInt().coerceIn(220, 380)

                val bitmap = NothingWidgetRenderer.renderBatteryWidgetBitmap(
                    widthPx = sidePx,
                    heightPx = sidePx,
                    levelPercent = levelPercent,
                    isCharging = isCharging,
                    showRedAccent = showRedAccent,
                )

                val views = RemoteViews(context.packageName, R.layout.widget_nothing_battery).apply {
                    setImageViewBitmap(R.id.battery_widget_image, bitmap)
                    setOnClickPendingIntent(R.id.battery_widget_root, refreshPending)
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}

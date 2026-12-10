package com.rishav.glassui.feature.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.rishav.glassui.R

class NothingClockWidgetProvider : AppWidgetProvider() {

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

    companion object {
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NothingClockWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateWidgets(context, manager, ids)
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val config = WidgetPrefs.getInstance(context).config.value
            val headerBitmap = NothingWidgetRenderer.renderClockHeaderBitmap(
                label = "CLOCK",
                showRedAccent = config.showRedAccent,
            )
            val timeFormat = if (config.clockUse24Hour) "HH:mm" else "hh:mm"
            val clickIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val clickPending = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_CLOCK,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            appWidgetIds.forEach { appWidgetId ->
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160)
                val timeSp = if (minWidthDp >= 220) 48f else 34f

                val views = RemoteViews(context.packageName, R.layout.widget_nothing_clock).apply {
                    setImageViewBitmap(R.id.clock_dot_header, headerBitmap)
                    setCharSequence(R.id.clock_time, "setFormat12Hour", timeFormat)
                    setCharSequence(R.id.clock_time, "setFormat24Hour", timeFormat)
                    setTextViewTextSize(R.id.clock_time, TypedValue.COMPLEX_UNIT_SP, timeSp)
                    setViewVisibility(
                        R.id.clock_ampm,
                        if (config.clockUse24Hour) View.GONE else View.VISIBLE,
                    )
                    setOnClickPendingIntent(R.id.clock_widget_root, clickPending)
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private const val REQUEST_CODE_OPEN_CLOCK = 201
    }
}

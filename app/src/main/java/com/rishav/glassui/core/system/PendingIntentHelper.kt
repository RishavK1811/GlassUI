package com.rishav.glassui.core.system

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.os.Build

/**
 * Safely invokes [PendingIntent] actions (call answer/decline, ongoing controls,
 * and card-tap opens) with Android 14+ (API 34+) Background Activity Launch
 * permission flags when called from the Accessibility overlay window.
 */
fun sendCallPendingIntent(
    context: Context,
    intent: PendingIntent,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val sentWithOptions = runCatching {
            val options = ActivityOptions.makeBasic().apply {
                pendingIntentBackgroundActivityStartMode =
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            }.toBundle()
            intent.send(context, 0, null, null, null, null, options)
        }.isSuccess
        if (sentWithOptions) return
    }
    runCatching { intent.send() }
}

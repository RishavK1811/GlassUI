package com.rishav.glassui.core.system

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.rishav.glassui.feature.island.IslandOverlayService
import com.rishav.glassui.feature.island.IslandPreferences

object SystemPopupController {

    private const val HEADS_UP_SETTING = "heads_up_notifications_enabled"

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun isSystemPopupHidden(context: Context): Boolean = runCatching {
        Settings.Global.getInt(context.contentResolver, HEADS_UP_SETTING, 1) == 0
    }.getOrDefault(false)

    fun setSystemPopupHidden(
        context: Context,
        hide: Boolean,
        prefs: IslandPreferences,
    ): Boolean {
        if (!hasPermission(context)) return false
        val putOk = runCatching {
            Settings.Global.putInt(context.contentResolver, HEADS_UP_SETTING, if (hide) 0 else 1)
        }.getOrDefault(false)
        if (!putOk) return false
        val applied = isSystemPopupHidden(context) == hide
        if (applied) {
            prefs.hideSystemPopups = hide
        }
        return applied
    }

    fun syncDefaultOnAppOpen(
        context: Context,
        prefs: IslandPreferences,
    ): Boolean {
        if (!prefs.hideSystemPopups || !hasPermission(context)) return false
        if (isSystemPopupHidden(context)) return true
        return runCatching {
            Settings.Global.putInt(context.contentResolver, HEADS_UP_SETTING, 0)
        }.getOrDefault(false) && isSystemPopupHidden(context)
    }

    fun syncOnServiceStart(
        context: Context,
        prefs: IslandPreferences,
    ) {
        if (prefs.hideSystemPopups && hasPermission(context)) {
            runCatching {
                Settings.Global.putInt(context.contentResolver, HEADS_UP_SETTING, 0)
            }
        }
    }

    fun restoreIfAccessibilityDisabled(
        context: Context,
        prefs: IslandPreferences,
    ) {
        if (!prefs.hideSystemPopups || !hasPermission(context)) return
        if (isAccessibilityEnabledInSettings(context)) return
        val restored = runCatching {
            Settings.Global.putInt(context.contentResolver, HEADS_UP_SETTING, 1)
        }.getOrDefault(false)
        if (restored) {
            prefs.hideSystemPopups = false
        }
    }

    private fun isAccessibilityEnabledInSettings(context: Context): Boolean {
        val accessibilityOn = runCatching {
            Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1) != 0
        }.getOrDefault(true)
        if (!accessibilityOn) return false

        val enabledServices = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull().orEmpty()
        if (enabledServices.isBlank()) return false

        val expected = ComponentName(context, IslandOverlayService::class.java)
        val shortName = expected.flattenToShortString()
        val fullName = expected.flattenToString()
        return enabledServices.split(':').any { rawEntry ->
            val entry = rawEntry.trim()
            entry.equals(shortName, ignoreCase = true) ||
                entry.equals(fullName, ignoreCase = true) ||
                ComponentName.unflattenFromString(entry) == expected
        }
    }
}

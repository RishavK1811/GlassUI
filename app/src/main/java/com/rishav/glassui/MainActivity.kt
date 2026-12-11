package com.rishav.glassui

import android.content.Intent
import android.graphics.Color

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rishav.glassui.ui.home.GlassAppScreen
import com.rishav.glassui.ui.home.SettingsRoute
import com.rishav.glassui.ui.theme.GlassUITheme

class MainActivity : ComponentActivity() {
    private var requestedRoute by mutableStateOf(SettingsRoute.HOME)
    private var routeToken by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedRoute = parseRequestedRoute(intent)
        if (requestedRoute != SettingsRoute.HOME) {
            routeToken++
        }
        window.setHideOverlayWindows(true)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false

        applyHighestRefreshRate()

        setContent {
            GlassUITheme {
                GlassAppScreen(
                    initialRoute = requestedRoute,
                    routeToken = routeToken,
                )
            }
        }
    }

    private fun applyHighestRefreshRate() {
        runCatching {
            @Suppress("DEPRECATION")
            val activeDisplay = display ?: windowManager.defaultDisplay ?: return@runCatching

            val supportedModes = activeDisplay.supportedModes ?: return@runCatching
            val bestMode = supportedModes.maxByOrNull { it.refreshRate } ?: return@runCatching
            val params = window.attributes
            if (params.preferredDisplayModeId != bestMode.modeId) {
                params.preferredDisplayModeId = bestMode.modeId
                window.attributes = params
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedRoute = parseRequestedRoute(intent)
        if (requestedRoute != SettingsRoute.HOME) {
            routeToken++
        }
    }

    private fun parseRequestedRoute(intent: Intent?): SettingsRoute {
        val raw = intent?.getStringExtra(EXTRA_SETTINGS_ROUTE) ?: return SettingsRoute.HOME
        return SettingsRoute.entries.firstOrNull { it.name == raw } ?: SettingsRoute.HOME
    }

    companion object {
        const val EXTRA_SETTINGS_ROUTE = "glassui_settings_route"
    }
}

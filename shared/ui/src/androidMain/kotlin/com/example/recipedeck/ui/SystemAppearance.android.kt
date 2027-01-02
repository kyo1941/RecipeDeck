package com.example.recipedeck.ui

import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.example.recipedeck.ui.settings.Appearance

@Composable
internal actual fun SystemAppearance(appearance: Appearance) {
    val context = LocalContext.current
    val activity = LocalActivity.current as? ComponentActivity
    val isDark = appearance.isDark()

    LaunchedEffect(activity, isDark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark },
            navigationBarStyle = SystemBarStyle.auto(LightNavigationBarScrim, DarkNavigationBarScrim) { isDark },
        )
    }
    LaunchedEffect(context, appearance) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(UiModeManager::class.java).setApplicationNightMode(appearance.nightMode)
        }
    }
}

// enableEdgeToEdge の既定と同じ色。既定の値は公開されていない。
private val LightNavigationBarScrim = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DarkNavigationBarScrim = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

private val Appearance.nightMode: Int
    get() = when (this) {
        Appearance.FOLLOW_DEVICE -> UiModeManager.MODE_NIGHT_AUTO
        Appearance.LIGHT -> UiModeManager.MODE_NIGHT_NO
        Appearance.DARK -> UiModeManager.MODE_NIGHT_YES
    }

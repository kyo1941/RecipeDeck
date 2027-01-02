package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.example.recipedeck.ui.settings.Appearance
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

@Composable
internal actual fun SystemAppearance(appearance: Appearance) {
    LaunchedEffect(appearance) {
        UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .flatMap { it.windows.filterIsInstance<UIWindow>() }
            .forEach { it.overrideUserInterfaceStyle = appearance.userInterfaceStyle }
    }
}

private val Appearance.userInterfaceStyle: UIUserInterfaceStyle
    get() = when (this) {
        Appearance.FOLLOW_DEVICE -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
        Appearance.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
        Appearance.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
    }

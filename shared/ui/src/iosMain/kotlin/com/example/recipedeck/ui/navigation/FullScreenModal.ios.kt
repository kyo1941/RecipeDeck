package com.example.recipedeck.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

internal actual val FullScreenModalProperties = DialogProperties(
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
)

@Composable
internal actual fun FullScreenModalSystemBars() = Unit

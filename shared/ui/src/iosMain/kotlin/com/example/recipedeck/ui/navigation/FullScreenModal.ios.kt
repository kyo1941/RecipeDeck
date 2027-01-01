package com.example.recipedeck.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

// 既定では、OS の帯とキーボードの分だけ中身を縮め、空いた所に後ろを暗くする幕が見える。
internal actual val FullScreenModalProperties = DialogProperties(
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
    usePlatformInsets = false,
    useSoftwareKeyboardInset = false,
)

@Composable
internal actual fun FullScreenModalSystemBars() = Unit

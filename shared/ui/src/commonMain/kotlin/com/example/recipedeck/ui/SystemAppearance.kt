package com.example.recipedeck.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.example.recipedeck.ui.settings.Appearance

@Composable
internal fun Appearance.isDark(): Boolean = when (this) {
    Appearance.FOLLOW_DEVICE -> isSystemInDarkTheme()
    Appearance.LIGHT -> false
    Appearance.DARK -> true
}

/**
 * 画面の上下の帯、キーボード、起動直後の画面など、Compose のテーマの外で OS が描くものを、選んだ外観にそろえる。
 */
@Composable
internal expect fun SystemAppearance(appearance: Appearance)

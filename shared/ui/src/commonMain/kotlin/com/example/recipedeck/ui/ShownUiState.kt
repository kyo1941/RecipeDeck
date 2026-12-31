package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalIsClosing = staticCompositionLocalOf { false }

/**
 * 画面が閉じる動きの間も描かれ続けるので、[closed] になった後は、最後に見せていた状態を [content] に渡す。
 * まだ何も見せていなければ [closed] を渡す。
 */
@Composable
internal fun <UiState : Any> ShownUiState(uiState: UiState, closed: UiState, content: @Composable (UiState) -> Unit) {
    val lastShown = remember { LastShown(uiState) }
    val isClosing = uiState == closed

    SideEffect {
        if (!isClosing) lastShown.uiState = uiState
    }
    CompositionLocalProvider(LocalIsClosing provides isClosing) {
        content(if (isClosing) lastShown.uiState else uiState)
    }
}

private class LastShown<UiState : Any>(var uiState: UiState)

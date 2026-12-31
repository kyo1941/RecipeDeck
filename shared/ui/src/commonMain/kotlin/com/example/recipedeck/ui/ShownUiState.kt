package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

// TODO: Closed を排他ケースではなく画面の中身と分離する形に見直せたら、ShownUiState と LocalIsClosing をなくす。
internal val LocalIsClosing = staticCompositionLocalOf { false }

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

package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/**
 * 画面が閉じる動きの間も描かれ続けるので、[closed] になった後は、最後に見せていた状態を返す。
 * まだ何も見せていなければ [closed] を返す。
 */
@Composable
internal fun <UiState : Any> rememberShownUiState(uiState: UiState, closed: UiState): UiState {
    val lastShown = remember { LastShown(uiState) }

    SideEffect {
        if (uiState != closed) lastShown.uiState = uiState
    }
    return if (uiState == closed) lastShown.uiState else uiState
}

private class LastShown<UiState : Any>(var uiState: UiState)

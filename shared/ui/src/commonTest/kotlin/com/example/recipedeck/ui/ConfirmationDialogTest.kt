package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ConfirmationDialogTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 画面を見せている間は確認ダイアログを出す() = runComposeUiTest {
        setContent { ScreenConfirmingDiscard(uiState = CONFIRMING_DISCARD) }

        onNodeWithText(DIALOG_TITLE).assertExists()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 確認中の画面が閉じる間は確認ダイアログを出さない() = runComposeUiTest {
        var uiState by mutableStateOf(CONFIRMING_DISCARD)
        setContent { ScreenConfirmingDiscard(uiState) }

        uiState = CLOSED

        onNodeWithText(DIALOG_TITLE).assertDoesNotExist()
    }

    @Composable
    private fun ScreenConfirmingDiscard(uiState: String) {
        ShownUiState(uiState, closed = CLOSED) { shownUiState ->
            if (shownUiState == CONFIRMING_DISCARD) {
                ConfirmationDialog(
                    title = DIALOG_TITLE,
                    confirmLabel = "破棄する",
                    cancelLabel = "編集を続ける",
                    confirmMeaning = ConfirmationMeaning.NEGATIVE,
                    onConfirm = {},
                    onCancel = {},
                )
            }
        }
    }

    private companion object {
        const val CONFIRMING_DISCARD = "破棄の確認中"
        const val CLOSED = "閉じた"
        const val DIALOG_TITLE = "編集した内容を破棄しますか？"
    }
}

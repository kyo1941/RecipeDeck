package com.example.recipedeck.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable

/**
 * 画面が閉じる間は出さない。
 * ダイアログは画面とは別に閉じるので、最後に見せていた状態のまま出し続けると、画面が閉じた後まで残るため。
 */
@Composable
internal fun ConfirmationDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    text: @Composable (() -> Unit)? = null,
) {
    if (LocalIsClosing.current) return

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}

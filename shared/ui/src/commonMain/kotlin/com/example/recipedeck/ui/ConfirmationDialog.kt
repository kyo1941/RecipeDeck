package com.example.recipedeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.shopping_list_finish_cancel
import com.example.recipedeck.ui.resources.shopping_list_finish_confirm
import com.example.recipedeck.ui.resources.shopping_list_finish_message
import com.example.recipedeck.ui.resources.shopping_list_finish_title
import com.example.recipedeck.ui.resources.shopping_list_finish_unpurchased_items
import org.jetbrains.compose.resources.stringResource

internal enum class ConfirmationMeaning { POSITIVE, NEGATIVE }

@Composable
internal fun ConfirmationDialog(
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    confirmMeaning: ConfirmationMeaning,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    message: String? = null,
    note: String? = null,
    content: (@Composable () -> Unit)? = null,
) {
    if (LocalIsClosing.current) return

    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val confirmColors = when (confirmMeaning) {
        ConfirmationMeaning.POSITIVE -> ButtonDefaults.buttonColors(colorScheme.primary, colorScheme.onPrimary)
        ConfirmationMeaning.NEGATIVE -> ButtonDefaults.buttonColors(colorScheme.error, colorScheme.onError)
    }

    AlertDialog(
        onDismissRequest = onCancel,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(title, color = colorScheme.onSurface, style = typography.headlineSmall)
                if (message != null) Text(message, Modifier.padding(top = 16.dp))
                if (note != null) Text(note, Modifier.padding(top = 8.dp), style = typography.bodySmall)
                if (content != null) {
                    Spacer(Modifier.height(16.dp))
                    content()
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton(confirmLabel, confirmColors, onConfirm)
                ChoiceButton(cancelLabel, ButtonDefaults.textButtonColors(contentColor = colorScheme.primary), onCancel)
            }
        },
    )
}

@Composable
private fun ChoiceButton(label: String, colors: ButtonColors, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        colors = colors,
        elevation = null,
    ) { Text(label, textAlign = TextAlign.Center) }
}

@Preview(widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun ConfirmationDialogLargeTextPreview() {
    FinishShoppingConfirmationPreview()
}

@Preview(widthDp = 640, heightDp = 320, fontScale = 2f)
@Composable
private fun ConfirmationDialogShortScreenPreview() {
    FinishShoppingConfirmationPreview()
}

@Composable
private fun FinishShoppingConfirmationPreview() {
    ScreenPreview {
        ConfirmationDialog(
            title = stringResource(Res.string.shopping_list_finish_title),
            confirmLabel = stringResource(Res.string.shopping_list_finish_confirm),
            cancelLabel = stringResource(Res.string.shopping_list_finish_cancel),
            confirmMeaning = ConfirmationMeaning.POSITIVE,
            onConfirm = {},
            onCancel = {},
            message = stringResource(Res.string.shopping_list_finish_message),
            note = stringResource(Res.string.shopping_list_finish_unpurchased_items),
        )
    }
}

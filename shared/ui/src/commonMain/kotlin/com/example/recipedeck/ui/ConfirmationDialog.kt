package com.example.recipedeck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.item_merge
import com.example.recipedeck.ui.resources.item_merge_cancel
import com.example.recipedeck.ui.resources.item_merge_description
import com.example.recipedeck.ui.resources.item_merge_title
import org.jetbrains.compose.resources.stringResource

internal enum class ConfirmationMeaning { POSITIVE, NEUTRAL, NEGATIVE }

@Composable
internal fun ConfirmationDialog(
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    confirmMeaning: ConfirmationMeaning,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    message: (@Composable () -> Unit)? = null,
) {
    val cancelMeaning = when (confirmMeaning) {
        ConfirmationMeaning.POSITIVE, ConfirmationMeaning.NEGATIVE -> ConfirmationMeaning.NEUTRAL
        ConfirmationMeaning.NEUTRAL -> ConfirmationMeaning.POSITIVE
    }

    AlertDialog(
        onDismissRequest = onCancel,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall)
                message?.invoke()
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton(confirmLabel, confirmMeaning, onConfirm)
                ChoiceButton(cancelLabel, cancelMeaning, onCancel)
            }
        },
    )
}

@Composable
private fun ChoiceButton(label: String, meaning: ConfirmationMeaning, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = when (meaning) {
        ConfirmationMeaning.POSITIVE -> ButtonDefaults.buttonColors(colorScheme.primary, colorScheme.onPrimary)
        ConfirmationMeaning.NEUTRAL -> ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface)
        ConfirmationMeaning.NEGATIVE -> ButtonDefaults.buttonColors(colorScheme.error, colorScheme.onError)
    }

    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        colors = colors,
        elevation = null,
        border = if (meaning == ConfirmationMeaning.NEUTRAL) BorderStroke(1.dp, colorScheme.outline) else null,
    ) { Text(label, textAlign = TextAlign.Center) }
}

@Preview(widthDp = 360, heightDp = 400)
@Composable
private fun ConfirmationDialogNeutralConfirmationPreview() {
    LongItemNamePreview(ConfirmationMeaning.NEUTRAL)
}

@Preview(widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun ConfirmationDialogLargeTextPreview() {
    LongItemNamePreview(ConfirmationMeaning.NEGATIVE)
}

@Preview(widthDp = 640, heightDp = 320, fontScale = 2f)
@Composable
private fun ConfirmationDialogShortScreenPreview() {
    LongItemNamePreview(ConfirmationMeaning.NEGATIVE)
}

@Composable
private fun LongItemNamePreview(confirmMeaning: ConfirmationMeaning) {
    val itemName = "北海道産の有機栽培じゃがいも（きたあかり・皮つきのまま使う小さめのもの）"
    ScreenPreview {
        ConfirmationDialog(
            title = stringResource(Res.string.item_merge_title, itemName),
            confirmLabel = stringResource(Res.string.item_merge),
            cancelLabel = stringResource(Res.string.item_merge_cancel),
            confirmMeaning = confirmMeaning,
            onConfirm = {},
            onCancel = {},
            message = { Text(stringResource(Res.string.item_merge_description, itemName)) },
        )
    }
}

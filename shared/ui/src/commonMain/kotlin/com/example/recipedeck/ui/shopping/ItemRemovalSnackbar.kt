package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.added_to_shopping_list_undo
import com.example.recipedeck.ui.resources.shopping_list_removed_item
import com.example.recipedeck.ui.resources.shopping_list_removed_part_of_item
import org.jetbrains.compose.resources.stringResource

internal data class ItemRemovalSnackbarVisuals(
    val itemName: String,
    val removedMessage: String,
    override val actionLabel: String,
) : SnackbarVisuals {
    override val message: String get() = "$itemName\n$removedMessage"
    override val withDismissAction: Boolean get() = false
    override val duration: SnackbarDuration get() = SnackbarDuration.Short
}

@Composable
internal fun ItemRemovalSnackbar(visuals: ItemRemovalSnackbarVisuals, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Snackbar(
        modifier = modifier.padding(12.dp),
        action = {
            TextButton(onClick = onUndo, colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)) {
                Text(visuals.actionLabel)
            }
        },
    ) {
        // iOS では、1行ずつに分けた文字の上下から行の余白が削られ、ほかの2行の Snackbar より行の間が詰まるため、余白を残す。
        val textStyle = LocalTextStyle.current.copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Proportional, LineHeightStyle.Trim.None))
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(visuals.itemName, overflow = TextOverflow.Ellipsis, maxLines = 1, style = textStyle)
            Text(visuals.removedMessage, style = textStyle)
        }
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun ItemRemovalSnackbarPreview() {
    val removedMessages = listOf(stringResource(Res.string.shopping_list_removed_item), stringResource(Res.string.shopping_list_removed_part_of_item))
    val undoLabel = stringResource(Res.string.added_to_shopping_list_undo)
    ScreenPreview {
        Column(Modifier.requiredWidth(360.dp)) {
            removedMessages.forEach { removedMessage ->
                listOf("長ネギ", "有機栽培のカットトマト缶（食塩不使用・4個パック）").forEach { itemName ->
                    ItemRemovalSnackbar(ItemRemovalSnackbarVisuals(itemName, removedMessage, undoLabel), onUndo = {})
                }
            }
        }
    }
}

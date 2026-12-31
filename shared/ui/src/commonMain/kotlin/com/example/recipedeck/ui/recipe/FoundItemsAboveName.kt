package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.ui.ScreenPreview
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@Composable
internal fun FoundItemsAboveName(
    foundItems: ImmutableList<Item>,
    name: String,
    onItemSelect: (Item) -> Unit,
    modifier: Modifier = Modifier,
    nameField: @Composable () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val labelHeight = with(LocalDensity.current) { MaterialTheme.typography.labelLarge.lineHeight.toDp() }
    val itemHeight = maxOf(SuggestionChipDefaults.Height, labelHeight + ITEM_LABEL_VERTICAL_PADDING * 2)

    LaunchedEffect(isFocused, name) {
        if (isFocused) bringIntoViewRequester.bringIntoView()
    }

    Box(modifier.bringIntoViewRequester(bringIntoViewRequester).onFocusChanged { isFocused = it.hasFocus }) {
        Box(Modifier.padding(top = itemHeight - OVERLAP_WITH_NAME_FIELD)) { nameField() }
        if (foundItems.isNotEmpty()) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    foundItems.forEach { item ->
                        SuggestionChip(
                            onClick = { onItemSelect(item) },
                            label = { Text(item.displayName.value) },
                            modifier = Modifier.height(itemHeight),
                        )
                    }
                }
            }
        }
    }
}

private val OVERLAP_WITH_NAME_FIELD = 6.dp
private val ITEM_LABEL_VERTICAL_PADDING = 4.dp

@Preview
@Preview(fontScale = 2f)
@Composable
private fun FoundItemsAboveNamePreview() {
    val items = listOf("豚こま肉", "豚バラ肉", "豚ひき肉").mapIndexedNotNull { index, name ->
        NotBlankString.of(name)?.let { Item(ItemId("item-$index"), it) }
    }
    ScreenPreview {
        FoundItemsAboveName(items.toImmutableList(), name = "豚", onItemSelect = {}) {
            UnframedTextField(value = "豚", onValueChange = {}, label = "材料名", enabled = true)
        }
    }
}

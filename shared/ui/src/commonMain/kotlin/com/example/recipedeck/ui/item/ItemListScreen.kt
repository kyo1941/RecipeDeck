package com.example.recipedeck.ui.item

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.navigation.LocalNavigationBarOverlap
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.item_list_load_failed
import com.example.recipedeck.ui.resources.item_list_no_items
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

private val SpaceForCreateButton = 88.dp

@Composable
fun ItemListScreenHolder(viewModel: ItemListViewModel, onItemClick: (ItemId) -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ItemListScreen(uiState, onItemClick = onItemClick, onRetry = viewModel::retry, modifier = modifier)
}

@Composable
fun ItemListScreen(uiState: ItemListUiState, onItemClick: (ItemId) -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val navigationBarOverlap = LocalNavigationBarOverlap.current

    when (uiState) {
        ItemListUiState.Loading -> CenteredContent(modifier.padding(bottom = navigationBarOverlap)) { CircularProgressIndicator() }
        ItemListUiState.NoItems -> CenteredContent(modifier.padding(bottom = navigationBarOverlap)) { Text(stringResource(Res.string.item_list_no_items)) }
        is ItemListUiState.Shown -> LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = SpaceForCreateButton + navigationBarOverlap)) {
            items(uiState.items, key = { it.id.value }) { item ->
                ItemListItemContent(item, onClick = { onItemClick(item.id) })
            }
        }
        ItemListUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.item_list_load_failed), onRetry, modifier.padding(bottom = navigationBarOverlap))
    }
}

@Composable
private fun ItemListItemContent(item: ItemListItem, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Text(
            item.displayName,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        )
        HorizontalDivider(Modifier.padding(start = 16.dp))
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun ItemListScreenShownPreview() {
    ItemListScreenPreview(
        ItemListUiState.Shown(
            persistentListOf(
                ItemListItem(ItemId("item-1"), "にんじん"),
                ItemListItem(ItemId("item-2"), "国産小麦を使った、もちもち食感の冷凍讃岐うどん（5食入り）"),
                ItemListItem(ItemId("item-3"), "玉ねぎ"),
                ItemListItem(ItemId("item-4"), "豆腐"),
            ),
        ),
    )
}

@Preview
@Composable
private fun ItemListScreenLoadingPreview() {
    ItemListScreenPreview(ItemListUiState.Loading)
}

@Preview
@Composable
private fun ItemListScreenNoItemsPreview() {
    ItemListScreenPreview(ItemListUiState.NoItems)
}

@Preview
@Composable
private fun ItemListScreenLoadFailedPreview() {
    ItemListScreenPreview(ItemListUiState.LoadFailed)
}

@Composable
private fun ItemListScreenPreview(uiState: ItemListUiState) {
    ScreenPreview { ItemListScreen(uiState, onItemClick = {}, onRetry = {}) }
}

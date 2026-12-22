package com.example.recipedeck.ui.item

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.item_list_load_failed
import com.example.recipedeck.ui.resources.item_list_no_items
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun ItemListScreenHolder(viewModel: ItemListViewModel, onItemClick: (ItemId) -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ItemListScreen(uiState, onItemClick = onItemClick, onRetry = viewModel::retry, modifier = modifier)
}

@Composable
fun ItemListScreen(uiState: ItemListUiState, onItemClick: (ItemId) -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    when (uiState) {
        ItemListUiState.Loading -> CenteredContent(modifier) { CircularProgressIndicator() }
        ItemListUiState.NoItems -> CenteredContent(modifier) { Text(stringResource(Res.string.item_list_no_items)) }
        is ItemListUiState.Shown -> LazyColumn(modifier.fillMaxSize()) {
            items(uiState.items, key = { it.id.value }) { item ->
                ListItem(headlineContent = { Text(item.displayName) }, modifier = Modifier.clickable { onItemClick(item.id) })
            }
        }
        ItemListUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.item_list_load_failed), onRetry, modifier)
    }
}

@Preview
@Composable
private fun ItemListScreenShownPreview() {
    ItemListScreenPreview(
        ItemListUiState.Shown(persistentListOf(ItemListItem(ItemId("item-1"), "玉ねぎ"), ItemListItem(ItemId("item-2"), "豆腐"))),
    )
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

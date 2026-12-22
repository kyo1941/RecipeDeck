package com.example.recipedeck.ui.item

import com.example.recipedeck.usecase.item.ObserveItemListResult
import com.example.recipedeck.usecase.item.ObserveItemListUseCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ItemListViewModelTest {
    private val onion = item("item-onion", "玉ねぎ")
    private val carrot = item("item-carrot", "にんじん")

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun TestScope.subscribed(observeItemList: ObserveItemListUseCase) = ItemListViewModel(observeItemList).also { viewModel ->
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun Itemを表示名の順に並べる() = runTest {
        val viewModel = subscribed { flowOf(ObserveItemListResult.Listed(persistentSetOf(onion, carrot))) }

        assertEquals(
            ItemListUiState.Shown(persistentListOf(ItemListItem(carrot.id, "にんじん"), ItemListItem(onion.id, "玉ねぎ"))),
            viewModel.uiState.value,
        )
    }

    @Test
    fun 読み込みに失敗したら再試行で読み直せる() = runTest {
        val results = ArrayDeque(listOf(ObserveItemListResult.Unexpected(IllegalStateException()), ObserveItemListResult.Listed(persistentSetOf())))
        val viewModel = subscribed { flowOf(results.removeFirst()) }
        assertEquals(ItemListUiState.LoadFailed, viewModel.uiState.value)

        viewModel.retry()

        assertEquals(ItemListUiState.NoItems, viewModel.uiState.value)
    }
}

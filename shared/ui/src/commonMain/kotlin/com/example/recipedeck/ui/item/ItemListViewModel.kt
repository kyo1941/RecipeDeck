package com.example.recipedeck.ui.item

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.usecase.item.ObserveItemListResult
import com.example.recipedeck.usecase.item.ObserveItemListUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

class ItemListViewModel(observeItemList: ObserveItemListUseCase) : ViewModel() {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<ItemListUiState> = retryRequests
        .onStart { emit(Unit) }
        .flatMapLatest { observeItemList() }
        .onEach { if (it is ObserveItemListResult.Unexpected) logger.e(it.cause) { "Item の一覧を読み込めなかった" } }
        .map { it.toUiState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ItemListUiState.Loading)

    fun retry() {
        retryRequests.tryEmit(Unit)
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val logger = Logger.withTag("ItemListViewModel")
    }
}

sealed interface ItemListUiState {
    data object Loading : ItemListUiState
    data object NoItems : ItemListUiState
    data class Shown(val items: ImmutableList<ItemListItem>) : ItemListUiState
    data object LoadFailed : ItemListUiState
}

data class ItemListItem(val id: ItemId, val displayName: String)

private fun ObserveItemListResult.toUiState(): ItemListUiState = when (this) {
    is ObserveItemListResult.Listed -> if (items.isEmpty()) {
        ItemListUiState.NoItems
    } else {
        ItemListUiState.Shown(items.map { ItemListItem(it.id, it.displayName.value) }.sortedBy { it.displayName }.toImmutableList())
    }
    is ObserveItemListResult.Unexpected -> ItemListUiState.LoadFailed
}

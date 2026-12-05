package com.example.recipedeck.ui.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.domain.shopping.ShoppingListItem
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemPurchasedResult
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemPurchasedUseCase
import com.example.recipedeck.usecase.shopping.ObserveShoppingListResult
import com.example.recipedeck.usecase.shopping.ObserveShoppingListUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ShoppingListViewModel(
    observeShoppingList: ObserveShoppingListUseCase,
    private val markShoppingListItemPurchased: MarkShoppingListItemPurchasedUseCase,
) : ViewModel() {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val purchaseMarkFailed = MutableStateFlow(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val shoppingList = retryRequests
        .onStart { emit(Unit) }
        .flatMapLatest { observeShoppingList() }
        .onEach { if (it is ObserveShoppingListResult.Unexpected) logger.e(it.cause) { "買い物リストを読み込めなかった" } }

    val uiState: StateFlow<ShoppingListUiState> = combine(shoppingList, purchaseMarkFailed) { result, failed -> result.toUiState(failed) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ShoppingListUiState.Loading)

    fun retry() {
        retryRequests.tryEmit(Unit)
    }

    fun markPurchased(sessionItemId: SessionItemId, isPurchased: Boolean) {
        viewModelScope.launch {
            when (val result = markShoppingListItemPurchased(sessionItemId, isPurchased)) {
                MarkShoppingListItemPurchasedResult.Marked,
                MarkShoppingListItemPurchasedResult.NoActiveSession,
                MarkShoppingListItemPurchasedResult.ShoppingListItemNoLongerExists,
                MarkShoppingListItemPurchasedResult.AllSourcesExcluded,
                -> Unit
                is MarkShoppingListItemPurchasedResult.Unexpected -> {
                    logger.e(result.cause) { "購入済みを記録できなかった" }
                    purchaseMarkFailed.value = true
                }
            }
        }
    }

    fun dismissPurchaseMarkFailure() {
        purchaseMarkFailed.value = false
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val logger = Logger.withTag("ShoppingListViewModel")
    }
}

sealed interface ShoppingListUiState {
    data object Loading : ShoppingListUiState
    data object NoActiveSession : ShoppingListUiState
    data class Shown(
        val items: ImmutableList<ShoppingListItemUiModel>,
        val purchaseMarkFailed: Boolean = false,
    ) : ShoppingListUiState
    data object LoadFailed : ShoppingListUiState
}

data class ShoppingListItemUiModel(
    val sessionItemId: SessionItemId,
    val displayName: String,
    val combinedAmount: CombinedAmount,
    val sources: ImmutableList<ShoppingListItemSource>,
    val isPurchased: Boolean,
    val canMarkPurchased: Boolean,
)

private fun ObserveShoppingListResult.toUiState(purchaseMarkFailed: Boolean): ShoppingListUiState = when (this) {
    is ObserveShoppingListResult.Listed -> ShoppingListUiState.Shown(items.map { it.toUiModel() }.toImmutableList(), purchaseMarkFailed)
    ObserveShoppingListResult.NoActiveSession -> ShoppingListUiState.NoActiveSession
    is ObserveShoppingListResult.Unexpected -> ShoppingListUiState.LoadFailed
}

private fun ShoppingListItem.toUiModel() = ShoppingListItemUiModel(
    sessionItemId = sessionItemId,
    displayName = displayName.value,
    combinedAmount = CombinedAmount.of(sourcesToBuy),
    sources = sources,
    isPurchased = isPurchased,
    canMarkPurchased = sourcesToBuy.isNotEmpty(),
)

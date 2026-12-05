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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

class ShoppingListViewModel(
    observeShoppingList: ObserveShoppingListUseCase,
    private val markShoppingListItemPurchased: MarkShoppingListItemPurchasedUseCase,
) : ViewModel() {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val pendingPurchaseMarks = MutableStateFlow(PendingPurchaseMarks())
    private var recordedPurchases: Map<SessionItemId, Boolean>? = null
    private var lastMarkId = 0L
    private val purchaseRecordings = mutableMapOf<SessionItemId, Job>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val shoppingList = retryRequests
        .onStart { emit(Unit) }
        .flatMapLatest { observeShoppingList() }
        .onEach { result ->
            when (result) {
                is ObserveShoppingListResult.Listed -> {
                    val recorded = result.items.associate { it.sessionItemId to it.isPurchased }
                    recordedPurchases = recorded
                    pendingPurchaseMarks.update { it.reconciledWith(recorded) }
                }
                ObserveShoppingListResult.NoActiveSession -> Unit
                is ObserveShoppingListResult.Unexpected -> logger.e(result.cause) { "買い物リストを読み込めなかった" }
            }
        }

    val uiState: StateFlow<ShoppingListUiState> = combine(shoppingList, pendingPurchaseMarks) { result, pending -> result.toUiState(pending) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ShoppingListUiState.Loading)

    fun retry() {
        retryRequests.tryEmit(Unit)
    }

    fun markPurchased(sessionItemId: SessionItemId, isPurchased: Boolean) {
        val markId = ++lastMarkId
        pendingPurchaseMarks.update { it.marked(sessionItemId, isPurchased, markId) }
        val previousRecording = purchaseRecordings[sessionItemId]
        purchaseRecordings[sessionItemId] = viewModelScope.launch {
            // 前の書き込みが終わるのを待たないと、取り消しが間に合わなかった前の値が後から書かれうるため。
            previousRecording?.cancelAndJoin()
            val result = markShoppingListItemPurchased(sessionItemId, isPurchased)
            if (purchaseRecordings[sessionItemId] == coroutineContext[Job]) purchaseRecordings.remove(sessionItemId)
            when (result) {
                MarkShoppingListItemPurchasedResult.Marked ->
                    pendingPurchaseMarks.update { it.recorded(sessionItemId, markId, recordedPurchases) }
                MarkShoppingListItemPurchasedResult.NoActiveSession,
                MarkShoppingListItemPurchasedResult.ShoppingListItemNoLongerExists,
                MarkShoppingListItemPurchasedResult.AllSourcesExcluded,
                -> pendingPurchaseMarks.update { it.notRecorded(sessionItemId, markId) }
                is MarkShoppingListItemPurchasedResult.Unexpected -> {
                    logger.e(result.cause) { "購入済みを記録できなかった" }
                    pendingPurchaseMarks.update { it.notRecorded(sessionItemId, markId) }
                }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val logger = Logger.withTag("ShoppingListViewModel")
    }
}

sealed interface ShoppingListUiState {
    data object Loading : ShoppingListUiState
    data object NoActiveSession : ShoppingListUiState
    data class Shown(val items: ImmutableList<ShoppingListItemUiModel>) : ShoppingListUiState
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

private fun ObserveShoppingListResult.toUiState(pendingPurchaseMarks: PendingPurchaseMarks): ShoppingListUiState = when (this) {
    is ObserveShoppingListResult.Listed -> ShoppingListUiState.Shown(items.map { it.toUiModel(pendingPurchaseMarks) }.toImmutableList())
    ObserveShoppingListResult.NoActiveSession -> ShoppingListUiState.NoActiveSession
    is ObserveShoppingListResult.Unexpected -> ShoppingListUiState.LoadFailed
}

private fun ShoppingListItem.toUiModel(pendingPurchaseMarks: PendingPurchaseMarks) = ShoppingListItemUiModel(
    sessionItemId = sessionItemId,
    displayName = displayName.value,
    combinedAmount = CombinedAmount.of(sourcesToBuy),
    sources = sources,
    isPurchased = pendingPurchaseMarks.isPurchased(sessionItemId, recorded = isPurchased),
    canMarkPurchased = sourcesToBuy.isNotEmpty(),
)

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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

class ShoppingListViewModel(
    observeShoppingList: ObserveShoppingListUseCase,
    private val markShoppingListItemPurchased: MarkShoppingListItemPurchasedUseCase,
) : ViewModel() {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val pressedPurchases = MutableStateFlow<Map<SessionItemId, Boolean>>(emptyMap())
    private val purchaseRecordings = mutableMapOf<SessionItemId, Job>()
    private val purchaseSaveFailureNotice = MutableStateFlow(PurchaseSaveFailureNotice.NOT_NEEDED)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val shoppingList = retryRequests
        .onStart { emit(Unit) }
        .flatMapLatest { observeShoppingList() }
        .onEach { result ->
            when (result) {
                is ObserveShoppingListResult.Listed -> pressedPurchases.update { pressed ->
                    pressed.filterNot { (sessionItemId, isPurchased) ->
                        result.items.any { it.sessionItemId == sessionItemId && it.isPurchased == isPurchased }
                    }
                }
                ObserveShoppingListResult.NoActiveSession -> Unit
                is ObserveShoppingListResult.Unexpected -> logger.e(result.cause) { "買い物リストを読み込めなかった" }
            }
        }

    val uiState: StateFlow<ShoppingListUiState> =
        combine(shoppingList, pressedPurchases, purchaseSaveFailureNotice) { result, pressed, notice ->
            result.toUiState(pressed, showsPurchaseSaveFailure = notice == PurchaseSaveFailureNotice.SHOWING)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ShoppingListUiState.Loading)

    fun retry() {
        retryRequests.tryEmit(Unit)
    }

    fun togglePurchased(sessionItemId: SessionItemId) {
        // 画面に描かれている値から反転すると、描き直される前に続けて押したとき、同じ値を2回渡すため。
        val state = uiState.value
        if (state !is ShoppingListUiState.Shown) return
        val item = state.items.find { it.sessionItemId == sessionItemId } ?: return
        val isPurchasedNow = pressedPurchases.value[sessionItemId] ?: item.isPurchased
        markPurchased(sessionItemId, isPurchased = !isPurchasedNow)
    }

    private fun markPurchased(sessionItemId: SessionItemId, isPurchased: Boolean) {
        pressedPurchases.update { it + (sessionItemId to isPurchased) }
        val previousRecording = purchaseRecordings[sessionItemId]
        // 書き込みがすぐ終わる場合も、終わったときに自分が最新の書き込みだと分かるよう、登録してから始める。
        val recording = viewModelScope.launch(start = CoroutineStart.LAZY) {
            // 前の書き込みが終わるのを待たないと、取り消しが間に合わなかった前の値が後から書かれうるため。
            previousRecording?.cancelAndJoin()
            val result = markShoppingListItemPurchased(sessionItemId, isPurchased)
            val isLatestRecording = purchaseRecordings[sessionItemId] == coroutineContext[Job]
            if (isLatestRecording) purchaseRecordings.remove(sessionItemId)
            when (result) {
                // 押した値は、observe から同じ値が届いたときに忘れる。書き終わった時点で忘れると、届くまでの間に古い値で反転してしまうため。
                MarkShoppingListItemPurchasedResult.Marked -> Unit
                MarkShoppingListItemPurchasedResult.NoActiveSession,
                MarkShoppingListItemPurchasedResult.ShoppingListItemNoLongerExists,
                MarkShoppingListItemPurchasedResult.AllSourcesExcluded,
                -> if (isLatestRecording) pressedPurchases.update { it - sessionItemId }
                // 保存できないのは空き容量の不足かファイルの破損で、すぐには直らない。その日の買い物を続けられるよう、押した値を出し続ける。
                is MarkShoppingListItemPurchasedResult.Unexpected -> {
                    logger.e(result.cause) { "購入済みを記録できなかった" }
                    purchaseSaveFailureNotice.update { if (it == PurchaseSaveFailureNotice.NOT_NEEDED) PurchaseSaveFailureNotice.SHOWING else it }
                }
            }
        }
        purchaseRecordings[sessionItemId] = recording
        recording.start()
    }

    fun finishShowingPurchaseSaveFailure() {
        purchaseSaveFailureNotice.update { if (it == PurchaseSaveFailureNotice.SHOWING) PurchaseSaveFailureNotice.SHOWN else it }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val logger = Logger.withTag("ShoppingListViewModel")
    }
}

private enum class PurchaseSaveFailureNotice { NOT_NEEDED, SHOWING, SHOWN }

sealed interface ShoppingListUiState {
    data object Loading : ShoppingListUiState
    data object NoActiveSession : ShoppingListUiState
    data class Shown(
        val items: ImmutableList<ShoppingListItemUiModel>,
        val showsPurchaseSaveFailure: Boolean = false,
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

private fun ObserveShoppingListResult.toUiState(
    pressedPurchases: Map<SessionItemId, Boolean>,
    showsPurchaseSaveFailure: Boolean,
): ShoppingListUiState = when (this) {
    is ObserveShoppingListResult.Listed ->
        ShoppingListUiState.Shown(items.map { it.toUiModel(pressedPurchases) }.toImmutableList(), showsPurchaseSaveFailure)
    ObserveShoppingListResult.NoActiveSession -> ShoppingListUiState.NoActiveSession
    is ObserveShoppingListResult.Unexpected -> ShoppingListUiState.LoadFailed
}

private fun ShoppingListItem.toUiModel(pressedPurchases: Map<SessionItemId, Boolean>) = ShoppingListItemUiModel(
    sessionItemId = sessionItemId,
    displayName = displayName.value,
    combinedAmount = CombinedAmount.of(sourcesToBuy),
    sources = sources,
    isPurchased = pressedPurchases[sessionItemId] ?: isPurchased,
    canMarkPurchased = sourcesToBuy.isNotEmpty(),
)

package com.example.recipedeck.ui.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingListItem
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.ui.RetryableObservation
import com.example.recipedeck.usecase.shopping.FinishShoppingResult
import com.example.recipedeck.usecase.shopping.FinishShoppingUseCase
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemPurchasedResult
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemPurchasedUseCase
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemSourcesExcludedResult
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemSourcesExcludedUseCase
import com.example.recipedeck.usecase.shopping.ObserveShoppingListResult
import com.example.recipedeck.usecase.shopping.ObserveShoppingListUseCase
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShoppingListViewModel(
    observeShoppingList: ObserveShoppingListUseCase,
    private val markShoppingListItemPurchased: MarkShoppingListItemPurchasedUseCase,
    private val markSourcesExcluded: MarkShoppingListItemSourcesExcludedUseCase,
    private val undoAddingRecipes: UndoAddingRecipesToShoppingSessionUseCase,
    private val finishShopping: FinishShoppingUseCase,
    undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel() {
    private val shoppingListObservation = RetryableObservation { observeShoppingList() }
    private val purchasedBySourceId = MutableStateFlow<Map<ShoppingListItemSourceId, Boolean>?>(null)
    private val hasRestoredPurchases: Boolean
        get() = purchasedBySourceId.value != null

    // CONFLATED にすると、別の品目を続けて押したときに前の品目の書き込みが捨てられるため。
    // チェックの保存・品目を外す・元に戻す・買い物を終えるを同じ列に並べ、Session の削除とチェック保存が競合しないようにする。
    private val sessionOperations = Channel<QueuedSessionOperation>(Channel.UNLIMITED)
    private val finishStatus = MutableStateFlow(FinishShoppingStatus.NOT_REQUESTED)
    private val _showsRemovalFailure = MutableStateFlow(false)
    val showsRemovalFailure: StateFlow<Boolean> = _showsRemovalFailure.asStateFlow()
    private val purchaseSaveFailureNotice = MutableStateFlow(PurchaseSaveFailureNotice.NOT_NEEDED)

    private val shoppingList = shoppingListObservation.results
        .onEach { result ->
            when (result) {
                is ObserveShoppingListResult.Listed -> addPurchasesOfNewSources(result.items)
                ObserveShoppingListResult.NoActiveSession -> {
                    cancelFinish()
                    discardFinishFailure()
                    discardRemovalFailure()
                }
                is ObserveShoppingListResult.Unexpected -> logger.e(result.cause) { "買い物リストを読み込めなかった" }
            }
        }
        .filterNot { it is ObserveShoppingListResult.Unexpected && hasRestoredPurchases }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val uiState: StateFlow<ShoppingListUiState> =
        combine(shoppingList.filterNotNull(), purchasedBySourceId, finishStatus) { result, purchases, finishStatus ->
            result.toUiState(purchases.orEmpty(), finishStatus)
        }.stateIn(viewModelScope, SharingStarted.Lazily, ShoppingListUiState.Loading)

    private val _undoTarget = MutableStateFlow<ShoppingListUndoTarget?>(null)
    val undoTarget: StateFlow<ShoppingListUndoTarget?> = _undoTarget.asStateFlow()

    val showsPurchaseSaveFailure: StateFlow<Boolean> = purchaseSaveFailureNotice
        .map { it == PurchaseSaveFailureNotice.SHOWING }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    init {
        viewModelScope.launch {
            for (operation in sessionOperations) {
                when (operation) {
                    is QueuedSessionOperation.MarkItemPurchased -> record(operation)
                    is QueuedSessionOperation.RemoveItem -> excludeSources(operation.target)
                    is QueuedSessionOperation.Undo -> when (val target = operation.target) {
                        is ShoppingListUndoTarget.RecipeAddition -> undoAddition(target.sessionRecipeIds)
                        is ShoppingListUndoTarget.ItemRemoval -> undoRemoval(target)
                    }
                    QueuedSessionOperation.FinishShopping -> finish()
                }
            }
        }
        viewModelScope.launch {
            undoableRecipeAdditions.added
                .filterIsInstance<UndoableRecipeAddition.FromShoppingList>()
                .collect { _undoTarget.value = ShoppingListUndoTarget.RecipeAddition(it.sessionRecipeIds) }
        }
    }

    fun discardUndoTarget() {
        _undoTarget.value = null
    }

    fun discardUndoTargetIfStill(target: ShoppingListUndoTarget) {
        _undoTarget.compareAndSet(target, null)
    }

    fun undo() {
        val target = _undoTarget.getAndUpdate { null } ?: return
        sessionOperations.trySend(QueuedSessionOperation.Undo(target))
    }

    fun requestFinish() {
        finishStatus.update { if (it == FinishShoppingStatus.FINISHING) it else FinishShoppingStatus.CONFIRMING }
    }

    fun cancelFinish() {
        finishStatus.compareAndSet(FinishShoppingStatus.CONFIRMING, FinishShoppingStatus.NOT_REQUESTED)
    }

    fun confirmFinish() {
        if (!finishStatus.compareAndSet(FinishShoppingStatus.CONFIRMING, FinishShoppingStatus.FINISHING)) return
        sessionOperations.trySend(QueuedSessionOperation.FinishShopping)
    }

    fun discardFinishFailure() {
        finishStatus.compareAndSet(FinishShoppingStatus.FAILED, FinishShoppingStatus.NOT_REQUESTED)
    }

    fun discardRemovalFailure() {
        _showsRemovalFailure.value = false
    }

    /**
     * TODO: 手動追加を足す操作ができたら、手動追加も外せるようにする。
     * 今は手動追加のある品目ができないので、Recipe から来た内訳だけを外す。
     */
    fun remove(sessionItemId: SessionItemId, recipeIds: Set<RecipeId>) {
        discardRemovalFailure()
        if (finishStatus.value == FinishShoppingStatus.FINISHING) return
        val shown = uiState.value as? ShoppingListUiState.Shown ?: return
        val item = shown.items.find { it.sessionItemId == sessionItemId } ?: return
        val sourcesToRemove = item.recipeSources.filter { it.recipeId in recipeIds }.ifEmpty { return }

        val target = ShoppingListUndoTarget.ItemRemoval(
            displayName = item.displayName,
            sourceIds = sourcesToRemove.flatMap { it.sourceIds }.toSet(),
            isWholeItem = sourcesToRemove.size == item.sources.size,
        )
        sessionOperations.trySend(QueuedSessionOperation.RemoveItem(target))
    }

    fun retry() = shoppingListObservation.retry()

    fun togglePurchased(sessionItemId: SessionItemId) {
        val listed = shoppingList.value as? ObserveShoppingListResult.Listed ?: return
        val item = listed.items.find { it.sessionItemId == sessionItemId }?.withPurchases(purchasedBySourceId.value.orEmpty()) ?: return
        if (item.sourcesToBuy.isEmpty()) return
        markPurchased(item, isPurchased = !item.isPurchased)
    }

    private fun markPurchased(item: ShoppingListItem, isPurchased: Boolean) {
        val sourceIds = item.sourcesToBuy.map { it.id }.toSet()
        purchasedBySourceId.update { it.orEmpty() + sourceIds.associateWith { isPurchased } }
        sessionOperations.trySend(QueuedSessionOperation.MarkItemPurchased(sourceIds, isPurchased))
    }

    private fun addPurchasesOfNewSources(items: ImmutableList<ShoppingListItem>) {
        purchasedBySourceId.update { purchases ->
            val known = purchases.orEmpty()
            known + items.flatMap { it.sources }.filterNot { it.id in known }.associate { it.id to it.isPurchased }
        }
    }

    private suspend fun record(request: QueuedSessionOperation.MarkItemPurchased) {
        when (val result = markShoppingListItemPurchased(request.sourceIds, request.isPurchased)) {
            MarkShoppingListItemPurchasedResult.Marked,
            MarkShoppingListItemPurchasedResult.NoActiveSession,
            MarkShoppingListItemPurchasedResult.SourceNoLongerExists,
            -> Unit
            is MarkShoppingListItemPurchasedResult.Unexpected -> {
                logger.e(result.cause) { "購入済みを記録できなかった" }
                purchaseSaveFailureNotice.update { if (it == PurchaseSaveFailureNotice.NOT_NEEDED) PurchaseSaveFailureNotice.SHOWING else it }
            }
        }
    }

    private suspend fun excludeSources(target: ShoppingListUndoTarget.ItemRemoval) {
        when (val result = markSourcesExcluded(target.sourceIds, isExcluded = true)) {
            is MarkShoppingListItemSourcesExcludedResult.Marked ->
                if (result.changedSourceIds.isNotEmpty()) _undoTarget.value = target.copy(sourceIds = result.changedSourceIds)
            MarkShoppingListItemSourcesExcludedResult.NoActiveSession,
            MarkShoppingListItemSourcesExcludedResult.SourceNoLongerExists,
            -> Unit
            is MarkShoppingListItemSourcesExcludedResult.Unexpected -> {
                logger.e(result.cause) { "品目を外せなかった" }
                _showsRemovalFailure.value = true
            }
        }
    }

    private suspend fun undoRemoval(target: ShoppingListUndoTarget.ItemRemoval) {
        when (val result = markSourcesExcluded(target.sourceIds, isExcluded = false)) {
            is MarkShoppingListItemSourcesExcludedResult.Marked,
            MarkShoppingListItemSourcesExcludedResult.NoActiveSession,
            MarkShoppingListItemSourcesExcludedResult.SourceNoLongerExists,
            -> Unit
            is MarkShoppingListItemSourcesExcludedResult.Unexpected -> logger.e(result.cause) { "外した品目を元に戻せなかった" }
        }
    }

    private suspend fun undoAddition(sessionRecipeIds: ImmutableList<SessionRecipeId>) {
        when (val result = undoAddingRecipes(sessionRecipeIds)) {
            UndoAddingRecipesToShoppingSessionResult.Undone,
            UndoAddingRecipesToShoppingSessionResult.NoActiveSession,
            UndoAddingRecipesToShoppingSessionResult.SessionRecipeNoLongerExists,
            -> Unit
            is UndoAddingRecipesToShoppingSessionResult.Unexpected ->
                logger.e(result.cause) { "Session への Recipe の追加を元に戻せなかった" }
        }
    }

    private suspend fun finish() {
        when (val result = finishShopping()) {
            FinishShoppingResult.Finished,
            FinishShoppingResult.NoActiveSession,
            -> {
                discardUndoTarget()
                finishStatus.value = FinishShoppingStatus.NOT_REQUESTED
            }
            is FinishShoppingResult.Unexpected -> {
                logger.e(result.cause) { "買い物を終えられなかった" }
                finishStatus.value = FinishShoppingStatus.FAILED
            }
        }
    }

    fun finishPurchaseSaveFailureNotice() {
        purchaseSaveFailureNotice.update { if (it == PurchaseSaveFailureNotice.SHOWING) PurchaseSaveFailureNotice.SHOWN else it }
    }

    fun interruptPurchaseSaveFailureNotice() {
        purchaseSaveFailureNotice.update { if (it == PurchaseSaveFailureNotice.SHOWING) PurchaseSaveFailureNotice.NOT_NEEDED else it }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val logger = Logger.withTag("ShoppingListViewModel")
    }
}

private sealed interface QueuedSessionOperation {
    data class MarkItemPurchased(val sourceIds: Set<ShoppingListItemSourceId>, val isPurchased: Boolean) : QueuedSessionOperation
    data class RemoveItem(val target: ShoppingListUndoTarget.ItemRemoval) : QueuedSessionOperation
    data class Undo(val target: ShoppingListUndoTarget) : QueuedSessionOperation
    data object FinishShopping : QueuedSessionOperation
}

private enum class PurchaseSaveFailureNotice { NOT_NEEDED, SHOWING, SHOWN }

sealed interface ShoppingListUiState {
    data object Loading : ShoppingListUiState
    data object NoActiveSession : ShoppingListUiState
    data class Shown(
        val items: ImmutableList<ShoppingListItemUiModel>,
        val finishStatus: FinishShoppingStatus,
    ) : ShoppingListUiState {
        val purchasedItemCount: Int = items.count { it.isPurchased }
        val unpurchasedItemCount: Int = items.size - purchasedItemCount
        val hasUnpurchasedItems: Boolean get() = unpurchasedItemCount > 0
    }

    data object LoadFailed : ShoppingListUiState
}

enum class FinishShoppingStatus { NOT_REQUESTED, CONFIRMING, FINISHING, FAILED }

sealed interface ShoppingListUndoTarget {
    data class RecipeAddition(val sessionRecipeIds: ImmutableList<SessionRecipeId>) : ShoppingListUndoTarget
    data class ItemRemoval(
        val displayName: String,
        val sourceIds: Set<ShoppingListItemSourceId>,
        val isWholeItem: Boolean,
    ) : ShoppingListUndoTarget
}

data class ShoppingListItemUiModel(
    val sessionItemId: SessionItemId,
    val displayName: String,
    val combinedAmount: CombinedAmount,
    val sources: ImmutableList<ShoppingListItemSourceUiModel>,
    val isPurchased: Boolean,
) {
    val recipeSources: List<ShoppingListItemSourceUiModel.FromRecipe>
        get() = sources.filterIsInstance<ShoppingListItemSourceUiModel.FromRecipe>()
}

sealed interface ShoppingListItemSourceUiModel {
    data class FromRecipe(
        val recipeId: RecipeId,
        val recipeName: String,
        val combinedAmount: CombinedAmount,
        val sourceIds: Set<ShoppingListItemSourceId>,
    ) : ShoppingListItemSourceUiModel

    data class Manual(val amount: Amount?) : ShoppingListItemSourceUiModel
}

private fun ObserveShoppingListResult.toUiState(
    purchases: Map<ShoppingListItemSourceId, Boolean>,
    finishStatus: FinishShoppingStatus,
): ShoppingListUiState = when (this) {
    is ObserveShoppingListResult.Listed -> ShoppingListUiState.Shown(
        items = items.mapNotNull { it.withPurchases(purchases).toUiModelOrNull() }.toImmutableList(),
        finishStatus = finishStatus,
    )
    ObserveShoppingListResult.NoActiveSession -> ShoppingListUiState.NoActiveSession
    is ObserveShoppingListResult.Unexpected -> ShoppingListUiState.LoadFailed
}

private fun ShoppingListItem.withPurchases(purchases: Map<ShoppingListItemSourceId, Boolean>): ShoppingListItem =
    copy(
        sources = sources.map { source ->
            val isPurchased = purchases[source.id] ?: source.isPurchased
            when (source) {
                is ShoppingListItemSource.FromRecipe -> source.copy(isPurchased = isPurchased)
                is ShoppingListItemSource.Manual -> source.copy(isPurchased = isPurchased)
            }
        }.toImmutableList(),
    )

private fun ShoppingListItem.toUiModelOrNull(): ShoppingListItemUiModel? {
    val sources = sourcesToBuy
    if (sources.isEmpty()) return null

    return ShoppingListItemUiModel(
        sessionItemId = sessionItemId,
        displayName = displayName.value,
        combinedAmount = CombinedAmount.of(sources),
        sources = sources.combinedByRecipe(),
        isPurchased = isPurchased,
    )
}

private fun List<ShoppingListItemSource>.combinedByRecipe(): ImmutableList<ShoppingListItemSourceUiModel> {
    val fromRecipes = filterIsInstance<ShoppingListItemSource.FromRecipe>()
        .groupBy { it.sourceRecipeId }
        .map { (recipeId, sources) ->
            ShoppingListItemSourceUiModel.FromRecipe(
                recipeId = recipeId,
                recipeName = sources.last().recipeName.value,
                combinedAmount = CombinedAmount.of(sources),
                sourceIds = sources.map { it.id }.toSet(),
            )
        }
    val manuals = filterIsInstance<ShoppingListItemSource.Manual>().map { ShoppingListItemSourceUiModel.Manual(it.amount) }
    return (fromRecipes + manuals).toImmutableList()
}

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
    // チェックの保存・品目の削除・元に戻す・買い物を終えるを同じ列に並べ、Session の削除とチェック保存が競合しないようにする。
    private val sessionOperations = Channel<QueuedSessionOperation>(Channel.UNLIMITED)
    private val operation = MutableStateFlow<ShoppingListOperation>(ShoppingListOperation.NotRequested)
    private val _showsDeletionFailure = MutableStateFlow(false)
    val showsDeletionFailure: StateFlow<Boolean> = _showsDeletionFailure.asStateFlow()
    private val purchaseSaveFailureNotice = MutableStateFlow(PurchaseSaveFailureNotice.NOT_NEEDED)

    private val shoppingList = shoppingListObservation.results
        .onEach { result ->
            when (result) {
                is ObserveShoppingListResult.Listed -> addPurchasesOfNewSources(result.items)
                ObserveShoppingListResult.NoActiveSession -> {
                    operation.update { if (it == ShoppingListOperation.Finishing) it else ShoppingListOperation.NotRequested }
                    discardDeletionFailure()
                }
                is ObserveShoppingListResult.Unexpected -> logger.e(result.cause) { "買い物リストを読み込めなかった" }
            }
        }
        .filterNot { it is ObserveShoppingListResult.Unexpected && hasRestoredPurchases }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val uiState: StateFlow<ShoppingListUiState> =
        combine(shoppingList.filterNotNull(), purchasedBySourceId, operation) { result, purchases, operation ->
            result.toUiState(purchases.orEmpty(), operation)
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
                    is QueuedSessionOperation.DeleteItem -> delete(operation.target)
                    is QueuedSessionOperation.Undo -> when (val target = operation.target) {
                        is ShoppingListUndoTarget.RecipeAddition -> undoAddition(target.sessionRecipeIds)
                        is ShoppingListUndoTarget.ItemDeletion -> undoDeletion(target)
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
        if (target is ShoppingListUndoTarget.ItemDeletion) purchasedBySourceId.update { it.orEmpty() + target.purchasedBySourceId }
        sessionOperations.trySend(QueuedSessionOperation.Undo(target))
    }

    fun requestFinish() {
        operation.update { if (it == ShoppingListOperation.Finishing) it else ShoppingListOperation.ConfirmingFinish }
    }

    fun cancelFinish() {
        operation.compareAndSet(ShoppingListOperation.ConfirmingFinish, ShoppingListOperation.NotRequested)
    }

    fun confirmFinish() {
        if (!operation.compareAndSet(ShoppingListOperation.ConfirmingFinish, ShoppingListOperation.Finishing)) return
        sessionOperations.trySend(QueuedSessionOperation.FinishShopping)
    }

    fun discardFinishFailure() {
        operation.compareAndSet(ShoppingListOperation.FinishFailed, ShoppingListOperation.NotRequested)
    }

    fun discardDeletionFailure() {
        _showsDeletionFailure.value = false
    }

    fun requestDeletion(sessionItemId: SessionItemId) {
        if (operation.value == ShoppingListOperation.Finishing) return
        val shown = uiState.value as? ShoppingListUiState.Shown ?: return
        val item = shown.items.find { it.sessionItemId == sessionItemId } ?: return
        val recipeSources = item.sources.filterIsInstance<ShoppingListItemSourceUiModel.FromRecipe>()
        if (recipeSources.size > 1) {
            operation.value = ShoppingListOperation.ChoosingSourcesToDelete(
                sessionItemId = sessionItemId,
                displayName = item.displayName,
                choices = recipeSources.map { DeletionChoice(it, isSelected = true) }.toImmutableList(),
            )
        } else {
            startDeletion(item.displayName, recipeSources.flatMap { it.sourceIds }.toSet(), isWholeItem = true)
        }
    }

    fun toggleDeletionChoice(recipeId: RecipeId) {
        operation.update { if (it is ShoppingListOperation.ChoosingSourcesToDelete) it.selectionToggled(recipeId) else it }
    }

    fun cancelDeletion() {
        operation.update { if (it is ShoppingListOperation.ChoosingSourcesToDelete) ShoppingListOperation.NotRequested else it }
    }

    fun confirmDeletion() {
        val choosing = operation.value as? ShoppingListOperation.ChoosingSourcesToDelete ?: return
        if (choosing.selectedSourceIds.isEmpty()) return
        operation.value = ShoppingListOperation.NotRequested
        startDeletion(choosing.displayName, choosing.selectedSourceIds, isWholeItem = choosing.choices.all { it.isSelected })
    }

    private fun startDeletion(displayName: String, sourceIds: Set<ShoppingListItemSourceId>, isWholeItem: Boolean) {
        if (sourceIds.isEmpty()) return
        discardDeletionFailure()
        val purchases = purchasedBySourceId.value.orEmpty().filterKeys { it in sourceIds }
        sessionOperations.trySend(QueuedSessionOperation.DeleteItem(ShoppingListUndoTarget.ItemDeletion(displayName, purchases, isWholeItem)))
    }

    fun retry() = shoppingListObservation.retry()

    fun togglePurchased(sessionItemId: SessionItemId) {
        val listed = shoppingList.value as? ObserveShoppingListResult.Listed ?: return
        val item = listed.items.find { it.sessionItemId == sessionItemId }?.withPurchases(purchasedBySourceId.value.orEmpty()) ?: return
        if (item.sourcesToBuy.isEmpty()) return
        markPurchased(item, isPurchased = !item.isPurchased)
    }

    private fun markPurchased(item: ShoppingListItem, isPurchased: Boolean) {
        purchasedBySourceId.update { it.orEmpty() + item.sourcesToBuy.associate { source -> source.id to isPurchased } }
        sessionOperations.trySend(QueuedSessionOperation.MarkItemPurchased(item.sessionItemId, isPurchased))
    }

    private fun addPurchasesOfNewSources(items: ImmutableList<ShoppingListItem>) {
        purchasedBySourceId.update { purchases ->
            val known = purchases.orEmpty()
            known + items.flatMap { it.sources }.filterNot { it.id in known }.associate { it.id to it.isPurchased }
        }
    }

    private suspend fun record(request: QueuedSessionOperation.MarkItemPurchased) {
        when (val result = markShoppingListItemPurchased(request.sessionItemId, request.isPurchased)) {
            MarkShoppingListItemPurchasedResult.Marked,
            MarkShoppingListItemPurchasedResult.NoActiveSession,
            MarkShoppingListItemPurchasedResult.ShoppingListItemNoLongerExists,
            MarkShoppingListItemPurchasedResult.AllSourcesExcluded,
            -> Unit
            is MarkShoppingListItemPurchasedResult.Unexpected -> {
                logger.e(result.cause) { "購入済みを記録できなかった" }
                purchaseSaveFailureNotice.update { if (it == PurchaseSaveFailureNotice.NOT_NEEDED) PurchaseSaveFailureNotice.SHOWING else it }
            }
        }
    }

    private suspend fun delete(target: ShoppingListUndoTarget.ItemDeletion) {
        when (val result = markSourcesExcluded(target.sourceIds, isExcluded = true)) {
            MarkShoppingListItemSourcesExcludedResult.Marked -> _undoTarget.value = target
            MarkShoppingListItemSourcesExcludedResult.NoActiveSession,
            MarkShoppingListItemSourcesExcludedResult.SourceNoLongerExists,
            -> Unit
            is MarkShoppingListItemSourcesExcludedResult.Unexpected -> {
                logger.e(result.cause) { "品目を削除できなかった" }
                _showsDeletionFailure.value = true
            }
        }
    }

    private suspend fun undoDeletion(target: ShoppingListUndoTarget.ItemDeletion) {
        when (val result = markSourcesExcluded(target.sourceIds, isExcluded = false)) {
            MarkShoppingListItemSourcesExcludedResult.Marked,
            MarkShoppingListItemSourcesExcludedResult.NoActiveSession,
            MarkShoppingListItemSourcesExcludedResult.SourceNoLongerExists,
            -> Unit
            is MarkShoppingListItemSourcesExcludedResult.Unexpected -> logger.e(result.cause) { "品目の削除を元に戻せなかった" }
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
                operation.value = ShoppingListOperation.NotRequested
            }
            is FinishShoppingResult.Unexpected -> {
                logger.e(result.cause) { "買い物を終えられなかった" }
                operation.value = ShoppingListOperation.FinishFailed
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
    data class MarkItemPurchased(val sessionItemId: SessionItemId, val isPurchased: Boolean) : QueuedSessionOperation
    data class DeleteItem(val target: ShoppingListUndoTarget.ItemDeletion) : QueuedSessionOperation
    data class Undo(val target: ShoppingListUndoTarget) : QueuedSessionOperation
    data object FinishShopping : QueuedSessionOperation
}

private enum class PurchaseSaveFailureNotice { NOT_NEEDED, SHOWING, SHOWN }

sealed interface ShoppingListUiState {
    data object Loading : ShoppingListUiState
    data object NoActiveSession : ShoppingListUiState
    data class Shown(
        val items: ImmutableList<ShoppingListItemUiModel>,
        val operation: ShoppingListOperation,
    ) : ShoppingListUiState {
        val hasUnpurchasedItems: Boolean get() = items.any { !it.isPurchased }
    }

    data object LoadFailed : ShoppingListUiState
}

sealed interface ShoppingListOperation {
    data object NotRequested : ShoppingListOperation
    data object ConfirmingFinish : ShoppingListOperation
    data object Finishing : ShoppingListOperation
    data object FinishFailed : ShoppingListOperation
    data class ChoosingSourcesToDelete(
        val sessionItemId: SessionItemId,
        val displayName: String,
        val choices: ImmutableList<DeletionChoice>,
    ) : ShoppingListOperation {
        val selectedSourceIds: Set<ShoppingListItemSourceId>
            get() = choices.filter { it.isSelected }.flatMap { it.source.sourceIds }.toSet()

        fun selectionToggled(recipeId: RecipeId): ChoosingSourcesToDelete =
            copy(choices = choices.map { if (it.source.recipeId == recipeId) it.copy(isSelected = !it.isSelected) else it }.toImmutableList())
    }
}

data class DeletionChoice(val source: ShoppingListItemSourceUiModel.FromRecipe, val isSelected: Boolean)

sealed interface ShoppingListUndoTarget {
    data class RecipeAddition(val sessionRecipeIds: ImmutableList<SessionRecipeId>) : ShoppingListUndoTarget
    data class ItemDeletion(
        val displayName: String,
        val purchasedBySourceId: Map<ShoppingListItemSourceId, Boolean>,
        val isWholeItem: Boolean,
    ) : ShoppingListUndoTarget {
        val sourceIds: Set<ShoppingListItemSourceId> get() = purchasedBySourceId.keys
    }
}

data class ShoppingListItemUiModel(
    val sessionItemId: SessionItemId,
    val displayName: String,
    val combinedAmount: CombinedAmount,
    val sources: ImmutableList<ShoppingListItemSourceUiModel>,
    val isPurchased: Boolean,
)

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
    operation: ShoppingListOperation,
): ShoppingListUiState = when (this) {
    is ObserveShoppingListResult.Listed -> ShoppingListUiState.Shown(
        items = items.mapNotNull { it.withPurchases(purchases).toUiModelOrNull() }.toImmutableList(),
        operation = operation,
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

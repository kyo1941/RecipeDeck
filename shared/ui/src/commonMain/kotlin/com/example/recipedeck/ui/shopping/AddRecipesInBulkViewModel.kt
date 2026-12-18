package com.example.recipedeck.ui.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.usecase.recipe.ObserveRecipeListResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeListUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface AddRecipesInBulkActions {
    fun retry()
    fun increaseMultiplier(recipeId: RecipeId)
    fun decreaseMultiplier(recipeId: RecipeId)
    fun place(recipeId: RecipeId)
    fun openCart()
    fun backToChoosing()
    fun remove(recipeId: RecipeId)
    fun undoRemoval()
    fun discardRemovalUndoIfStill(removed: RemovedRecipeCartEntry)
    fun requestClose()
    fun discard()
    fun keepCart()
    fun requestAddition()
    fun cancelAddition()
    fun confirmAddition()
}

class AddRecipesInBulkViewModel(
    observeRecipeList: ObserveRecipeListUseCase,
    private val observeRecipe: ObserveRecipeUseCase,
    private val addRecipesToShoppingSession: AddRecipesToShoppingSessionUseCase,
    private val undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel(), AddRecipesInBulkActions {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val status = MutableStateFlow<AddRecipesInBulkStatus>(AddRecipesInBulkStatus.InProgress(AddRecipesInBulkState()))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val recipeList = retryRequests
        .onStart { emit(Unit) }
        .mapLatest { observeRecipeList().first() }
        .onEach { if (it is ObserveRecipeListResult.Unexpected) logger.e(it.cause) { "カートに入れる Recipe の一覧を読み込めなかった" } }

    private val uiStateOfList: Flow<AddRecipesInBulkUiState> = combine(recipeList, status) { result, status ->
        when (status) {
            is AddRecipesInBulkStatus.InProgress -> result.toUiState(status.state)
            AddRecipesInBulkStatus.Finished -> AddRecipesInBulkUiState.Closed
        }
    }

    // 一覧と合わせた流れは、一覧を読み終えるまで何も流さない。読み込み中に閉じても待たせないように、終えたことは別に流す。
    val uiState: StateFlow<AddRecipesInBulkUiState> = merge(uiStateOfList, status.filterIsInstance<AddRecipesInBulkStatus.Finished>().map { AddRecipesInBulkUiState.Closed })
        .stateIn(viewModelScope, SharingStarted.Lazily, AddRecipesInBulkUiState.Loading)

    override fun retry() {
        retryRequests.tryEmit(Unit)
    }

    override fun increaseMultiplier(recipeId: RecipeId) = updateState { it.withMultiplierIncreased(recipeId) }

    override fun decreaseMultiplier(recipeId: RecipeId) = updateState { it.withMultiplierDecreased(recipeId) }

    override fun place(recipeId: RecipeId) {
        val placing = stateInProgress?.placementStarted(recipeId) ?: return
        status.value = AddRecipesInBulkStatus.InProgress(placing)
        viewModelScope.launch {
            val result = observeRecipe(recipeId).first()
            when (result) {
                is ObserveRecipeResult.Found -> Unit
                ObserveRecipeResult.RecipeNoLongerExists -> logger.w { "カートに入れる Recipe が見つからなかった" }
                is ObserveRecipeResult.Unexpected -> logger.e(result.cause) { "カートに入れる Recipe を読み込めなかった" }
            }
            updateState { it.placementFinished(recipeId, result) }
        }
    }

    override fun openCart() = updateState { it.cartOpened() }

    override fun backToChoosing() = updateState { it.backToChoosingRequested() }

    override fun remove(recipeId: RecipeId) = updateState { it.removed(recipeId) }

    override fun undoRemoval() = updateState { it.removalUndone() }

    override fun discardRemovalUndoIfStill(removed: RemovedRecipeCartEntry) = updateState { it.removalUndoDiscardedIfStill(removed) }

    override fun requestClose() = updateStatus { it.closeRequested() }

    override fun discard() = updateStatus { it.discardConfirmed() }

    override fun keepCart() = updateState { it.discardCancelled() }

    override fun requestAddition() = updateState { it.additionRequested() }

    override fun cancelAddition() = updateState { it.additionCancelled() }

    override fun confirmAddition() {
        val saving = stateInProgress?.additionConfirmed() ?: return
        status.value = AddRecipesInBulkStatus.InProgress(saving)
        viewModelScope.launch {
            when (val result = addRecipesToShoppingSession(saving.contents.toAdditionInputs())) {
                is AddRecipesToShoppingSessionResult.Added -> {
                    undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(result.sessionRecipeIds))
                    updateStatus { it.added() }
                }
                // TODO: Recipe の削除・下書きに戻す手段や Item の削除ができて、これらが起きるようになったら、どの Recipe かを示す文言にする。今は保存の失敗として伝える。
                is AddRecipesToShoppingSessionResult.RecipeIsDraft,
                is AddRecipesToShoppingSessionResult.RecipeNoLongerExists,
                is AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists,
                -> updateState { it.additionFailed() }
                // 名前のない材料はカートに入らないので、起きない。
                is AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired -> updateState { it.additionFailed() }
                is AddRecipesToShoppingSessionResult.Unexpected -> {
                    logger.e(result.cause) { "カートの Recipe を Session に追加できなかった" }
                    updateState { it.additionFailed() }
                }
            }
        }
    }

    private val stateInProgress: AddRecipesInBulkState? get() = (status.value as? AddRecipesInBulkStatus.InProgress)?.state

    private fun updateState(transform: (AddRecipesInBulkState) -> AddRecipesInBulkState) =
        updateStatus { AddRecipesInBulkStatus.InProgress(transform(it)) }

    private fun updateStatus(transform: (AddRecipesInBulkState) -> AddRecipesInBulkStatus) =
        status.update { if (it is AddRecipesInBulkStatus.InProgress) transform(it.state) else it }

    private companion object {
        val logger = Logger.withTag("AddRecipesInBulkViewModel")
    }
}

sealed interface AddRecipesInBulkUiState {
    data object Loading : AddRecipesInBulkUiState
    data object LoadFailed : AddRecipesInBulkUiState
    data class Open(
        val choosableRecipes: ImmutableList<ChoosableRecipe>,
        val state: AddRecipesInBulkState,
    ) : AddRecipesInBulkUiState
    data object Closed : AddRecipesInBulkUiState
}

data class ChoosableRecipe(
    val id: RecipeId,
    val name: String,
    val multiplierToApply: Multiplier,
    val canDecreaseMultiplier: Boolean,
    val canIncreaseMultiplier: Boolean,
    val isPlacing: Boolean,
)

private fun ObserveRecipeListResult.toUiState(state: AddRecipesInBulkState): AddRecipesInBulkUiState {
    return when (this) {
        is ObserveRecipeListResult.Listed -> AddRecipesInBulkUiState.Open(
            choosableRecipes = recipes
                .filter { it.status == RecipeStatus.READY }
                .sortedWith(compareBy({ it.name.value }, { it.id.value }))
                .map { recipe ->
                    ChoosableRecipe(
                        id = recipe.id,
                        name = recipe.name.value,
                        multiplierToApply = state.multiplierToApplyOf(recipe.id),
                        canDecreaseMultiplier = state.canDecreaseMultiplier(recipe.id),
                        canIncreaseMultiplier = state.canIncreaseMultiplier(recipe.id),
                        isPlacing = state.isPlacing(recipe.id),
                    )
                }
                .toImmutableList(),
            state = state,
        )
        is ObserveRecipeListResult.Unexpected -> AddRecipesInBulkUiState.LoadFailed
    }
}

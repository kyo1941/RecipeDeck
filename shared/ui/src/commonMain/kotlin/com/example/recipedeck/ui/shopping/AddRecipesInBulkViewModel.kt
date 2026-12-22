package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingListItem
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.ui.recipe.ItemCandidateSearcher
import com.example.recipedeck.ui.recipe.ItemQuery
import com.example.recipedeck.usecase.recipe.ObserveRecipeListResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeListUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionUseCase
import com.example.recipedeck.usecase.shopping.GetPlannedShoppingListResult
import com.example.recipedeck.usecase.shopping.GetPlannedShoppingListUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
    fun editChoosableRecipe(recipeId: RecipeId)
    fun editCartEntry(recipeId: RecipeId)
    fun retryEditor()
    fun selectEditorMultiplier(multiplier: Multiplier)
    fun openCart()
    fun backToChoosing()
    fun selectView(view: RecipeCartView)
    fun retryPreview()
    fun remove(recipeId: RecipeId)
    fun undoRemoval()
    fun discardRemovalUndoIfStill(removed: RemovedRecipeCartEntry)
    fun requestClose()
    fun discard()
    fun keepCart()
    fun requestShoppingListAddition()
    fun cancelShoppingListAddition()
    fun confirmShoppingListAddition()
}

class AddRecipesInBulkViewModel(
    observeRecipeList: ObserveRecipeListUseCase,
    private val observeRecipe: ObserveRecipeUseCase,
    private val addRecipesToShoppingSession: AddRecipesToShoppingSessionUseCase,
    private val getPlannedShoppingList: GetPlannedShoppingListUseCase,
    itemCandidateSearcher: ItemCandidateSearcher,
    private val undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel(),
    AddRecipesInBulkActions {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val previewRetryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val status = MutableStateFlow<AddRecipesInBulkStatus>(AddRecipesInBulkStatus.InProgress(AddRecipesInBulkState()))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val recipeList = retryRequests
        .onStart { emit(Unit) }
        .mapLatest { observeRecipeList().first() }
        .onEach { if (it is ObserveRecipeListResult.Unexpected) logger.e(it.cause) { "カートに入れる Recipe の一覧を読み込めなかった" } }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val plannedShoppingList = status
        .filterIsInstance<AddRecipesInBulkStatus.InProgress>()
        .map { it.state.contents.toShoppingListAdditionInputs() }
        .distinctUntilChanged()
        .combine(previewRetryRequests.onStart { emit(Unit) }) { additions, _ -> additions }
        .mapLatest { additions -> if (additions.isEmpty()) null else getPlannedShoppingList(additions) }
        .onEach { if (it is GetPlannedShoppingListResult.Unexpected) logger.e(it.cause) { "カートを足した後の買い物リストを求められなかった" } }

    private val itemQueries: Flow<ItemQuery?> = status.map { status ->
        when (status) {
            is AddRecipesInBulkStatus.InProgress -> when (val page = status.state.page) {
                is AddRecipesInBulkPage.Editing.ChoosableRecipe -> when (val load = page.load) {
                    is AddRecipesInBulkEditorLoad.Loaded -> load.editor.itemQuery
                    AddRecipesInBulkEditorLoad.Loading,
                    AddRecipesInBulkEditorLoad.LoadFailed,
                    AddRecipesInBulkEditorLoad.RecipeNoLongerExists,
                    -> null
                }
                is AddRecipesInBulkPage.Editing.CartEntry -> page.editor.itemQuery
                is AddRecipesInBulkPage.Choosing, is AddRecipesInBulkPage.Cart -> null
            }
            AddRecipesInBulkStatus.Finished -> null
        }
    }

    private val uiStateOfList: Flow<AddRecipesInBulkUiState> = combine(recipeList, status, plannedShoppingList) { result, status, planned ->
        when (status) {
            is AddRecipesInBulkStatus.InProgress -> result.toUiState(status.state, planned)
            AddRecipesInBulkStatus.Finished -> AddRecipesInBulkUiState.Closed
        }
    }

    // 一覧と合わせた流れは、一覧を読み終えるまで何も流さない。読み込み中に閉じても待たせないように、終えたことは別に流す。
    val uiState: StateFlow<AddRecipesInBulkUiState> = merge(uiStateOfList, status.filterIsInstance<AddRecipesInBulkStatus.Finished>().map { AddRecipesInBulkUiState.Closed })
        .stateIn(viewModelScope, SharingStarted.Lazily, AddRecipesInBulkUiState.Loading)

    val editorActions: SessionRecipeEditorActions = EditorActions()

    init {
        viewModelScope.launch {
            itemCandidateSearcher.foundItems(itemQueries).collect { found ->
                updateEditor { it.copy(foundItems = found) }
            }
        }
    }

    override fun retry() {
        retryRequests.tryEmit(Unit)
    }

    override fun increaseMultiplier(recipeId: RecipeId) = updateState { it.withMultiplierIncreased(recipeId) }

    override fun decreaseMultiplier(recipeId: RecipeId) = updateState { it.withMultiplierDecreased(recipeId) }

    override fun place(recipeId: RecipeId) {
        val current = when (val currentStatus = status.value) {
            is AddRecipesInBulkStatus.InProgress -> currentStatus.state
            AddRecipesInBulkStatus.Finished -> return
        }
        val placing = current.placementStarted(recipeId) ?: return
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

    override fun editChoosableRecipe(recipeId: RecipeId) {
        val current = when (val currentStatus = status.value) {
            is AddRecipesInBulkStatus.InProgress -> currentStatus.state
            AddRecipesInBulkStatus.Finished -> return
        }
        val started = current.choosableRecipeEditingStarted(recipeId) ?: return
        status.value = AddRecipesInBulkStatus.InProgress(started)
        viewModelScope.launch { loadEditor(recipeId) }
    }

    override fun editCartEntry(recipeId: RecipeId) = updateState { it.cartEntryEditingStarted(recipeId) }

    override fun retryEditor() {
        val current = when (val currentStatus = status.value) {
            is AddRecipesInBulkStatus.InProgress -> currentStatus.state
            AddRecipesInBulkStatus.Finished -> return
        }
        val retrying = current.editorLoadRetried() ?: return
        val recipeId = (retrying.page as? AddRecipesInBulkPage.Editing)?.recipeId ?: return
        status.value = AddRecipesInBulkStatus.InProgress(retrying)
        viewModelScope.launch { loadEditor(recipeId) }
    }

    override fun selectEditorMultiplier(multiplier: Multiplier) = updateState { it.withEditorMultiplierSelected(multiplier) }

    override fun openCart() = updateState { it.cartOpened() }

    override fun backToChoosing() = updateState { it.backToChoosingRequested() }

    override fun selectView(view: RecipeCartView) = updateState { it.copy(view = view) }

    override fun retryPreview() {
        previewRetryRequests.tryEmit(Unit)
    }

    override fun remove(recipeId: RecipeId) = updateState { it.removed(recipeId) }

    override fun undoRemoval() = updateState { it.removalUndone() }

    override fun discardRemovalUndoIfStill(removed: RemovedRecipeCartEntry) = updateState { it.removalUndoDiscardedIfStill(removed) }

    override fun requestClose() = updateStatus { it.closeRequested() }

    override fun discard() = updateStatus { it.discardConfirmed() }

    override fun keepCart() = updateState { it.discardCancelled() }

    override fun requestShoppingListAddition() = updateState { it.shoppingListAdditionRequested() }

    override fun cancelShoppingListAddition() = updateState { it.shoppingListAdditionCancelled() }

    override fun confirmShoppingListAddition() {
        val current = when (val currentStatus = status.value) {
            is AddRecipesInBulkStatus.InProgress -> currentStatus.state
            AddRecipesInBulkStatus.Finished -> return
        }
        val saving = current.shoppingListAdditionConfirmed() ?: return
        status.value = AddRecipesInBulkStatus.InProgress(saving)
        viewModelScope.launch {
            when (val result = addRecipesToShoppingSession(saving.contents.toShoppingListAdditionInputs())) {
                is AddRecipesToShoppingSessionResult.Added -> {
                    undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(result.sessionRecipeIds))
                    updateStatus { it.addedToShoppingList() }
                }
                // TODO: Recipe の削除・下書きに戻す手段や Item の削除ができて、これらが起きるようになったら、どの Recipe かを示す文言にする。今は保存の失敗として伝える。
                is AddRecipesToShoppingSessionResult.RecipeIsDraft,
                is AddRecipesToShoppingSessionResult.RecipeNoLongerExists,
                is AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists,
                -> updateState { it.shoppingListAdditionFailed() }
                // 名前のない材料はカートに入らないので、起きない。
                is AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired -> updateState { it.shoppingListAdditionFailed() }
                is AddRecipesToShoppingSessionResult.Unexpected -> {
                    logger.e(result.cause) { "カートの Recipe を Session に追加できなかった" }
                    updateState { it.shoppingListAdditionFailed() }
                }
            }
        }
    }

    private suspend fun loadEditor(recipeId: RecipeId) {
        val result = observeRecipe(recipeId).first()
        if (result is ObserveRecipeResult.Unexpected) logger.e(result.cause) { "カートに入れる Recipe を読み込めなかった" }
        updateState { it.editorLoadFinished(recipeId, result) }
    }

    private fun updateEditor(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorUiState) = updateState { it.withEditorChanged(transform) }

    private fun updateForm(transform: (SessionRecipeForm) -> SessionRecipeForm) = updateEditor { it.withFormChanged(transform) }

    private fun updateRecipeIngredient(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm) =
        updateForm { it.withRecipeIngredientChanged(key, transform) }

    private fun finishEditing() = updateState { current ->
        current.editingFinished() ?: current.also { logger.e { "カートの Recipe に足し込めないほど大きな分量になった" } }
    }

    private fun updateState(transform: (AddRecipesInBulkState) -> AddRecipesInBulkState) =
        updateStatus { AddRecipesInBulkStatus.InProgress(transform(it)) }

    private fun updateStatus(transform: (AddRecipesInBulkState) -> AddRecipesInBulkStatus) =
        status.update { if (it is AddRecipesInBulkStatus.InProgress) transform(it.state) else it }

    private inner class EditorActions : SessionRecipeEditorActions {
        override fun changeRecipeIngredientQuantity(key: Long, quantity: TextFieldValue) =
            updateRecipeIngredient(key) { it.withQuantity(quantity) }

        override fun insertRecipeIngredientFractionSlash(key: Long) =
            updateRecipeIngredient(key) { it.withFractionSlash() }

        override fun changeRecipeIngredientUnit(key: Long, unit: AmountUnit?) =
            updateRecipeIngredient(key) { it.withUnit(unit) }

        override fun changeExcluded(key: Long, isExcluded: Boolean) = updateRecipeIngredient(key) { it.withExcluded(isExcluded) }

        override fun changeExtraIngredientName(key: Long, name: String) = updateEditor { it.withExtraIngredientNameChanged(key, name) }

        override fun selectExtraItem(key: Long, item: Item) = updateEditor { it.withExtraItemSelected(key, item) }

        override fun changeExtraIngredientQuantity(key: Long, quantity: TextFieldValue) =
            updateForm { it.withExtraIngredientChanged(key) { ingredient -> ingredient.withQuantity(quantity) } }

        override fun insertExtraIngredientFractionSlash(key: Long) =
            updateForm { it.withExtraIngredientChanged(key) { ingredient -> ingredient.withFractionSlash() } }

        override fun changeExtraIngredientUnit(key: Long, unit: AmountUnit?) =
            updateForm { it.withExtraIngredientChanged(key) { ingredient -> ingredient.withUnit(unit) } }

        override fun addExtraIngredient() = updateForm { it.withExtraIngredientAdded() }

        override fun removeExtraIngredient(key: Long) = updateForm { it.withExtraIngredientRemoved(key) }

        override fun save() = finishEditing()

        override fun requestClose() = updateState { it.editingCloseRequested() }

        override fun discard() = updateState { it.editingCancelled() }

        override fun keepEditing() = updateEditor { it.copy(isConfirmingDiscard = false) }
    }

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
        val preview: RecipeCartPreview,
    ) : AddRecipesInBulkUiState {
        val recipesInCart: ImmutableList<RecipeInCart> =
            state.contents.entries.map { RecipeInCart(it, canEdit = state.canEditCartEntry(it.recipeId)) }.toImmutableList()
    }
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

data class RecipeInCart(val entry: RecipeCartEntry, val canEdit: Boolean)

sealed interface RecipeCartPreview {
    data object Empty : RecipeCartPreview
    data class Shown(
        val itemsInCart: ImmutableList<ItemInCart>,
        val itemsAfterShoppingListAddition: ImmutableList<ItemAfterShoppingListAddition>,
    ) : RecipeCartPreview
    data object Failed : RecipeCartPreview

    data class ItemInCart(val displayName: String, val combinedAmount: CombinedAmount)

    data class ItemAfterShoppingListAddition(val displayName: String, val combinedAmount: CombinedAmount, val isPurchased: Boolean)
}

private fun GetPlannedShoppingListResult?.toPreview(): RecipeCartPreview = when (this) {
    null,
    GetPlannedShoppingListResult.NoRecipesToAdd,
    -> RecipeCartPreview.Empty
    is GetPlannedShoppingListResult.Listed -> RecipeCartPreview.Shown(
        itemsInCart = items.itemsInCart(sessionRecipeIds.toSet()),
        itemsAfterShoppingListAddition = items.itemsAfterShoppingListAddition(),
    )
    is GetPlannedShoppingListResult.RecipeIsDraft,
    is GetPlannedShoppingListResult.RecipeNoLongerExists,
    is GetPlannedShoppingListResult.SelectedItemNoLongerExists,
    is GetPlannedShoppingListResult.IngredientDisplayNameRequired,
    is GetPlannedShoppingListResult.Unexpected,
    -> RecipeCartPreview.Failed
}

private fun List<ShoppingListItem>.itemsInCart(sessionRecipeIdsInCart: Set<SessionRecipeId>): ImmutableList<RecipeCartPreview.ItemInCart> =
    mapNotNull { item ->
        item.sourcesToBuy
            .filter { it is ShoppingListItemSource.FromRecipe && it.sessionRecipeId in sessionRecipeIdsInCart }
            .takeIf { it.isNotEmpty() }
            ?.let { RecipeCartPreview.ItemInCart(item.displayName.value, CombinedAmount.of(it)) }
    }.toImmutableList()

private fun List<ShoppingListItem>.itemsAfterShoppingListAddition(): ImmutableList<RecipeCartPreview.ItemAfterShoppingListAddition> =
    filter { it.sourcesToBuy.isNotEmpty() }
        .map { RecipeCartPreview.ItemAfterShoppingListAddition(it.displayName.value, CombinedAmount.of(it.sourcesToBuy), it.isPurchased) }
        .toImmutableList()

private fun ObserveRecipeListResult.toUiState(state: AddRecipesInBulkState, planned: GetPlannedShoppingListResult?): AddRecipesInBulkUiState {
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
            preview = planned.toPreview(),
        )
        is ObserveRecipeListResult.Unexpected -> AddRecipesInBulkUiState.LoadFailed
    }
}

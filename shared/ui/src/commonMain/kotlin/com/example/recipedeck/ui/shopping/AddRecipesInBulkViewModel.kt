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
import com.example.recipedeck.usecase.recipe.GetRecipeListResult
import com.example.recipedeck.usecase.recipe.GetRecipeListUseCase
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.recipe.GetRecipeUseCase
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AddRecipesInBulkViewModel(
    getRecipeList: GetRecipeListUseCase,
    private val getRecipe: GetRecipeUseCase,
    private val addRecipesToShoppingSession: AddRecipesToShoppingSessionUseCase,
    getPlannedShoppingList: GetPlannedShoppingListUseCase,
    itemCandidateSearcher: ItemCandidateSearcher,
    private val undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel() {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val previewRetryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val _uiState = MutableStateFlow<AddRecipesInBulkUiState>(AddRecipesInBulkUiState.Loading)
    val uiState: StateFlow<AddRecipesInBulkUiState> = _uiState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val recipeList = retryRequests
        .onStart { emit(Unit) }
        .mapLatest { getRecipeList() }
        .onEach { if (it is GetRecipeListResult.Unexpected) logger.e(it.cause) { "カートに入れる Recipe の一覧を読み込めなかった" } }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val plannedShoppingList = _uiState
        .filterIsInstance<AddRecipesInBulkUiState.Open>()
        .map { it.state.contents.toShoppingListAdditionInputs() }
        .distinctUntilChanged()
        .combine(previewRetryRequests.onStart { emit(Unit) }) { additions, _ -> additions }
        .mapLatest { additions -> if (additions.isEmpty()) null else getPlannedShoppingList(additions) }
        .onEach { if (it is GetPlannedShoppingListResult.Unexpected) logger.e(it.cause) { "カートを足した後の買い物リストを求められなかった" } }

    private val itemQueries: Flow<ItemQuery?> = _uiState.map { uiState ->
        when (uiState) {
            is AddRecipesInBulkUiState.Open -> when (val page = uiState.state.page) {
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
            AddRecipesInBulkUiState.Loading,
            AddRecipesInBulkUiState.LoadFailed,
            AddRecipesInBulkUiState.Closed,
            -> null
        }
    }

    val editorActions: SessionRecipeEditorActions = EditorActions()

    init {
        viewModelScope.launch {
            recipeList.collect { result -> _uiState.update { it.recipeListRead(result) } }
        }
        viewModelScope.launch {
            plannedShoppingList.collect { planned -> updateOpen { it.copy(preview = planned.toPreview()) } }
        }
        viewModelScope.launch {
            itemCandidateSearcher.foundItems(itemQueries).collect { found ->
                updateEditor { it.copy(foundItems = found) }
            }
        }
    }

    fun retry() {
        retryRequests.tryEmit(Unit)
    }

    fun increaseMultiplier(recipeId: RecipeId) = updateState { it.withMultiplierIncreased(recipeId) }

    fun decreaseMultiplier(recipeId: RecipeId) = updateState { it.withMultiplierDecreased(recipeId) }

    fun place(recipeId: RecipeId) {
        val open = _uiState.value as? AddRecipesInBulkUiState.Open ?: return
        val placing = open.state.placementStarted(recipeId) ?: return
        _uiState.value = open.withState(placing)
        viewModelScope.launch {
            val result = getRecipe(recipeId)
            when (result) {
                is GetRecipeResult.Found -> Unit
                GetRecipeResult.RecipeNoLongerExists -> logger.w { "カートに入れる Recipe が見つからなかった" }
                is GetRecipeResult.Unexpected -> logger.e(result.cause) { "カートに入れる Recipe を読み込めなかった" }
            }
            updateState { it.placementFinished(recipeId, result) }
        }
    }

    fun editChoosableRecipe(recipeId: RecipeId) {
        val open = _uiState.value as? AddRecipesInBulkUiState.Open ?: return
        val started = open.state.choosableRecipeEditingStarted(recipeId) ?: return
        _uiState.value = open.withState(started)
        viewModelScope.launch { loadEditor(recipeId) }
    }

    fun editCartEntry(recipeId: RecipeId) = updateState { it.cartEntryEditingStarted(recipeId) }

    fun retryEditor() {
        val open = _uiState.value as? AddRecipesInBulkUiState.Open ?: return
        val retrying = open.state.editorLoadRetried() ?: return
        val recipeId = (retrying.page as? AddRecipesInBulkPage.Editing)?.recipeId ?: return
        _uiState.value = open.withState(retrying)
        viewModelScope.launch { loadEditor(recipeId) }
    }

    fun selectEditorMultiplier(multiplier: Multiplier) = updateState { it.withEditorMultiplierSelected(multiplier) }

    fun openCart() = updateState { it.cartOpened() }

    fun backToChoosing() = updateState { it.backToChoosingRequested() }

    fun selectView(view: RecipeCartView) = updateState { it.copy(view = view) }

    fun retryPreview() {
        previewRetryRequests.tryEmit(Unit)
    }

    fun remove(recipeId: RecipeId) = updateState { it.removed(recipeId) }

    fun undoRemoval() = updateState { it.removalUndone() }

    fun discardRemovalUndoIfStill(removed: RemovedRecipeCartEntry) = updateState { it.removalUndoDiscardedIfStill(removed) }

    fun requestClose() = _uiState.update { current ->
        when (current) {
            is AddRecipesInBulkUiState.Open -> current.withStatus(current.state.closeRequested())
            AddRecipesInBulkUiState.Loading,
            AddRecipesInBulkUiState.LoadFailed,
            AddRecipesInBulkUiState.Closed,
            -> AddRecipesInBulkUiState.Closed
        }
    }

    fun discard() = updateStatus { it.discardConfirmed() }

    fun keepCart() = updateState { it.discardCancelled() }

    fun requestShoppingListAddition() = updateState { it.shoppingListAdditionRequested() }

    fun cancelShoppingListAddition() = updateState { it.shoppingListAdditionCancelled() }

    fun confirmShoppingListAddition() {
        val open = _uiState.value as? AddRecipesInBulkUiState.Open ?: return
        val saving = open.state.shoppingListAdditionConfirmed() ?: return
        _uiState.value = open.withState(saving)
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
        val result = getRecipe(recipeId)
        if (result is GetRecipeResult.Unexpected) logger.e(result.cause) { "カートに入れる Recipe を読み込めなかった" }
        updateState { it.editorLoadFinished(recipeId, result) }
    }

    private fun updateEditor(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorUiState) = updateState { it.withEditorChanged(transform) }

    private fun updateForm(transform: (SessionRecipeForm) -> SessionRecipeForm) = updateEditor { it.withFormChanged(transform) }

    private fun updateRecipeIngredient(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm) =
        updateForm { it.withRecipeIngredientChanged(key, transform) }

    private fun finishEditing() = updateState { current ->
        current.editingFinished() ?: current.also { logger.e { "カートの Recipe に足し込めないほど大きな分量になった" } }
    }

    private fun updateState(transform: (AddRecipesInBulkState) -> AddRecipesInBulkState) = updateOpen { it.withState(transform(it.state)) }

    private fun updateStatus(transform: (AddRecipesInBulkState) -> AddRecipesInBulkStatus) = updateOpen { it.withStatus(transform(it.state)) }

    private fun updateOpen(transform: (AddRecipesInBulkUiState.Open) -> AddRecipesInBulkUiState) =
        _uiState.update { if (it is AddRecipesInBulkUiState.Open) transform(it) else it }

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

        fun withState(state: AddRecipesInBulkState): Open =
            copy(choosableRecipes = choosableRecipes.map { ChoosableRecipe.of(it.id, it.name, state) }.toImmutableList(), state = state)

        fun withStatus(status: AddRecipesInBulkStatus): AddRecipesInBulkUiState = when (status) {
            is AddRecipesInBulkStatus.InProgress -> withState(status.state)
            AddRecipesInBulkStatus.Finished -> Closed
        }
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
) {
    companion object {
        fun of(id: RecipeId, name: String, state: AddRecipesInBulkState): ChoosableRecipe = ChoosableRecipe(
            id = id,
            name = name,
            multiplierToApply = state.multiplierToApplyOf(id),
            canDecreaseMultiplier = state.canDecreaseMultiplier(id),
            canIncreaseMultiplier = state.canIncreaseMultiplier(id),
            isPlacing = state.isPlacing(id),
        )
    }
}

data class RecipeInCart(val entry: RecipeCartEntry, val canEdit: Boolean)

sealed interface RecipeCartPreview {
    data object Empty : RecipeCartPreview
    data class Shown(
        val itemsInCart: ImmutableList<ItemInCart>,
        val itemsAfterShoppingListAddition: ImmutableList<ItemAfterShoppingListAddition>,
    ) : RecipeCartPreview
    data object Failed : RecipeCartPreview

    data class ItemInCart(val displayName: String, val combinedAmount: CombinedAmount)

    data class ItemAfterShoppingListAddition(val displayName: String, val combinedAmount: CombinedAmount, val status: ItemStatus)

    enum class ItemStatus { ADDED_FROM_CART, UNPURCHASED, PURCHASED }
}

private fun GetPlannedShoppingListResult?.toPreview(): RecipeCartPreview = when (this) {
    null,
    GetPlannedShoppingListResult.NoRecipesToAdd,
    -> RecipeCartPreview.Empty
    is GetPlannedShoppingListResult.Listed -> {
        val sessionRecipeIdsInCart = sessionRecipeIds.toSet()
        RecipeCartPreview.Shown(
            itemsInCart = items.itemsInCart(sessionRecipeIdsInCart),
            itemsAfterShoppingListAddition = items.itemsAfterShoppingListAddition(sessionRecipeIdsInCart),
        )
    }
    is GetPlannedShoppingListResult.RecipeIsDraft,
    is GetPlannedShoppingListResult.RecipeNoLongerExists,
    is GetPlannedShoppingListResult.SelectedItemNoLongerExists,
    is GetPlannedShoppingListResult.IngredientDisplayNameRequired,
    is GetPlannedShoppingListResult.Unexpected,
    -> RecipeCartPreview.Failed
}

private fun List<ShoppingListItem>.itemsInCart(sessionRecipeIdsInCart: Set<SessionRecipeId>): ImmutableList<RecipeCartPreview.ItemInCart> =
    mapNotNull { item ->
        item.sourcesToBuyFromCart(sessionRecipeIdsInCart)
            .takeIf { it.isNotEmpty() }
            ?.let { RecipeCartPreview.ItemInCart(item.displayName.value, CombinedAmount.of(it)) }
    }.toImmutableList()

private fun List<ShoppingListItem>.itemsAfterShoppingListAddition(
    sessionRecipeIdsInCart: Set<SessionRecipeId>,
): ImmutableList<RecipeCartPreview.ItemAfterShoppingListAddition> =
    filter { it.sourcesToBuy.isNotEmpty() }
        .map { item ->
            val status = when {
                item.sourcesToBuyFromCart(sessionRecipeIdsInCart).isNotEmpty() -> RecipeCartPreview.ItemStatus.ADDED_FROM_CART
                item.isPurchased -> RecipeCartPreview.ItemStatus.PURCHASED
                else -> RecipeCartPreview.ItemStatus.UNPURCHASED
            }
            RecipeCartPreview.ItemAfterShoppingListAddition(item.displayName.value, CombinedAmount.of(item.sourcesToBuy), status)
        }
        .toImmutableList()

private fun ShoppingListItem.sourcesToBuyFromCart(sessionRecipeIdsInCart: Set<SessionRecipeId>): List<ShoppingListItemSource> =
    sourcesToBuy.filter { it is ShoppingListItemSource.FromRecipe && it.sessionRecipeId in sessionRecipeIdsInCart }

private fun AddRecipesInBulkUiState.recipeListRead(result: GetRecipeListResult): AddRecipesInBulkUiState = when (this) {
    AddRecipesInBulkUiState.Loading, AddRecipesInBulkUiState.LoadFailed -> result.toUiState()
    is AddRecipesInBulkUiState.Open, AddRecipesInBulkUiState.Closed -> this
}

private fun GetRecipeListResult.toUiState(): AddRecipesInBulkUiState = when (this) {
    is GetRecipeListResult.Listed -> {
        val state = AddRecipesInBulkState()
        AddRecipesInBulkUiState.Open(
            choosableRecipes = recipes
                .filter { it.status == RecipeStatus.READY }
                .sortedWith(compareBy({ it.name.value }, { it.id.value }))
                .map { ChoosableRecipe.of(it.id, it.name.value, state) }
                .toImmutableList(),
            state = state,
            preview = RecipeCartPreview.Empty,
        )
    }
    is GetRecipeListResult.Unexpected -> AddRecipesInBulkUiState.LoadFailed
}

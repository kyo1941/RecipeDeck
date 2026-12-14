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
import com.example.recipedeck.ui.recipe.ItemCandidateSearcher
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
    fun editChoosableRecipe(recipeId: RecipeId)
    fun editEntry(recipeId: RecipeId)
    fun retryEditor()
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
    itemCandidateSearcher: ItemCandidateSearcher,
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

    val editorActions: SessionRecipeEditorActions = CartEditorActions()

    init {
        viewModelScope.launch {
            itemCandidateSearcher.searchWhenQueried(status.map { (it as? AddRecipesInBulkStatus.InProgress)?.state?.editingEditor()?.itemQuery }) { found ->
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

    override fun editChoosableRecipe(recipeId: RecipeId) {
        val target = AddRecipesInBulkEditTarget.ChoosableRecipe(recipeId)
        val started = stateInProgress?.editingStarted(target, AddRecipesInBulkEditor.Loading) ?: return
        if (started.page !is AddRecipesInBulkPage.Editing) return
        status.value = AddRecipesInBulkStatus.InProgress(started)
        viewModelScope.launch { loadEditor(target) }
    }

    override fun editEntry(recipeId: RecipeId) {
        val entry = stateInProgress?.contents?.entries?.find { it.recipeId == recipeId } ?: return
        val editor = AddRecipesInBulkEditor.Loaded(SessionRecipeEditorUiState.startingWith(entry.form, multiplierToApply = null))
        updateState { it.editingStarted(AddRecipesInBulkEditTarget.Entry(recipeId), editor) }
    }

    override fun retryEditor() {
        val editing = stateInProgress?.page as? AddRecipesInBulkPage.Editing ?: return
        if (editing.editor != AddRecipesInBulkEditor.LoadFailed) return
        updateState { it.withEditor { AddRecipesInBulkEditor.Loading } }
        viewModelScope.launch { loadEditor(editing.target) }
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

    private suspend fun loadEditor(target: AddRecipesInBulkEditTarget) {
        val editor = when (val result = observeRecipe(target.recipeId).first()) {
            is ObserveRecipeResult.Found -> AddRecipesInBulkEditor.Loaded(
                SessionRecipeEditorUiState.startingWith(SessionRecipeForm.of(result), stateInProgress?.multiplierToApplyOf(target.recipeId) ?: return),
            )
            ObserveRecipeResult.RecipeNoLongerExists -> AddRecipesInBulkEditor.RecipeNoLongerExists
            is ObserveRecipeResult.Unexpected -> AddRecipesInBulkEditor.LoadFailed
                .also { logger.e(result.cause) { "カートに入れる Recipe を読み込めなかった" } }
        }
        updateState { current ->
            val editing = current.page as? AddRecipesInBulkPage.Editing
            if (editing?.target == target && editing.editor == AddRecipesInBulkEditor.Loading) current.withEditor { editor } else current
        }
    }

    private fun updateEditor(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorUiState) = updateState { current ->
        current.withEditor { editor -> if (editor is AddRecipesInBulkEditor.Loaded) editor.copy(editor = transform(editor.editor)) else editor }
    }

    private fun updateForm(transform: (SessionRecipeForm) -> SessionRecipeForm) = updateEditor { it.withFormChanged(transform) }

    private fun updateRecipeIngredient(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm) =
        updateForm { it.withRecipeIngredientChanged(key, transform) }

    private fun loadedEditor(): SessionRecipeEditorUiState? =
        ((stateInProgress?.page as? AddRecipesInBulkPage.Editing)?.editor as? AddRecipesInBulkEditor.Loaded)?.editor

    private fun finishEditing() {
        val editor = loadedEditor() ?: return
        when (val outcome = editor.completed()) {
            is SessionRecipeEditorOutcome.Continue -> updateEditor { outcome.editor }
            SessionRecipeEditorOutcome.Finish -> updateState { current ->
                current.editingFinished(editor) ?: current.also { logger.e { "カートの Recipe に足し込めないほど大きな分量になった" } }
            }
        }
    }

    private fun closeEditing() {
        if (stateInProgress?.page !is AddRecipesInBulkPage.Editing) return
        when (val outcome = loadedEditor()?.closeRequested() ?: SessionRecipeEditorOutcome.Finish) {
            is SessionRecipeEditorOutcome.Continue -> updateEditor { outcome.editor }
            SessionRecipeEditorOutcome.Finish -> updateState { it.editingCancelled() }
        }
    }

    private val stateInProgress: AddRecipesInBulkState? get() = (status.value as? AddRecipesInBulkStatus.InProgress)?.state

    private fun updateState(transform: (AddRecipesInBulkState) -> AddRecipesInBulkState) =
        updateStatus { AddRecipesInBulkStatus.InProgress(transform(it)) }

    private fun updateStatus(transform: (AddRecipesInBulkState) -> AddRecipesInBulkStatus) =
        status.update { if (it is AddRecipesInBulkStatus.InProgress) transform(it.state) else it }

    private inner class CartEditorActions : SessionRecipeEditorActions {
        override fun selectMultiplier(multiplier: Multiplier) = updateEditor { it.withMultiplierSelected(multiplier) }

        override fun changeRecipeIngredientQuantity(key: Long, quantity: TextFieldValue) =
            updateRecipeIngredient(key) { it.withIngredientChanged { ingredient -> ingredient.withQuantity(quantity) } }

        override fun insertRecipeIngredientFractionSlash(key: Long) =
            updateRecipeIngredient(key) { it.withIngredientChanged { ingredient -> ingredient.withFractionSlash() } }

        override fun changeRecipeIngredientUnit(key: Long, unit: AmountUnit?) =
            updateRecipeIngredient(key) { it.withIngredientChanged { ingredient -> ingredient.withUnit(unit) } }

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

        override fun requestClose() = closeEditing()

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

private fun AddRecipesInBulkState.editingEditor(): SessionRecipeEditorUiState? =
    ((page as? AddRecipesInBulkPage.Editing)?.editor as? AddRecipesInBulkEditor.Loaded)?.editor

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

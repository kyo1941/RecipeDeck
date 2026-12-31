package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.recipe.ItemCandidateSearcher
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.recipe.GetRecipeUseCase
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionUseCase
import com.example.recipedeck.usecase.shopping.RecipeAdditionInput
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AddRecipeToShoppingSessionViewModel(
    private val recipeId: RecipeId,
    private val getRecipe: GetRecipeUseCase,
    private val addRecipesToShoppingSession: AddRecipesToShoppingSessionUseCase,
    private val itemCandidateSearcher: ItemCandidateSearcher,
    private val undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel(),
    SessionRecipeEditorActions {
    private val _uiState = MutableStateFlow<AddRecipeToShoppingSessionUiState>(AddRecipeToShoppingSessionUiState.Loading)
    val uiState: StateFlow<AddRecipeToShoppingSessionUiState> = _uiState.asStateFlow()

    private val editors = _uiState.filterIsInstance<AddRecipeToShoppingSessionUiState.Editing>().map { it.editor }

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            itemCandidateSearcher.foundItems(editors.map { it.itemQuery }).collect { found ->
                updateEditor { it.copy(foundItems = found) }
            }
        }
    }

    fun retry() {
        if (_uiState.value != AddRecipeToShoppingSessionUiState.LoadFailed) return
        viewModelScope.launch { load() }
    }

    fun selectMultiplier(multiplier: Multiplier) = updateEditing { it.withMultiplierSelected(multiplier) }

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

    override fun save() {
        val editing = when (val state = _uiState.value) {
            is AddRecipeToShoppingSessionUiState.Editing -> state
            AddRecipeToShoppingSessionUiState.Loading,
            AddRecipeToShoppingSessionUiState.LoadFailed,
            AddRecipeToShoppingSessionUiState.NoLongerExists,
            AddRecipeToShoppingSessionUiState.Closed,
            -> return
        }
        val savingEditor = editing.editor.saveRequested() ?: return
        _uiState.value = editing.copy(editor = savingEditor)
        val multiplier = editing.multiplier.multiplierToApply
        val ingredients = savingEditor.form.toMultipliedInputs(multiplier)
        if (ingredients == null) {
            logger.e { "倍率を掛けられないほど大きな分量になった" }
            updateEditor { it.saveFailed() }
            return
        }
        viewModelScope.launch {
            val addition = RecipeAdditionInput(recipeId, multiplier, ingredients)
            when (val result = addRecipesToShoppingSession(listOf(addition))) {
                is AddRecipesToShoppingSessionResult.Added -> {
                    undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(recipeId, result.sessionRecipeIds.single()))
                    applyEditorStatus(transform = { it.saved() }, finished = AddRecipeToShoppingSessionUiState.Closed)
                }
                is AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired -> updateEditor { it.saveRejected() }
                is AddRecipesToShoppingSessionResult.RecipeNoLongerExists -> when (val state = _uiState.value) {
                    is AddRecipeToShoppingSessionUiState.Editing ->
                        if (state.editor.saveStatus == SaveStatus.Saving) _uiState.value = AddRecipeToShoppingSessionUiState.NoLongerExists
                    AddRecipeToShoppingSessionUiState.Loading,
                    AddRecipeToShoppingSessionUiState.LoadFailed,
                    AddRecipeToShoppingSessionUiState.NoLongerExists,
                    AddRecipeToShoppingSessionUiState.Closed,
                    -> Unit
                }
                // TODO: Recipe を下書きに戻す手段や Item の削除ができて、これらが起きるようになったら、専用の文言にする。今は保存の失敗として伝える。
                is AddRecipesToShoppingSessionResult.RecipeIsDraft, is AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists ->
                    updateEditor { it.saveFailed() }
                is AddRecipesToShoppingSessionResult.Unexpected -> {
                    logger.e(result.cause) { "Recipe を Session に追加できなかった" }
                    updateEditor { it.saveFailed() }
                }
            }
        }
    }

    override fun requestClose() {
        when (val state = _uiState.value) {
            is AddRecipeToShoppingSessionUiState.Editing -> _uiState.value = state.closeRequested()
            AddRecipeToShoppingSessionUiState.Loading,
            AddRecipeToShoppingSessionUiState.LoadFailed,
            AddRecipeToShoppingSessionUiState.NoLongerExists,
            -> _uiState.value = AddRecipeToShoppingSessionUiState.Closed
            AddRecipeToShoppingSessionUiState.Closed -> Unit
        }
    }

    override fun discard() {
        when (_uiState.value) {
            is AddRecipeToShoppingSessionUiState.Editing -> _uiState.value = AddRecipeToShoppingSessionUiState.Closed
            AddRecipeToShoppingSessionUiState.Loading,
            AddRecipeToShoppingSessionUiState.LoadFailed,
            AddRecipeToShoppingSessionUiState.NoLongerExists,
            AddRecipeToShoppingSessionUiState.Closed,
            -> Unit
        }
    }

    override fun keepEditing() = updateEditor { it.copy(isConfirmingDiscard = false) }

    private suspend fun load() {
        _uiState.value = AddRecipeToShoppingSessionUiState.Loading
        val next = when (val result = getRecipe(recipeId)) {
            is GetRecipeResult.Found -> AddRecipeToShoppingSessionUiState.Editing(
                editor = SessionRecipeEditorUiState.startingWith(SessionRecipeForm.of(result)),
                multiplier = MultiplierSelectionState.startingWith(),
            )
            GetRecipeResult.RecipeNoLongerExists -> AddRecipeToShoppingSessionUiState.NoLongerExists
            is GetRecipeResult.Unexpected ->
                AddRecipeToShoppingSessionUiState.LoadFailed
                    .also { logger.e(result.cause) { "Session に追加する Recipe を読み込めなかった" } }
        }
        if (_uiState.value == AddRecipeToShoppingSessionUiState.Loading) _uiState.value = next
    }

    private fun updateRecipeIngredient(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm) =
        updateForm { it.withRecipeIngredientChanged(key, transform) }

    private fun updateForm(transform: (SessionRecipeForm) -> SessionRecipeForm) = updateEditor { it.withFormChanged(transform) }

    private fun updateEditor(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorUiState) =
        updateEditing { it.copy(editor = transform(it.editor)) }

    private fun updateEditing(transform: (AddRecipeToShoppingSessionUiState.Editing) -> AddRecipeToShoppingSessionUiState) {
        when (val state = _uiState.value) {
            is AddRecipeToShoppingSessionUiState.Editing -> _uiState.value = transform(state)
            AddRecipeToShoppingSessionUiState.Loading,
            AddRecipeToShoppingSessionUiState.LoadFailed,
            AddRecipeToShoppingSessionUiState.NoLongerExists,
            AddRecipeToShoppingSessionUiState.Closed,
            -> Unit
        }
    }

    private fun applyEditorStatus(
        transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorStatus,
        finished: AddRecipeToShoppingSessionUiState,
    ) {
        updateEditing { editing ->
            when (val status = transform(editing.editor)) {
                is SessionRecipeEditorStatus.InProgress -> editing.copy(editor = status.editor)
                SessionRecipeEditorStatus.Finished -> finished
            }
        }
    }

    private companion object {
        val logger = Logger.withTag("AddRecipeToShoppingSessionViewModel")
    }
}

fun interface AddRecipeToShoppingSessionViewModelFactory {
    fun create(recipeId: RecipeId): AddRecipeToShoppingSessionViewModel
}

sealed interface AddRecipeToShoppingSessionUiState {
    data object Loading : AddRecipeToShoppingSessionUiState
    data object LoadFailed : AddRecipeToShoppingSessionUiState
    data object NoLongerExists : AddRecipeToShoppingSessionUiState
    data class Editing(
        val editor: SessionRecipeEditorUiState,
        val multiplier: MultiplierSelectionState,
    ) : AddRecipeToShoppingSessionUiState {
        val multipliedRecipeAmounts: ImmutableMap<Long, Amount?> get() = editor.form.recipeAmountsChangedBy(multiplier.multiplierToApply)

        fun withMultiplierSelected(multiplier: Multiplier): Editing =
            if (editor.saveStatus == SaveStatus.Saving) this else copy(multiplier = this.multiplier.withSelected(multiplier))

        fun closeRequested(): AddRecipeToShoppingSessionUiState = when {
            editor.saveStatus == SaveStatus.Saving -> this
            editor.hasUnsavedChanges || multiplier.hasUnsavedChanges -> copy(editor = editor.discardConfirmationRequested())
            else -> Closed
        }
    }
    data object Closed : AddRecipeToShoppingSessionUiState
}

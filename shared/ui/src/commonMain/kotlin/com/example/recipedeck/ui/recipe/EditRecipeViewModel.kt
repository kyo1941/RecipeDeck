package com.example.recipedeck.ui.recipe

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.usecase.recipe.EditRecipeResult
import com.example.recipedeck.usecase.recipe.EditRecipeUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class EditRecipeViewModel(
    private val recipeId: RecipeId,
    private val observeRecipe: ObserveRecipeUseCase,
    private val editRecipe: EditRecipeUseCase,
    private val itemCandidateSearcher: ItemCandidateSearcher,
    private val leftoverEditKeeper: LeftoverRecipeEditKeeper,
) : ViewModel(),
    RecipeEditorActions {
    private val _uiState = MutableStateFlow<EditRecipeUiState>(EditRecipeUiState.Loading)
    val uiState: StateFlow<EditRecipeUiState> = _uiState.asStateFlow()

    private val editors = _uiState.filterIsInstance<EditRecipeUiState.Editing>().map { it.editor }

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            itemCandidateSearcher.foundItems(editors.map { it.itemQuery }).collect { found ->
                updateEditor { it.copy(foundItems = found) }
            }
        }
        leftoverEditKeeper.keepSaving(viewModelScope, editors.map { it.leftoverToKeep })
    }

    fun retry() {
        if (_uiState.value != EditRecipeUiState.LoadFailed) return
        _uiState.value = EditRecipeUiState.Loading
        viewModelScope.launch { load() }
    }

    override fun changeName(name: String) = updateForm { it.copy(name = name) }

    override fun changeDraft(isDraft: Boolean) = updateForm { it.copy(isDraft = isDraft) }

    override fun changeMemo(memo: String) = updateForm { it.copy(memo = memo) }

    override fun changeIngredientName(key: Long, name: String) =
        updateEditor { it.withIngredientNameChanged(key, name) }

    override fun selectItem(key: Long, item: Item) = updateEditor { it.withItemSelected(key, item) }

    override fun changeQuantity(key: Long, quantity: TextFieldValue) =
        updateForm { it.withIngredientChanged(key) { ingredient -> ingredient.withQuantity(quantity) } }

    override fun insertFractionSlash(key: Long) = updateForm { it.withIngredientChanged(key) { ingredient -> ingredient.withFractionSlash() } }

    override fun changeUnit(key: Long, unit: AmountUnit?) = updateForm { it.withIngredientChanged(key) { ingredient -> ingredient.withUnit(unit) } }

    override fun addIngredient() = updateForm { it.withIngredientAdded() }

    override fun removeIngredient(key: Long) = updateForm { it.withIngredientRemoved(key) }

    override fun reflectLeftover() = updateEditor { it.withLeftoverReflected() }

    override fun discardLeftover() = updateEditor { it.copy(offeredLeftover = null) }

    override fun save() {
        val saving = when (val state = _uiState.value) {
            is EditRecipeUiState.Editing -> state.editor.saveRequested() ?: return
            EditRecipeUiState.Loading,
            EditRecipeUiState.LoadFailed,
            EditRecipeUiState.NoLongerExists,
            EditRecipeUiState.Closed,
            -> return
        }
        _uiState.value = EditRecipeUiState.Editing(saving)
        viewModelScope.launch {
            val form = saving.form
            when (
                val result = editRecipe(
                    recipeId = recipeId,
                    name = form.name,
                    status = form.status,
                    memo = form.memo,
                    ingredients = form.ingredients.toInputs(),
                )
            ) {
                is EditRecipeResult.Saved -> applyEditorStatus { it.saved() }
                EditRecipeResult.NameRequired, is EditRecipeResult.IngredientDisplayNameRequired -> updateEditor { it.saveRejected() }
                // TODO: Recipe の削除を作るときに、入力を新しいレシピとして保存するかを尋ねる動線を足す（spec の未確定事項）。今は入力が失われる。
                EditRecipeResult.RecipeNoLongerExists -> when (val state = _uiState.value) {
                    is EditRecipeUiState.Editing -> if (state.editor.saveStatus == SaveStatus.Saving) showNoLongerExists()
                    EditRecipeUiState.Loading,
                    EditRecipeUiState.LoadFailed,
                    EditRecipeUiState.NoLongerExists,
                    EditRecipeUiState.Closed,
                    -> Unit
                }
                is EditRecipeResult.Unexpected -> {
                    logger.e(result.cause) { "Recipe を保存できなかった" }
                    updateEditor { it.saveFailed() }
                }
            }
        }
    }

    override fun requestClose() {
        when (val state = _uiState.value) {
            is EditRecipeUiState.Editing -> applyEditorStatus(state.editor.closeRequested())
            EditRecipeUiState.Loading,
            EditRecipeUiState.LoadFailed,
            EditRecipeUiState.NoLongerExists,
            -> _uiState.value = EditRecipeUiState.Closed
            EditRecipeUiState.Closed -> Unit
        }
    }

    override fun discard() = applyEditorStatus { it.discarded() }

    override fun keepEditing() = updateEditor { it.copy(isConfirmingDiscard = false) }

    private suspend fun load() {
        val next = when (val result = observeRecipe(recipeId).first()) {
            is ObserveRecipeResult.Found ->
                EditRecipeUiState.Editing(RecipeEditorUiState.startingWith(RecipeForm.of(result)).copy(offeredLeftover = leftoverEditKeeper.read()))
            ObserveRecipeResult.RecipeNoLongerExists -> EditRecipeUiState.NoLongerExists
            is ObserveRecipeResult.Unexpected ->
                EditRecipeUiState.LoadFailed
                    .also { logger.e(result.cause) { "編集する Recipe を読み込めなかった" } }
        }
        if (_uiState.value != EditRecipeUiState.Loading) return
        if (next == EditRecipeUiState.NoLongerExists) showNoLongerExists() else _uiState.value = next
    }

    private fun showNoLongerExists() {
        _uiState.value = EditRecipeUiState.NoLongerExists
        leftoverEditKeeper.finish(viewModelScope, leftoverToKeep = null)
    }

    private fun updateForm(transform: (RecipeForm) -> RecipeForm) = updateEditor { it.withFormChanged(transform) }

    private fun updateEditor(transform: (RecipeEditorUiState) -> RecipeEditorUiState) {
        when (val state = _uiState.value) {
            is EditRecipeUiState.Editing -> _uiState.value = EditRecipeUiState.Editing(transform(state.editor))
            EditRecipeUiState.Loading,
            EditRecipeUiState.LoadFailed,
            EditRecipeUiState.NoLongerExists,
            EditRecipeUiState.Closed,
            -> Unit
        }
    }

    private fun applyEditorStatus(transform: (RecipeEditorUiState) -> RecipeEditorStatus) {
        when (val state = _uiState.value) {
            is EditRecipeUiState.Editing -> applyEditorStatus(transform(state.editor))
            EditRecipeUiState.Loading,
            EditRecipeUiState.LoadFailed,
            EditRecipeUiState.NoLongerExists,
            EditRecipeUiState.Closed,
            -> Unit
        }
    }

    private fun applyEditorStatus(status: RecipeEditorStatus) {
        when (status) {
            is RecipeEditorStatus.InProgress -> _uiState.value = EditRecipeUiState.Editing(status.editor)
            is RecipeEditorStatus.Finished -> {
                _uiState.value = EditRecipeUiState.Closed
                leftoverEditKeeper.finish(viewModelScope, status.leftoverToKeep)
            }
        }
    }

    private companion object {
        val logger = Logger.withTag("EditRecipeViewModel")
    }
}

fun interface EditRecipeViewModelFactory {
    fun create(recipeId: RecipeId): EditRecipeViewModel
}

sealed interface EditRecipeUiState {
    data object Loading : EditRecipeUiState
    data object LoadFailed : EditRecipeUiState
    data object NoLongerExists : EditRecipeUiState
    data class Editing(val editor: RecipeEditorUiState) : EditRecipeUiState
    data object Closed : EditRecipeUiState
}

package com.example.recipedeck.ui.recipe

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.usecase.recipe.CreateRecipeResult
import com.example.recipedeck.usecase.recipe.CreateRecipeUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CreateRecipeViewModel(
    private val createRecipe: CreateRecipeUseCase,
    private val itemCandidateSearcher: ItemCandidateSearcher,
    private val leftoverEditKeeper: LeftoverRecipeEditKeeper,
    private val resumesLeftover: Boolean,
) : ViewModel(),
    RecipeEditorActions {
    private val _uiState = MutableStateFlow<CreateRecipeUiState>(CreateRecipeUiState.Loading)
    val uiState: StateFlow<CreateRecipeUiState> = _uiState.asStateFlow()

    private val editors = _uiState.filterIsInstance<CreateRecipeUiState.Editing>().map { it.editor }

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            itemCandidateSearcher.foundItems(editors.map { it.itemQuery }).collect { found ->
                updateEditor { it.copy(foundItems = found) }
            }
        }
        leftoverEditKeeper.keepSaving(viewModelScope, editors.map { it.leftoverToKeep })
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
            is CreateRecipeUiState.Editing -> state.editor.saveRequested() ?: return
            CreateRecipeUiState.Loading, CreateRecipeUiState.Closed -> return
        }
        _uiState.value = CreateRecipeUiState.Editing(saving)
        viewModelScope.launch {
            val form = saving.form
            when (
                val result = createRecipe(
                    name = form.name,
                    status = form.status,
                    memo = form.memo,
                    ingredients = form.ingredients.toInputs(),
                )
            ) {
                is CreateRecipeResult.Created -> applyEditorStatus { it.saved() }
                CreateRecipeResult.NameRequired, is CreateRecipeResult.IngredientDisplayNameRequired -> updateEditor { it.saveRejected() }
                is CreateRecipeResult.Unexpected -> {
                    logger.e(result.cause) { "Recipe を作成できなかった" }
                    updateEditor { it.saveFailed() }
                }
            }
        }
    }

    override fun requestClose() {
        when (val state = _uiState.value) {
            is CreateRecipeUiState.Editing -> applyEditorStatus(state.editor.closeRequested())
            CreateRecipeUiState.Loading -> _uiState.value = CreateRecipeUiState.Closed
            CreateRecipeUiState.Closed -> Unit
        }
    }

    override fun discard() = applyEditorStatus { it.discarded() }

    override fun keepEditing() = updateEditor { it.copy(isConfirmingDiscard = false) }

    private suspend fun load() {
        val leftover = leftoverEditKeeper.read()
        val editor = RecipeEditorUiState.startingWith(RecipeForm.empty()).let {
            when {
                leftover == null -> it
                resumesLeftover -> it.copy(form = leftover)
                else -> it.copy(offeredLeftover = leftover)
            }
        }
        if (_uiState.value == CreateRecipeUiState.Loading) _uiState.value = CreateRecipeUiState.Editing(editor)
    }

    private fun updateForm(transform: (RecipeForm) -> RecipeForm) = updateEditor { it.withFormChanged(transform) }

    private fun updateEditor(transform: (RecipeEditorUiState) -> RecipeEditorUiState) {
        when (val state = _uiState.value) {
            is CreateRecipeUiState.Editing -> _uiState.value = CreateRecipeUiState.Editing(transform(state.editor))
            CreateRecipeUiState.Loading, CreateRecipeUiState.Closed -> Unit
        }
    }

    private fun applyEditorStatus(transform: (RecipeEditorUiState) -> RecipeEditorStatus) {
        when (val state = _uiState.value) {
            is CreateRecipeUiState.Editing -> applyEditorStatus(transform(state.editor))
            CreateRecipeUiState.Loading, CreateRecipeUiState.Closed -> Unit
        }
    }

    private fun applyEditorStatus(status: RecipeEditorStatus) {
        when (status) {
            is RecipeEditorStatus.InProgress -> _uiState.value = CreateRecipeUiState.Editing(status.editor)
            is RecipeEditorStatus.Finished -> {
                _uiState.value = CreateRecipeUiState.Closed
                leftoverEditKeeper.finish(viewModelScope, status.leftoverToKeep)
            }
        }
    }

    private companion object {
        val logger = Logger.withTag("CreateRecipeViewModel")
    }
}

fun interface CreateRecipeViewModelFactory {
    fun create(resumesLeftover: Boolean): CreateRecipeViewModel
}

sealed interface CreateRecipeUiState {
    data object Loading : CreateRecipeUiState
    data class Editing(val editor: RecipeEditorUiState) : CreateRecipeUiState
    data object Closed : CreateRecipeUiState
}

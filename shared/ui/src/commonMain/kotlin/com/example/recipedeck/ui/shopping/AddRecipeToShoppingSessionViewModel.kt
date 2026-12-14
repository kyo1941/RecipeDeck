package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.ui.recipe.FoundItems
import com.example.recipedeck.ui.recipe.ItemCandidateSearcher
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionUseCase
import com.example.recipedeck.usecase.shopping.RecipeAdditionInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

class AddRecipeToShoppingSessionViewModel(
    private val recipeId: RecipeId,
    private val observeRecipe: ObserveRecipeUseCase,
    private val addRecipesToShoppingSession: AddRecipesToShoppingSessionUseCase,
    private val itemCandidateSearcher: ItemCandidateSearcher,
    private val undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel(), SessionRecipeEditorActions {
    private val _uiState = MutableStateFlow<AddRecipeToShoppingSessionUiState>(AddRecipeToShoppingSessionUiState.Loading)
    val uiState: StateFlow<AddRecipeToShoppingSessionUiState> = _uiState.asStateFlow()

    private val editors = _uiState.mapNotNull { (it as? AddRecipeToShoppingSessionUiState.Editing)?.editor }

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            itemCandidateSearcher.searchWhenQueried(editors.map { it.itemQuery }) { found -> updateEditor { it.copy(foundItems = found) } }
        }
    }

    fun retry() {
        if (_uiState.value != AddRecipeToShoppingSessionUiState.LoadFailed) return
        viewModelScope.launch { load() }
    }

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

    override fun save() {
        val saving = currentEditor()?.saveRequested() ?: return
        _uiState.value = AddRecipeToShoppingSessionUiState.Editing(saving)
        val multiplier = saving.multiplierToApply
        val multiplied = multiplier?.let { saving.form.multipliedBy(it) }
        if (multiplier == null || multiplied == null) {
            logger.e { "倍率を掛けられないほど大きな分量になった" }
            updateEditor { it.saveFailed() }
            return
        }
        viewModelScope.launch {
            val addition = RecipeAdditionInput(recipeId, multiplier, multiplied.toInputs())
            when (val result = addRecipesToShoppingSession(listOf(addition))) {
                is AddRecipesToShoppingSessionResult.Added -> {
                    undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(recipeId, result.sessionRecipeIds.single()))
                    applyOutcome(transform = { it.saved() }, finished = AddRecipeToShoppingSessionUiState.Closed)
                }
                is AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired -> updateEditor { it.saveRejected() }
                is AddRecipesToShoppingSessionResult.RecipeNoLongerExists ->
                    if (currentEditor()?.saveStatus == SaveStatus.Saving) _uiState.value = AddRecipeToShoppingSessionUiState.NoLongerExists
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
        if (_uiState.value is AddRecipeToShoppingSessionUiState.Editing) {
            applyOutcome(transform = { it.closeRequested() }, finished = AddRecipeToShoppingSessionUiState.Closed)
        } else {
            _uiState.value = AddRecipeToShoppingSessionUiState.Closed
        }
    }

    override fun discard() {
        if (currentEditor() != null) _uiState.value = AddRecipeToShoppingSessionUiState.Closed
    }

    override fun keepEditing() = updateEditor { it.copy(isConfirmingDiscard = false) }

    private suspend fun load() {
        _uiState.value = AddRecipeToShoppingSessionUiState.Loading
        val next = when (val result = observeRecipe(recipeId).first()) {
            is ObserveRecipeResult.Found -> AddRecipeToShoppingSessionUiState.Editing(SessionRecipeEditorUiState.startingWith(SessionRecipeForm.of(result)))
            ObserveRecipeResult.RecipeNoLongerExists -> AddRecipeToShoppingSessionUiState.NoLongerExists
            is ObserveRecipeResult.Unexpected -> AddRecipeToShoppingSessionUiState.LoadFailed
                .also { logger.e(result.cause) { "Session に追加する Recipe を読み込めなかった" } }
        }
        if (_uiState.value == AddRecipeToShoppingSessionUiState.Loading) _uiState.value = next
    }

    private fun currentEditor(): SessionRecipeEditorUiState? = (_uiState.value as? AddRecipeToShoppingSessionUiState.Editing)?.editor

    private fun updateRecipeIngredient(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm) =
        updateForm { it.withRecipeIngredientChanged(key, transform) }

    private fun updateForm(transform: (SessionRecipeForm) -> SessionRecipeForm) = updateEditor { it.withFormChanged(transform) }

    private fun updateEditor(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorUiState) {
        val editor = currentEditor() ?: return
        _uiState.value = AddRecipeToShoppingSessionUiState.Editing(transform(editor))
    }

    private fun applyOutcome(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorOutcome, finished: AddRecipeToShoppingSessionUiState) {
        val editor = currentEditor() ?: return
        _uiState.value = when (val outcome = transform(editor)) {
            is SessionRecipeEditorOutcome.Continue -> AddRecipeToShoppingSessionUiState.Editing(outcome.editor)
            SessionRecipeEditorOutcome.Finish -> finished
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
    data class Editing(val editor: SessionRecipeEditorUiState) : AddRecipeToShoppingSessionUiState
    data object Closed : AddRecipeToShoppingSessionUiState
}

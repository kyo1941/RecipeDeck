package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.ui.recipe.FoundItems
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.usecase.item.SearchItemsResult
import com.example.recipedeck.usecase.item.SearchItemsUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.shopping.AddRecipeToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.AddRecipeToShoppingSessionUseCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

class AddRecipeToShoppingSessionViewModel(
    private val recipeId: RecipeId,
    private val observeRecipe: ObserveRecipeUseCase,
    private val addRecipeToShoppingSession: AddRecipeToShoppingSessionUseCase,
    private val searchItems: SearchItemsUseCase,
) : ViewModel(), SessionRecipeEditorActions {
    private val _uiState = MutableStateFlow<AddRecipeToShoppingSessionUiState>(AddRecipeToShoppingSessionUiState.Loading)
    val uiState: StateFlow<AddRecipeToShoppingSessionUiState> = _uiState.asStateFlow()

    private val editors = _uiState.mapNotNull { (it as? AddRecipeToShoppingSessionUiState.Editing)?.editor }

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch { searchItemsWhenQueried() }
    }

    fun retry() {
        if (_uiState.value != AddRecipeToShoppingSessionUiState.LoadFailed) return
        _uiState.value = AddRecipeToShoppingSessionUiState.Loading
        viewModelScope.launch { load() }
    }

    override fun selectMultiplier(multiplier: Multiplier) = updateForm { it.withMultiplier(multiplier) }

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
        viewModelScope.launch {
            when (val result = addRecipeToShoppingSession(recipeId, saving.form.multiplier, saving.form.toInputs())) {
                is AddRecipeToShoppingSessionResult.Added -> applyOutcome(
                    transform = { it.saved() },
                    finished = AddRecipeToShoppingSessionUiState.Added(result.sessionRecipeId),
                )
                is AddRecipeToShoppingSessionResult.IngredientDisplayNameRequired -> updateEditor { it.saveRejected() }
                AddRecipeToShoppingSessionResult.RecipeNoLongerExists ->
                    if (currentEditor()?.saveStatus == SaveStatus.Saving) _uiState.value = AddRecipeToShoppingSessionUiState.NoLongerExists
                // TODO: Recipe を下書きに戻す手段や Item の削除ができて、これらが起きるようになったら、専用の文言にする。今は保存の失敗として伝える。
                AddRecipeToShoppingSessionResult.RecipeIsDraft, is AddRecipeToShoppingSessionResult.SelectedItemNoLongerExists ->
                    updateEditor { it.saveFailed() }
                is AddRecipeToShoppingSessionResult.Unexpected -> {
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
        val next = when (val result = observeRecipe(recipeId).first()) {
            is ObserveRecipeResult.Found -> AddRecipeToShoppingSessionUiState.Editing(SessionRecipeEditorUiState.startingWith(SessionRecipeForm.of(result)))
            ObserveRecipeResult.RecipeNoLongerExists -> AddRecipeToShoppingSessionUiState.NoLongerExists
            is ObserveRecipeResult.Unexpected -> AddRecipeToShoppingSessionUiState.LoadFailed
                .also { logger.e(result.cause) { "Session に追加する Recipe を読み込めなかった" } }
        }
        if (_uiState.value == AddRecipeToShoppingSessionUiState.Loading) _uiState.value = next
    }

    private suspend fun searchItemsWhenQueried() {
        // 探す名前がなくなったとき（候補を選んだときなど）も前の検索を取り消すため、null も collectLatest に流す。
        editors.map { it.itemQuery }.distinctUntilChanged().collectLatest { query ->
            if (query == null) return@collectLatest
            val items = when (val result = searchItems(query.keyword)) {
                is SearchItemsResult.Found -> result.items
                is SearchItemsResult.Unexpected -> persistentListOf<Item>().also { logger.e(result.cause) { "材料の名前で Item を探せなかった" } }
            }
            updateEditor { it.copy(foundItems = FoundItems(query, items)) }
        }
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
    data class Added(val sessionRecipeId: SessionRecipeId) : AddRecipeToShoppingSessionUiState
}

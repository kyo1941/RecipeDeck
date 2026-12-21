package com.example.recipedeck.ui.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.ui.shopping.UndoableRecipeAddition
import com.example.recipedeck.ui.shopping.UndoableRecipeAdditions
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecipeViewModel(
    recipeId: RecipeId,
    observeRecipe: ObserveRecipeUseCase,
    private val undoAddingRecipes: UndoAddingRecipesToShoppingSessionUseCase,
    undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel() {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val undoTarget = MutableStateFlow<SessionRecipeId?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<RecipeUiState> = retryRequests
        .onStart { emit(Unit) }
        .flatMapLatest { observeRecipe(recipeId) }
        .onEach { if (it is ObserveRecipeResult.Unexpected) logger.e(it.cause) { "Recipe を読み込めなかった" } }
        .combine(undoTarget) { result, target -> result.toUiState(target) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RecipeUiState.Loading)

    init {
        viewModelScope.launch {
            undoableRecipeAdditions.added
                .filterIsInstance<UndoableRecipeAddition.FromRecipe>()
                .filter { it.recipeId == recipeId }
                .collect { undoTarget.value = it.sessionRecipeId }
        }
    }

    fun retry() {
        retryRequests.tryEmit(Unit)
    }

    fun discardUndoTarget() {
        undoTarget.value = null
    }

    fun discardUndoTargetIfStill(target: SessionRecipeId) {
        undoTarget.compareAndSet(target, null)
    }

    fun undoAddition() {
        val sessionRecipeId = undoTarget.getAndUpdate { null } ?: return
        viewModelScope.launch {
            when (val result = undoAddingRecipes(listOf(sessionRecipeId))) {
                UndoAddingRecipesToShoppingSessionResult.Undone,
                UndoAddingRecipesToShoppingSessionResult.NoActiveSession,
                UndoAddingRecipesToShoppingSessionResult.SessionRecipeNoLongerExists,
                -> Unit
                is UndoAddingRecipesToShoppingSessionResult.Unexpected ->
                    logger.e(result.cause) { "Session への Recipe の追加を元に戻せなかった" }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val logger = Logger.withTag("RecipeViewModel")
    }
}

fun interface RecipeViewModelFactory {
    fun create(recipeId: RecipeId): RecipeViewModel
}

sealed interface RecipeUiState {
    data object Loading : RecipeUiState
    data class Shown(
        val name: String,
        val isDraft: Boolean,
        val ingredients: ImmutableList<RecipeIngredientItem>,
        val memo: String?,
        val undoTarget: SessionRecipeId? = null,
    ) : RecipeUiState
    data object NoLongerExists : RecipeUiState
    data object LoadFailed : RecipeUiState
}

data class RecipeIngredientItem(
    val name: String,
    val amount: Amount?,
)

private fun ObserveRecipeResult.toUiState(undoTarget: SessionRecipeId?): RecipeUiState = when (this) {
    is ObserveRecipeResult.Found -> RecipeUiState.Shown(
        name = recipe.name.value,
        isDraft = recipe.status == RecipeStatus.DRAFT,
        ingredients = ingredients.map { RecipeIngredientItem(it.item.displayName.value, it.amount) }.toImmutableList(),
        memo = recipe.memo?.value,
        undoTarget = undoTarget,
    )
    ObserveRecipeResult.RecipeNoLongerExists -> RecipeUiState.NoLongerExists
    is ObserveRecipeResult.Unexpected -> RecipeUiState.LoadFailed
}

package com.example.recipedeck.ui.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.ui.RetryableObservation
import com.example.recipedeck.ui.shopping.UndoableRecipeAddition
import com.example.recipedeck.ui.shopping.UndoableRecipeAdditions
import com.example.recipedeck.usecase.recipe.DeleteRecipeResult
import com.example.recipedeck.usecase.recipe.DeleteRecipeUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RecipeViewModel(
    private val recipeId: RecipeId,
    observeRecipe: ObserveRecipeUseCase,
    private val deleteRecipe: DeleteRecipeUseCase,
    private val leftoverRecipeEditStore: LeftoverRecipeEditStore,
    private val applicationScope: CoroutineScope,
    private val undoAddingRecipes: UndoAddingRecipesToShoppingSessionUseCase,
    undoableRecipeAdditions: UndoableRecipeAdditions,
) : ViewModel() {
    private val recipeObservation = RetryableObservation { observeRecipe(recipeId) }
    private val undoTarget = MutableStateFlow<SessionRecipeId?>(null)
    private val deletionStatus = MutableStateFlow(RecipeDeletionStatus.NOT_REQUESTED)
    private var hasFoundRecipe = false

    val uiState: StateFlow<RecipeUiState> = combine(
        recipeObservation.results
            .onEach { result ->
                when (result) {
                    is ObserveRecipeResult.Found -> hasFoundRecipe = true
                    ObserveRecipeResult.RecipeNoLongerExists -> Unit
                    is ObserveRecipeResult.Unexpected -> logger.e(result.cause) { "Recipe を読み込めなかった" }
                }
            },
        undoTarget,
        deletionStatus,
    ) { result, target, status -> result.toUiState(target, status, hasFoundRecipe) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RecipeUiState.Loading)

    init {
        viewModelScope.launch {
            undoableRecipeAdditions.added
                .filterIsInstance<UndoableRecipeAddition.FromRecipe>()
                .filter { it.recipeId == recipeId }
                .collect { undoTarget.value = it.sessionRecipeId }
        }
    }

    fun retry() = recipeObservation.retry()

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

    fun requestDeletion() {
        deletionStatus.update { if (it == RecipeDeletionStatus.DELETING) it else RecipeDeletionStatus.CONFIRMING }
    }

    fun cancelDeletion() {
        deletionStatus.compareAndSet(RecipeDeletionStatus.CONFIRMING, RecipeDeletionStatus.NOT_REQUESTED)
    }

    fun confirmDeletion() {
        if (!deletionStatus.compareAndSet(RecipeDeletionStatus.CONFIRMING, RecipeDeletionStatus.DELETING)) return
        applicationScope.launch {
            when (val result = deleteRecipe(recipeId)) {
                DeleteRecipeResult.Deleted -> leftoverRecipeEditStore.delete(LeftoverRecipeEditKey.OfRecipe(recipeId))
                is DeleteRecipeResult.Unexpected -> {
                    logger.e(result.cause) { "Recipe を削除できなかった" }
                    deletionStatus.value = RecipeDeletionStatus.FAILED
                }
            }
        }
    }

    fun discardDeletionFailure() {
        deletionStatus.compareAndSet(RecipeDeletionStatus.FAILED, RecipeDeletionStatus.NOT_REQUESTED)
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
        val deletionStatus: RecipeDeletionStatus = RecipeDeletionStatus.NOT_REQUESTED,
    ) : RecipeUiState
    data object NoLongerExists : RecipeUiState
    data object LoadFailed : RecipeUiState
    data object Closed : RecipeUiState
}

enum class RecipeDeletionStatus { NOT_REQUESTED, CONFIRMING, DELETING, FAILED }

data class RecipeIngredientItem(
    val name: String,
    val amount: Amount?,
)

private fun ObserveRecipeResult.toUiState(undoTarget: SessionRecipeId?, deletionStatus: RecipeDeletionStatus, hasFoundRecipe: Boolean): RecipeUiState = when (this) {
    is ObserveRecipeResult.Found -> RecipeUiState.Shown(
        name = recipe.name.value,
        isDraft = recipe.status == RecipeStatus.DRAFT,
        ingredients = ingredients.map { RecipeIngredientItem(it.item.displayName.value, it.amount) }.toImmutableList(),
        memo = recipe.memo?.value,
        undoTarget = undoTarget,
        deletionStatus = deletionStatus,
    )
    ObserveRecipeResult.RecipeNoLongerExists -> if (hasFoundRecipe) RecipeUiState.Closed else RecipeUiState.NoLongerExists
    is ObserveRecipeResult.Unexpected -> RecipeUiState.LoadFailed
}

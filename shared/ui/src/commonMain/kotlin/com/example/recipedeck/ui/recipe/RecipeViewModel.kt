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
import com.example.recipedeck.ui.shopping.ShoppingSessionAdditions
import com.example.recipedeck.usecase.shopping.UndoAddingRecipeToShoppingSessionUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecipeViewModel(
    recipeId: RecipeId,
    observeRecipe: ObserveRecipeUseCase,
    private val undoAddingRecipe: UndoAddingRecipeToShoppingSessionUseCase,
    shoppingSessionAdditions: ShoppingSessionAdditions,
) : ViewModel() {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val addedToShoppingList = MutableStateFlow<SessionRecipeId?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<RecipeUiState> = retryRequests
        .onStart { emit(Unit) }
        .flatMapLatest { observeRecipe(recipeId) }
        .onEach { if (it is ObserveRecipeResult.Unexpected) logger.e(it.cause) { "Recipe を読み込めなかった" } }
        .combine(addedToShoppingList) { result, added -> result.toUiState(added) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RecipeUiState.Loading)

    init {
        viewModelScope.launch {
            shoppingSessionAdditions.added
                .filter { it.recipeId == recipeId }
                .collect { addedToShoppingList.value = it.sessionRecipeId }
        }
    }

    fun retry() {
        retryRequests.tryEmit(Unit)
    }

    fun dismissAddedToShoppingList() {
        addedToShoppingList.value = null
    }

    fun undoAddingToShoppingList() {
        val sessionRecipeId = addedToShoppingList.value ?: return
        addedToShoppingList.value = null
        viewModelScope.launch { undoAddingRecipe(sessionRecipeId) }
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
        val addedToShoppingList: SessionRecipeId? = null,
    ) : RecipeUiState
    data object NoLongerExists : RecipeUiState
    data object LoadFailed : RecipeUiState
}

data class RecipeIngredientItem(
    val name: String,
    val amount: Amount?,
)

private fun ObserveRecipeResult.toUiState(addedToShoppingList: SessionRecipeId?): RecipeUiState = when (this) {
    is ObserveRecipeResult.Found -> RecipeUiState.Shown(
        name = recipe.name.value,
        isDraft = recipe.status == RecipeStatus.DRAFT,
        ingredients = ingredients.map { RecipeIngredientItem(it.item.displayName.value, it.amount) }.toImmutableList(),
        memo = recipe.memo?.value,
        addedToShoppingList = addedToShoppingList,
    )
    ObserveRecipeResult.RecipeNoLongerExists -> RecipeUiState.NoLongerExists
    is ObserveRecipeResult.Unexpected -> RecipeUiState.LoadFailed
}

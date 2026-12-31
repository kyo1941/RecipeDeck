package com.example.recipedeck.ui.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.ui.RetryableObservation
import com.example.recipedeck.usecase.recipe.ObserveRecipeListResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeListUseCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecipeListViewModel(
    observeRecipeList: ObserveRecipeListUseCase,
    private val leftoverEdits: LeftoverRecipeEditStore,
) : ViewModel() {
    private val recipeListObservation = RetryableObservation { observeRecipeList() }

    val uiState: StateFlow<RecipeListUiState> = recipeListObservation.results
        .onEach { if (it is ObserveRecipeListResult.Unexpected) logger.e(it.cause) { "Recipe の一覧を読み込めなかった" } }
        .map { it.toUiState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RecipeListUiState.Loading)

    val hasLeftoverNewRecipe: StateFlow<Boolean> = leftoverEdits.leftoverEdit(LeftoverRecipeEditKey.NewRecipe)
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    fun discardLeftoverNewRecipe() {
        viewModelScope.launch { leftoverEdits.delete(LeftoverRecipeEditKey.NewRecipe) }
    }

    fun retry() = recipeListObservation.retry()

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        val logger = Logger.withTag("RecipeListViewModel")
    }
}

sealed interface RecipeListUiState {
    data object Loading : RecipeListUiState
    data object NoRecipes : RecipeListUiState
    data class Shown(val items: ImmutableList<RecipeListItem>) : RecipeListUiState
    data object LoadFailed : RecipeListUiState
}

data class RecipeListItem(
    val id: RecipeId,
    val name: String,
    val isDraft: Boolean,
    val ingredientCount: Int,
)

private fun ObserveRecipeListResult.toUiState(): RecipeListUiState = when (this) {
    is ObserveRecipeListResult.Listed -> if (recipes.isEmpty()) {
        RecipeListUiState.NoRecipes
    } else {
        RecipeListUiState.Shown(
            recipes
                .sortedWith(compareByDescending<Recipe> { it.createdAt }.thenBy { it.id.value })
                .map {
                    RecipeListItem(
                        id = it.id,
                        name = it.name.value,
                        isDraft = it.status == RecipeStatus.DRAFT,
                        ingredientCount = it.ingredients.size,
                    )
                }
                .toImmutableList(),
        )
    }
    is ObserveRecipeListResult.Unexpected -> RecipeListUiState.LoadFailed
}

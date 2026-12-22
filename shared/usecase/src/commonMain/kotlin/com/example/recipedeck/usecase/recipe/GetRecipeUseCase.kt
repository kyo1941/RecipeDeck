package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import kotlinx.collections.immutable.ImmutableList

fun interface GetRecipeUseCase {
    suspend operator fun invoke(recipeId: RecipeId): GetRecipeResult
}

fun GetRecipeUseCase(
    recipeRepository: RecipeRepository,
    itemRepository: ItemRepository,
): GetRecipeUseCase = object : GetRecipeUseCase {
    override suspend fun invoke(recipeId: RecipeId): GetRecipeResult {
        val recipe = when (val found = recipeRepository.findById(recipeId)) {
            is Outcome.Success -> found.value ?: return GetRecipeResult.RecipeNoLongerExists
            is Outcome.Failure -> return found.error.toGetRecipeResult()
        }
        val items = when (val found = itemRepository.findByIds(recipe.ingredients.map { it.itemId }.toSet())) {
            is Outcome.Success -> found.value
            is Outcome.Failure -> return found.error.toGetRecipeResult()
        }
        return when (val ingredients = recipe.ingredientsWithItems(items)) {
            is Outcome.Success -> GetRecipeResult.Found(recipe, ingredients.value)
            is Outcome.Failure -> GetRecipeResult.Unexpected(ingredients.error)
        }
    }

    private fun RecipeRepositoryFailure.toGetRecipeResult(): GetRecipeResult = when (this) {
        is RecipeRepositoryFailure.Unexpected -> GetRecipeResult.Unexpected(cause)
    }

    private fun ItemRepositoryFailure.toGetRecipeResult(): GetRecipeResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> GetRecipeResult.Unexpected(cause)
    }
}

sealed interface GetRecipeResult {
    data class Found(val recipe: Recipe, val ingredients: ImmutableList<RecipeIngredientWithItem>) : GetRecipeResult
    data object RecipeNoLongerExists : GetRecipeResult
    data class Unexpected(val cause: Throwable) : GetRecipeResult
}

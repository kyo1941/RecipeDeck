package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import kotlinx.collections.immutable.ImmutableSet

fun interface GetRecipeListUseCase {
    suspend operator fun invoke(): GetRecipeListResult
}

fun GetRecipeListUseCase(
    recipeRepository: RecipeRepository,
): GetRecipeListUseCase = object : GetRecipeListUseCase {
    override suspend fun invoke(): GetRecipeListResult =
        when (val found = recipeRepository.findAll()) {
            is Outcome.Success -> GetRecipeListResult.Listed(found.value)
            is Outcome.Failure -> found.error.toGetRecipeListResult()
        }

    private fun RecipeRepositoryFailure.toGetRecipeListResult(): GetRecipeListResult = when (this) {
        is RecipeRepositoryFailure.Unexpected -> GetRecipeListResult.Unexpected(cause)
    }
}

sealed interface GetRecipeListResult {
    data class Listed(val recipes: ImmutableSet<Recipe>) : GetRecipeListResult
    data class Unexpected(val cause: Throwable) : GetRecipeListResult
}

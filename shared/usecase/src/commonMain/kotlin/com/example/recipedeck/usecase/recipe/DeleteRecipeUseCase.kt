package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure

fun interface DeleteRecipeUseCase {
    suspend operator fun invoke(recipeId: RecipeId): DeleteRecipeResult
}

fun DeleteRecipeUseCase(recipeRepository: RecipeRepository): DeleteRecipeUseCase = object : DeleteRecipeUseCase {
    override suspend fun invoke(recipeId: RecipeId): DeleteRecipeResult =
        when (val deleted = recipeRepository.delete(recipeId)) {
            is Outcome.Success -> DeleteRecipeResult.Deleted
            is Outcome.Failure -> deleted.error.toDeleteRecipeResult()
        }

    private fun RecipeRepositoryFailure.toDeleteRecipeResult(): DeleteRecipeResult = when (this) {
        is RecipeRepositoryFailure.Unexpected -> DeleteRecipeResult.Unexpected(cause)
    }
}

sealed interface DeleteRecipeResult {
    data object Deleted : DeleteRecipeResult
    data class Unexpected(val cause: Throwable) : DeleteRecipeResult
}

package com.example.recipedeck.ui.recipe

import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.usecase.recipe.DeleteRecipeResult
import com.example.recipedeck.usecase.recipe.DeleteRecipeUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async

class RecipeDeleter(
    private val deleteRecipe: DeleteRecipeUseCase,
    private val leftoverRecipeEditStore: LeftoverRecipeEditStore,
    private val applicationScope: CoroutineScope,
) {
    suspend fun delete(recipeId: RecipeId): DeleteRecipeResult = applicationScope.async {
        val result = deleteRecipe(recipeId)
        when (result) {
            DeleteRecipeResult.Deleted -> leftoverRecipeEditStore.delete(LeftoverRecipeEditKey.OfRecipe(recipeId))
            is DeleteRecipeResult.Unexpected -> Unit
        }
        result
    }.await()
}

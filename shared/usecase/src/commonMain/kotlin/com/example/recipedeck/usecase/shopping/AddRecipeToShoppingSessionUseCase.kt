package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import kotlinx.collections.immutable.ImmutableList

fun interface AddRecipeToShoppingSessionUseCase {
    suspend operator fun invoke(
        recipeId: RecipeId,
        multiplier: Multiplier,
        ingredients: List<SessionIngredientInput>,
    ): AddRecipeToShoppingSessionResult
}

// TODO: 呼び出し側を AddRecipesToShoppingSessionUseCase に付け替えたら消す。
fun AddRecipeToShoppingSessionUseCase(addRecipes: AddRecipesToShoppingSessionUseCase): AddRecipeToShoppingSessionUseCase =
    AddRecipeToShoppingSessionUseCase { recipeId, multiplier, ingredients ->
        when (val result = addRecipes(listOf(RecipeAdditionInput(recipeId, multiplier, ingredients)))) {
            is AddRecipesToShoppingSessionResult.Added ->
                AddRecipeToShoppingSessionResult.Added(result.sessionRecipeIds.single(), result.matchedExistingItems)
            is AddRecipesToShoppingSessionResult.RecipeIsDraft -> AddRecipeToShoppingSessionResult.RecipeIsDraft
            is AddRecipesToShoppingSessionResult.RecipeNoLongerExists -> AddRecipeToShoppingSessionResult.RecipeNoLongerExists
            is AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists ->
                AddRecipeToShoppingSessionResult.SelectedItemNoLongerExists(result.ingredientIndexes)
            is AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired ->
                AddRecipeToShoppingSessionResult.IngredientDisplayNameRequired(result.ingredientIndexes)
            is AddRecipesToShoppingSessionResult.Unexpected -> AddRecipeToShoppingSessionResult.Unexpected(result.cause)
        }
    }

sealed interface AddRecipeToShoppingSessionResult {
    data class Added(val sessionRecipeId: SessionRecipeId, val matchedExistingItems: ImmutableList<Item>) : AddRecipeToShoppingSessionResult
    data object RecipeIsDraft : AddRecipeToShoppingSessionResult
    data object RecipeNoLongerExists : AddRecipeToShoppingSessionResult
    data class SelectedItemNoLongerExists(val ingredientIndexes: ImmutableList<Int>) : AddRecipeToShoppingSessionResult
    data class IngredientDisplayNameRequired(val ingredientIndexes: ImmutableList<Int>) : AddRecipeToShoppingSessionResult
    data class Unexpected(val cause: Throwable) : AddRecipeToShoppingSessionResult
}

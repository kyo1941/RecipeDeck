package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.shopping.ShoppingListItem
import kotlinx.collections.immutable.ImmutableList

fun interface GetShoppingListAfterAddingRecipesUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): GetShoppingListAfterAddingRecipesResult
}

fun GetShoppingListAfterAddingRecipesUseCase(
    getShoppingSessionWithAddedRecipes: GetShoppingSessionWithAddedRecipesUseCase,
): GetShoppingListAfterAddingRecipesUseCase = object : GetShoppingListAfterAddingRecipesUseCase {
    override suspend fun invoke(additions: List<RecipeAdditionInput>): GetShoppingListAfterAddingRecipesResult =
        when (val result = getShoppingSessionWithAddedRecipes(additions)) {
            is GetShoppingSessionWithAddedRecipesResult.Addable -> GetShoppingListAfterAddingRecipesResult.Listed(
                itemsAfterAdding = result.session.toShoppingList(purchasedSourceIds = emptySet()),
                itemsOfAddedRecipes = result.session.toShoppingListOfRecipes(result.sessionRecipeIds.toSet(), purchasedSourceIds = emptySet()),
            )
            is GetShoppingSessionWithAddedRecipesResult.RecipeIsDraft -> GetShoppingListAfterAddingRecipesResult.RecipeIsDraft(result.additionIndex)
            is GetShoppingSessionWithAddedRecipesResult.RecipeNoLongerExists ->
                GetShoppingListAfterAddingRecipesResult.RecipeNoLongerExists(result.additionIndex)
            is GetShoppingSessionWithAddedRecipesResult.SelectedItemNoLongerExists ->
                GetShoppingListAfterAddingRecipesResult.SelectedItemNoLongerExists(result.additionIndex)
            is GetShoppingSessionWithAddedRecipesResult.IngredientDisplayNameRequired ->
                GetShoppingListAfterAddingRecipesResult.IngredientDisplayNameRequired(result.additionIndex)
            is GetShoppingSessionWithAddedRecipesResult.Unexpected -> GetShoppingListAfterAddingRecipesResult.Unexpected(result.cause)
        }
}

sealed interface GetShoppingListAfterAddingRecipesResult {
    data class Listed(
        val itemsAfterAdding: ImmutableList<ShoppingListItem>,
        val itemsOfAddedRecipes: ImmutableList<ShoppingListItem>,
    ) : GetShoppingListAfterAddingRecipesResult
    data class RecipeIsDraft(val additionIndex: Int) : GetShoppingListAfterAddingRecipesResult
    data class RecipeNoLongerExists(val additionIndex: Int) : GetShoppingListAfterAddingRecipesResult
    data class SelectedItemNoLongerExists(val additionIndex: Int) : GetShoppingListAfterAddingRecipesResult
    data class IngredientDisplayNameRequired(val additionIndex: Int) : GetShoppingListAfterAddingRecipesResult
    data class Unexpected(val cause: Throwable) : GetShoppingListAfterAddingRecipesResult
}

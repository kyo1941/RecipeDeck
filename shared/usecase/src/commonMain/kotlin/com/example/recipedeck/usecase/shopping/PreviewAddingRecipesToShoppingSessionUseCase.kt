package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.shopping.ShoppingListItem
import com.example.recipedeck.domain.shopping.ShoppingSession
import kotlinx.collections.immutable.ImmutableList
import kotlin.time.Clock

fun interface PreviewAddingRecipesToShoppingSessionUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): PreviewAddingRecipesToShoppingSessionResult
}

fun PreviewAddingRecipesToShoppingSessionUseCase(
    getShoppingSessionWithAddedRecipes: GetShoppingSessionWithAddedRecipesUseCase,
    clock: Clock,
): PreviewAddingRecipesToShoppingSessionUseCase = PreviewAddingRecipesToShoppingSessionUseCase { additions ->
    when (val result = getShoppingSessionWithAddedRecipes(additions)) {
        is GetShoppingSessionWithAddedRecipesResult.Found -> PreviewAddingRecipesToShoppingSessionResult.Previewed(
            addedItems = result.additions.addedTo(ShoppingSession.create(clock.now())).first.toShoppingList(purchasedSourceIds = emptySet()),
            resultingItems = result.session.toShoppingList(purchasedSourceIds = emptySet()),
        )
        is GetShoppingSessionWithAddedRecipesResult.RecipeIsDraft -> PreviewAddingRecipesToShoppingSessionResult.RecipeIsDraft(result.additionIndex)
        is GetShoppingSessionWithAddedRecipesResult.RecipeNoLongerExists ->
            PreviewAddingRecipesToShoppingSessionResult.RecipeNoLongerExists(result.additionIndex)
        is GetShoppingSessionWithAddedRecipesResult.SelectedItemNoLongerExists ->
            PreviewAddingRecipesToShoppingSessionResult.SelectedItemNoLongerExists(result.additionIndex)
        is GetShoppingSessionWithAddedRecipesResult.IngredientDisplayNameRequired ->
            PreviewAddingRecipesToShoppingSessionResult.IngredientDisplayNameRequired(result.additionIndex)
        is GetShoppingSessionWithAddedRecipesResult.Unexpected -> PreviewAddingRecipesToShoppingSessionResult.Unexpected(result.cause)
    }
}

sealed interface PreviewAddingRecipesToShoppingSessionResult {
    data class Previewed(
        val addedItems: ImmutableList<ShoppingListItem>,
        val resultingItems: ImmutableList<ShoppingListItem>,
    ) : PreviewAddingRecipesToShoppingSessionResult
    data class RecipeIsDraft(val additionIndex: Int) : PreviewAddingRecipesToShoppingSessionResult
    data class RecipeNoLongerExists(val additionIndex: Int) : PreviewAddingRecipesToShoppingSessionResult
    data class SelectedItemNoLongerExists(val additionIndex: Int) : PreviewAddingRecipesToShoppingSessionResult
    data class IngredientDisplayNameRequired(val additionIndex: Int) : PreviewAddingRecipesToShoppingSessionResult
    data class Unexpected(val cause: Throwable) : PreviewAddingRecipesToShoppingSessionResult
}

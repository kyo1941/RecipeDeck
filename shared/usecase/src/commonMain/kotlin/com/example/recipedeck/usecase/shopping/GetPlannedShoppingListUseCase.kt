package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.shopping.ShoppingListItem
import kotlinx.collections.immutable.ImmutableList

fun interface GetPlannedShoppingListUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): GetPlannedShoppingListResult
}

fun GetPlannedShoppingListUseCase(
    planAddingRecipesToShoppingSession: PlanAddingRecipesToShoppingSessionUseCase,
): GetPlannedShoppingListUseCase = object : GetPlannedShoppingListUseCase {
    override suspend fun invoke(additions: List<RecipeAdditionInput>): GetPlannedShoppingListResult =
        when (val result = planAddingRecipesToShoppingSession(additions)) {
            is PlanAddingRecipesToShoppingSessionResult.Planned -> GetPlannedShoppingListResult.Listed(
                items = result.session.toShoppingList(purchasedSourceIds = emptySet()),
                itemsOfAddedRecipes = result.session.toShoppingListOfRecipes(result.sessionRecipeIds.toSet(), purchasedSourceIds = emptySet()),
            )
            is PlanAddingRecipesToShoppingSessionResult.RecipeIsDraft -> GetPlannedShoppingListResult.RecipeIsDraft(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.RecipeNoLongerExists ->
                GetPlannedShoppingListResult.RecipeNoLongerExists(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.SelectedItemNoLongerExists ->
                GetPlannedShoppingListResult.SelectedItemNoLongerExists(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.IngredientDisplayNameRequired ->
                GetPlannedShoppingListResult.IngredientDisplayNameRequired(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.Unexpected -> GetPlannedShoppingListResult.Unexpected(result.cause)
        }
}

sealed interface GetPlannedShoppingListResult {
    data class Listed(
        val items: ImmutableList<ShoppingListItem>,
        val itemsOfAddedRecipes: ImmutableList<ShoppingListItem>,
    ) : GetPlannedShoppingListResult
    data class RecipeIsDraft(val additionIndex: Int) : GetPlannedShoppingListResult
    data class RecipeNoLongerExists(val additionIndex: Int) : GetPlannedShoppingListResult
    data class SelectedItemNoLongerExists(val additionIndex: Int) : GetPlannedShoppingListResult
    data class IngredientDisplayNameRequired(val additionIndex: Int) : GetPlannedShoppingListResult
    data class Unexpected(val cause: Throwable) : GetPlannedShoppingListResult
}

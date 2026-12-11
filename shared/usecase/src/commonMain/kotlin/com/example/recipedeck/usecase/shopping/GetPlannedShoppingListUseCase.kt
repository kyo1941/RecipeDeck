package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.shopping.PurchaseRecordRepository
import com.example.recipedeck.domain.shopping.PurchaseRecordRepositoryFailure
import com.example.recipedeck.domain.shopping.ShoppingListItem
import kotlinx.collections.immutable.ImmutableList

fun interface GetPlannedShoppingListUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): GetPlannedShoppingListResult
}

fun GetPlannedShoppingListUseCase(
    planAddingRecipesToShoppingSession: PlanAddingRecipesToShoppingSessionUseCase,
    purchaseRecordRepository: PurchaseRecordRepository,
): GetPlannedShoppingListUseCase = object : GetPlannedShoppingListUseCase {
    override suspend fun invoke(additions: List<RecipeAdditionInput>): GetPlannedShoppingListResult {
        val planned = when (val result = planAddingRecipesToShoppingSession(additions)) {
            is PlanAddingRecipesToShoppingSessionResult.Planned -> result
            is PlanAddingRecipesToShoppingSessionResult.RecipeIsDraft -> return GetPlannedShoppingListResult.RecipeIsDraft(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.RecipeNoLongerExists ->
                return GetPlannedShoppingListResult.RecipeNoLongerExists(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.SelectedItemNoLongerExists ->
                return GetPlannedShoppingListResult.SelectedItemNoLongerExists(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.IngredientDisplayNameRequired ->
                return GetPlannedShoppingListResult.IngredientDisplayNameRequired(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.Unexpected -> return GetPlannedShoppingListResult.Unexpected(result.cause)
        }
        val purchasedSourceIds = when (val found = purchaseRecordRepository.findPurchasedSourceIds(planned.session.id)) {
            is Outcome.Success -> found.value
            is Outcome.Failure -> return found.error.toGetPlannedShoppingListResult()
        }
        return GetPlannedShoppingListResult.Listed(
            items = planned.session.toShoppingList(purchasedSourceIds),
            itemsOfAddedRecipes = planned.session.toShoppingListOfRecipes(planned.sessionRecipeIds.toSet(), purchasedSourceIds),
        )
    }

    private fun PurchaseRecordRepositoryFailure.toGetPlannedShoppingListResult(): GetPlannedShoppingListResult = when (this) {
        is PurchaseRecordRepositoryFailure.Unexpected -> GetPlannedShoppingListResult.Unexpected(cause)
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

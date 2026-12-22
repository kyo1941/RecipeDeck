package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

fun interface AddRecipesToShoppingSessionUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): AddRecipesToShoppingSessionResult
}

fun AddRecipesToShoppingSessionUseCase(
    planAddingRecipesToShoppingSession: PlanAddingRecipesToShoppingSessionUseCase,
    shoppingSessionRepository: ShoppingSessionRepository,
): AddRecipesToShoppingSessionUseCase = object : AddRecipesToShoppingSessionUseCase {
    override suspend fun invoke(additions: List<RecipeAdditionInput>): AddRecipesToShoppingSessionResult {
        val planned = when (val result = planAddingRecipesToShoppingSession(additions)) {
            is PlanAddingRecipesToShoppingSessionResult.Planned -> result
            PlanAddingRecipesToShoppingSessionResult.NoRecipesToAdd ->
                return AddRecipesToShoppingSessionResult.Added(persistentListOf(), persistentListOf())
            is PlanAddingRecipesToShoppingSessionResult.RecipeIsDraft -> return AddRecipesToShoppingSessionResult.RecipeIsDraft(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.RecipeNoLongerExists ->
                return AddRecipesToShoppingSessionResult.RecipeNoLongerExists(result.additionIndex)
            is PlanAddingRecipesToShoppingSessionResult.SelectedItemNoLongerExists ->
                return AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists(result.additionIndex, result.ingredientIndexes)
            is PlanAddingRecipesToShoppingSessionResult.IngredientDisplayNameRequired ->
                return AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired(result.additionIndex, result.ingredientIndexes)
            is PlanAddingRecipesToShoppingSessionResult.Unexpected -> return AddRecipesToShoppingSessionResult.Unexpected(result.cause)
        }
        return when (val saved = shoppingSessionRepository.save(planned.session)) {
            is Outcome.Success -> AddRecipesToShoppingSessionResult.Added(planned.sessionRecipeIds, planned.matchedExistingItems)
            is Outcome.Failure -> saved.error.toAddRecipesToShoppingSessionResult()
        }
    }

    private fun ShoppingSessionRepositoryFailure.toAddRecipesToShoppingSessionResult(): AddRecipesToShoppingSessionResult = when (this) {
        is ShoppingSessionRepositoryFailure.Unexpected -> AddRecipesToShoppingSessionResult.Unexpected(cause)
    }
}
sealed interface AddRecipesToShoppingSessionResult {
    data class Added(
        val sessionRecipeIds: ImmutableList<SessionRecipeId>,
        val matchedExistingItems: ImmutableList<Item>,
    ) : AddRecipesToShoppingSessionResult
    data class RecipeIsDraft(val additionIndex: Int) : AddRecipesToShoppingSessionResult
    data class RecipeNoLongerExists(val additionIndex: Int) : AddRecipesToShoppingSessionResult
    data class SelectedItemNoLongerExists(val additionIndex: Int, val ingredientIndexes: ImmutableList<Int>) : AddRecipesToShoppingSessionResult
    data class IngredientDisplayNameRequired(val additionIndex: Int, val ingredientIndexes: ImmutableList<Int>) : AddRecipesToShoppingSessionResult
    data class Unexpected(val cause: Throwable) : AddRecipesToShoppingSessionResult
}

package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.AddedRecipeIngredient
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingSession
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.ingredient.selectedItemIds
import com.example.recipedeck.usecase.ingredient.typedDisplayNames
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.time.Clock

fun interface AddRecipesToShoppingSessionUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): AddRecipesToShoppingSessionResult
}

fun AddRecipesToShoppingSessionUseCase(
    recipeRepository: RecipeRepository,
    itemRepository: ItemRepository,
    shoppingSessionRepository: ShoppingSessionRepository,
    clock: Clock,
): AddRecipesToShoppingSessionUseCase = object : AddRecipesToShoppingSessionUseCase {
    override suspend fun invoke(additions: List<RecipeAdditionInput>): AddRecipesToShoppingSessionResult {
        if (additions.isEmpty()) return AddRecipesToShoppingSessionResult.Added(persistentListOf(), persistentListOf())

        for ((additionIndex, addition) in additions.withIndex()) {
            val invalidIndexes = addition.ingredients.indices.filter { addition.ingredients[it].ingredient.isInvalid }
            if (invalidIndexes.isNotEmpty()) {
                return AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired(additionIndex, invalidIndexes.toImmutableList())
            }
        }

        val recipes = additions.mapIndexed { additionIndex, addition ->
            val recipe = when (val found = recipeRepository.findById(addition.recipeId)) {
                is Outcome.Success -> found.value ?: return AddRecipesToShoppingSessionResult.RecipeNoLongerExists(additionIndex)
                is Outcome.Failure -> return found.error.toAddRecipesToShoppingSessionResult()
            }
            if (recipe.status == RecipeStatus.DRAFT) return AddRecipesToShoppingSessionResult.RecipeIsDraft(additionIndex)
            recipe
        }

        val ingredientInputs = additions.flatMap { addition -> addition.ingredients.map { it.ingredient } }
        val existingItemsById = when (val found = itemRepository.findByIds(ingredientInputs.selectedItemIds())) {
            is Outcome.Success -> found.value.associateBy { it.id }
            is Outcome.Failure -> return found.error.toAddRecipesToShoppingSessionResult()
        }
        val existingItemsByDisplayName = when (val found = itemRepository.findByDisplayNames(ingredientInputs.typedDisplayNames())) {
            is Outcome.Success -> found.value.associateBy { it.displayName }
            is Outcome.Failure -> return found.error.toAddRecipesToShoppingSessionResult()
        }

        val matchedExistingItems = mutableSetOf<Item>()
        val addedIngredients = mutableListOf<List<AddedRecipeIngredient>>()
        for ((additionIndex, addition) in additions.withIndex()) {
            val linked = linkIngredientsToItems(addition.ingredients, existingItemsById, existingItemsByDisplayName)
            if (linked.missingSelectedIndexes.isNotEmpty()) {
                return AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists(additionIndex, linked.missingSelectedIndexes.toImmutableList())
            }
            addedIngredients += linked.ingredients
            matchedExistingItems += linked.matchedExistingItems
        }

        val session = when (val found = shoppingSessionRepository.findActive()) {
            is Outcome.Success -> found.value ?: ShoppingSession.create(clock.now())
            is Outcome.Failure -> return found.error.toAddRecipesToShoppingSessionResult()
        }
        val sessionRecipeIds = mutableListOf<SessionRecipeId>()
        val updatedSession = additions.indices.fold(session) { current, index ->
            val recipe = recipes[index]
            val (added, sessionRecipeId) = current.withAddedRecipe(recipe.id, recipe.name, additions[index].multiplier, addedIngredients[index])
            sessionRecipeIds += sessionRecipeId
            added
        }
        return when (val saved = shoppingSessionRepository.save(updatedSession)) {
            is Outcome.Success -> AddRecipesToShoppingSessionResult.Added(sessionRecipeIds.toImmutableList(), matchedExistingItems.toImmutableList())
            is Outcome.Failure -> saved.error.toAddRecipesToShoppingSessionResult()
        }
    }

    private fun RecipeRepositoryFailure.toAddRecipesToShoppingSessionResult(): AddRecipesToShoppingSessionResult = when (this) {
        is RecipeRepositoryFailure.Unexpected -> AddRecipesToShoppingSessionResult.Unexpected(cause)
    }

    private fun ItemRepositoryFailure.toAddRecipesToShoppingSessionResult(): AddRecipesToShoppingSessionResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> AddRecipesToShoppingSessionResult.Unexpected(cause)
    }

    private fun ShoppingSessionRepositoryFailure.toAddRecipesToShoppingSessionResult(): AddRecipesToShoppingSessionResult = when (this) {
        is ShoppingSessionRepositoryFailure.Unexpected -> AddRecipesToShoppingSessionResult.Unexpected(cause)
    }
}

private data class IngredientsLinkedToItems(
    val ingredients: List<AddedRecipeIngredient>,
    val missingSelectedIndexes: List<Int>,
    val matchedExistingItems: Set<Item>,
)

private fun linkIngredientsToItems(
    ingredients: List<SessionIngredientInput>,
    existingItemsById: Map<ItemId, Item>,
    existingItemsByDisplayName: Map<NotBlankString, Item>,
): IngredientsLinkedToItems {
    val missingSelectedIndexes = mutableListOf<Int>()
    val matchedExistingItems = mutableSetOf<Item>()
    val addedIngredients = ingredients.mapIndexedNotNull { index, input ->
        val (displayName, itemId) = when (val inputItem = input.ingredient.item) {
            is ItemInput.Selected -> {
                val selectedItem = existingItemsById[inputItem.itemId]
                if (selectedItem == null) {
                    missingSelectedIndexes += index
                    return@mapIndexedNotNull null
                }
                selectedItem.displayName to selectedItem.id
            }
            is ItemInput.Typed -> {
                val displayName = NotBlankString.of(inputItem.text) ?: return@mapIndexedNotNull null
                val existingItem = existingItemsByDisplayName[displayName]?.also { matchedExistingItems += it }
                displayName to existingItem?.id
            }
        }
        AddedRecipeIngredient(displayName, itemId, input.ingredient.amount, input.isExcluded)
    }
    return IngredientsLinkedToItems(addedIngredients, missingSelectedIndexes, matchedExistingItems)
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

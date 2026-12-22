package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.domain.recipe.Recipe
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
import kotlinx.collections.immutable.toImmutableList
import kotlin.time.Clock

fun interface PlanAddingRecipesToShoppingSessionUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): PlanAddingRecipesToShoppingSessionResult
}

fun PlanAddingRecipesToShoppingSessionUseCase(
    recipeRepository: RecipeRepository,
    itemRepository: ItemRepository,
    shoppingSessionRepository: ShoppingSessionRepository,
    clock: Clock,
): PlanAddingRecipesToShoppingSessionUseCase = object : PlanAddingRecipesToShoppingSessionUseCase {
    override suspend fun invoke(additions: List<RecipeAdditionInput>): PlanAddingRecipesToShoppingSessionResult {
        if (additions.isEmpty()) return PlanAddingRecipesToShoppingSessionResult.NoRecipesToAdd

        for ((additionIndex, addition) in additions.withIndex()) {
            val displayNameRequiredIndexes = addition.ingredients.indices.filter { addition.ingredients[it].ingredient.requiresDisplayName }
            if (displayNameRequiredIndexes.isNotEmpty()) {
                return PlanAddingRecipesToShoppingSessionResult.IngredientDisplayNameRequired(additionIndex, displayNameRequiredIndexes.toImmutableList())
            }
        }

        val recipes = additions.mapIndexed { additionIndex, addition ->
            val recipe = when (val found = recipeRepository.findById(addition.recipeId)) {
                is Outcome.Success -> found.value ?: return PlanAddingRecipesToShoppingSessionResult.RecipeNoLongerExists(additionIndex)
                is Outcome.Failure -> return found.error.toPlanAddingRecipesToShoppingSessionResult()
            }
            if (recipe.status == RecipeStatus.DRAFT) return PlanAddingRecipesToShoppingSessionResult.RecipeIsDraft(additionIndex)
            recipe
        }

        val ingredientInputs = additions.flatMap { addition -> addition.ingredients.map { it.ingredient } }
        val existingItemsById = when (val found = itemRepository.findByIds(ingredientInputs.selectedItemIds())) {
            is Outcome.Success -> found.value.associateBy { it.id }
            is Outcome.Failure -> return found.error.toPlanAddingRecipesToShoppingSessionResult()
        }
        val existingItemsByDisplayName = when (val found = itemRepository.findByDisplayNames(ingredientInputs.typedDisplayNames())) {
            is Outcome.Success -> found.value.associateBy { it.displayName }
            is Outcome.Failure -> return found.error.toPlanAddingRecipesToShoppingSessionResult()
        }

        val matchedExistingItems = mutableSetOf<Item>()
        val recipeAdditions = mutableListOf<RecipeAddition>()
        for ((additionIndex, addition) in additions.withIndex()) {
            val linked = linkIngredientsToItems(addition.ingredients, existingItemsById, existingItemsByDisplayName)
            if (linked.missingSelectedIndexes.isNotEmpty()) {
                return PlanAddingRecipesToShoppingSessionResult.SelectedItemNoLongerExists(additionIndex, linked.missingSelectedIndexes.toImmutableList())
            }
            recipeAdditions += RecipeAddition(recipes[additionIndex], addition.multiplier, linked.ingredients.toImmutableList())
            matchedExistingItems += linked.matchedExistingItems
        }

        val session = when (val found = shoppingSessionRepository.findActive()) {
            is Outcome.Success -> found.value
            is Outcome.Failure -> return found.error.toPlanAddingRecipesToShoppingSessionResult()
        }
        val firstAdded = recipeAdditions.first().let { first ->
            session?.withAddedRecipe(first.recipe.id, first.recipe.name, first.multiplier, first.ingredients)
                ?: ShoppingSession.createWithRecipe(clock.now(), first.recipe.id, first.recipe.name, first.multiplier, first.ingredients)
        }
        val added = recipeAdditions.drop(1).runningFold(firstAdded) { previous, addition ->
            previous.session.withAddedRecipe(addition.recipe.id, addition.recipe.name, addition.multiplier, addition.ingredients)
        }
        return PlanAddingRecipesToShoppingSessionResult.Planned(
            session = added.last().session,
            sessionRecipeIds = added.map { it.sessionRecipeId }.toImmutableList(),
            matchedExistingItems = matchedExistingItems.toImmutableList(),
        )
    }

    private fun RecipeRepositoryFailure.toPlanAddingRecipesToShoppingSessionResult(): PlanAddingRecipesToShoppingSessionResult = when (this) {
        is RecipeRepositoryFailure.Unexpected -> PlanAddingRecipesToShoppingSessionResult.Unexpected(cause)
    }

    private fun ItemRepositoryFailure.toPlanAddingRecipesToShoppingSessionResult(): PlanAddingRecipesToShoppingSessionResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> PlanAddingRecipesToShoppingSessionResult.Unexpected(cause)
    }

    private fun ShoppingSessionRepositoryFailure.toPlanAddingRecipesToShoppingSessionResult(): PlanAddingRecipesToShoppingSessionResult = when (this) {
        is ShoppingSessionRepositoryFailure.Unexpected -> PlanAddingRecipesToShoppingSessionResult.Unexpected(cause)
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

private data class RecipeAddition(
    val recipe: Recipe,
    val multiplier: Multiplier,
    val ingredients: ImmutableList<AddedRecipeIngredient>,
)

sealed interface PlanAddingRecipesToShoppingSessionResult {
    data class Planned(
        val session: ShoppingSession,
        val sessionRecipeIds: ImmutableList<SessionRecipeId>,
        val matchedExistingItems: ImmutableList<Item>,
    ) : PlanAddingRecipesToShoppingSessionResult
    data object NoRecipesToAdd : PlanAddingRecipesToShoppingSessionResult
    data class RecipeIsDraft(val additionIndex: Int) : PlanAddingRecipesToShoppingSessionResult
    data class RecipeNoLongerExists(val additionIndex: Int) : PlanAddingRecipesToShoppingSessionResult
    data class SelectedItemNoLongerExists(val additionIndex: Int, val ingredientIndexes: ImmutableList<Int>) : PlanAddingRecipesToShoppingSessionResult
    data class IngredientDisplayNameRequired(val additionIndex: Int, val ingredientIndexes: ImmutableList<Int>) : PlanAddingRecipesToShoppingSessionResult
    data class Unexpected(val cause: Throwable) : PlanAddingRecipesToShoppingSessionResult
}

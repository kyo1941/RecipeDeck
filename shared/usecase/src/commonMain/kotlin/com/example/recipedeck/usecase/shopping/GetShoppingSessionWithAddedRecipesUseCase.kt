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

fun interface GetShoppingSessionWithAddedRecipesUseCase {
    suspend operator fun invoke(additions: List<RecipeAdditionInput>): GetShoppingSessionWithAddedRecipesResult
}

fun GetShoppingSessionWithAddedRecipesUseCase(
    recipeRepository: RecipeRepository,
    itemRepository: ItemRepository,
    shoppingSessionRepository: ShoppingSessionRepository,
    clock: Clock,
): GetShoppingSessionWithAddedRecipesUseCase = object : GetShoppingSessionWithAddedRecipesUseCase {
    override suspend fun invoke(additions: List<RecipeAdditionInput>): GetShoppingSessionWithAddedRecipesResult {
        for ((additionIndex, addition) in additions.withIndex()) {
            val invalidIndexes = addition.ingredients.indices.filter { addition.ingredients[it].ingredient.isInvalid }
            if (invalidIndexes.isNotEmpty()) {
                return GetShoppingSessionWithAddedRecipesResult.IngredientDisplayNameRequired(additionIndex, invalidIndexes.toImmutableList())
            }
        }

        val recipes = additions.mapIndexed { additionIndex, addition ->
            val recipe = when (val found = recipeRepository.findById(addition.recipeId)) {
                is Outcome.Success -> found.value ?: return GetShoppingSessionWithAddedRecipesResult.RecipeNoLongerExists(additionIndex)
                is Outcome.Failure -> return found.error.toGetShoppingSessionWithAddedRecipesResult()
            }
            if (recipe.status == RecipeStatus.DRAFT) return GetShoppingSessionWithAddedRecipesResult.RecipeIsDraft(additionIndex)
            recipe
        }

        val ingredientInputs = additions.flatMap { addition -> addition.ingredients.map { it.ingredient } }
        val existingItemsById = when (val found = itemRepository.findByIds(ingredientInputs.selectedItemIds())) {
            is Outcome.Success -> found.value.associateBy { it.id }
            is Outcome.Failure -> return found.error.toGetShoppingSessionWithAddedRecipesResult()
        }
        val existingItemsByDisplayName = when (val found = itemRepository.findByDisplayNames(ingredientInputs.typedDisplayNames())) {
            is Outcome.Success -> found.value.associateBy { it.displayName }
            is Outcome.Failure -> return found.error.toGetShoppingSessionWithAddedRecipesResult()
        }

        val matchedExistingItems = mutableSetOf<Item>()
        val recipeAdditions = mutableListOf<RecipeAddition>()
        for ((additionIndex, addition) in additions.withIndex()) {
            val linked = linkIngredientsToItems(addition.ingredients, existingItemsById, existingItemsByDisplayName)
            if (linked.missingSelectedIndexes.isNotEmpty()) {
                return GetShoppingSessionWithAddedRecipesResult.SelectedItemNoLongerExists(additionIndex, linked.missingSelectedIndexes.toImmutableList())
            }
            recipeAdditions += RecipeAddition(recipes[additionIndex], addition.multiplier, linked.ingredients.toImmutableList())
            matchedExistingItems += linked.matchedExistingItems
        }

        val session = when (val found = shoppingSessionRepository.findActive()) {
            is Outcome.Success -> found.value ?: ShoppingSession.create(clock.now())
            is Outcome.Failure -> return found.error.toGetShoppingSessionWithAddedRecipesResult()
        }
        val (updatedSession, sessionRecipeIds) = recipeAdditions.addedTo(session)
        return GetShoppingSessionWithAddedRecipesResult.Found(
            session = updatedSession,
            sessionRecipeIds = sessionRecipeIds,
            additions = recipeAdditions.toImmutableList(),
            matchedExistingItems = matchedExistingItems.toImmutableList(),
        )
    }

    private fun RecipeRepositoryFailure.toGetShoppingSessionWithAddedRecipesResult(): GetShoppingSessionWithAddedRecipesResult = when (this) {
        is RecipeRepositoryFailure.Unexpected -> GetShoppingSessionWithAddedRecipesResult.Unexpected(cause)
    }

    private fun ItemRepositoryFailure.toGetShoppingSessionWithAddedRecipesResult(): GetShoppingSessionWithAddedRecipesResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> GetShoppingSessionWithAddedRecipesResult.Unexpected(cause)
    }

    private fun ShoppingSessionRepositoryFailure.toGetShoppingSessionWithAddedRecipesResult(): GetShoppingSessionWithAddedRecipesResult = when (this) {
        is ShoppingSessionRepositoryFailure.Unexpected -> GetShoppingSessionWithAddedRecipesResult.Unexpected(cause)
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

data class RecipeAddition(
    val recipe: Recipe,
    val multiplier: Multiplier,
    val ingredients: ImmutableList<AddedRecipeIngredient>,
)

internal fun List<RecipeAddition>.addedTo(session: ShoppingSession): Pair<ShoppingSession, ImmutableList<SessionRecipeId>> {
    val sessionRecipeIds = mutableListOf<SessionRecipeId>()
    val added = fold(session) { current, addition ->
        val (next, sessionRecipeId) = current.withAddedRecipe(addition.recipe.id, addition.recipe.name, addition.multiplier, addition.ingredients)
        sessionRecipeIds += sessionRecipeId
        next
    }
    return added to sessionRecipeIds.toImmutableList()
}

sealed interface GetShoppingSessionWithAddedRecipesResult {
    /** 進行中の Session がなければ、新しく作った Session に足す。どちらの場合も保存はしない。 */
    data class Found(
        val session: ShoppingSession,
        val sessionRecipeIds: ImmutableList<SessionRecipeId>,
        val additions: ImmutableList<RecipeAddition>,
        val matchedExistingItems: ImmutableList<Item>,
    ) : GetShoppingSessionWithAddedRecipesResult
    data class RecipeIsDraft(val additionIndex: Int) : GetShoppingSessionWithAddedRecipesResult
    data class RecipeNoLongerExists(val additionIndex: Int) : GetShoppingSessionWithAddedRecipesResult
    data class SelectedItemNoLongerExists(val additionIndex: Int, val ingredientIndexes: ImmutableList<Int>) : GetShoppingSessionWithAddedRecipesResult
    data class IngredientDisplayNameRequired(val additionIndex: Int, val ingredientIndexes: ImmutableList<Int>) : GetShoppingSessionWithAddedRecipesResult
    data class Unexpected(val cause: Throwable) : GetShoppingSessionWithAddedRecipesResult
}

package com.example.recipedeck.domain.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.StoredAggregateRestoration
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.RecipeId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.time.Instant

@ConsistentCopyVisibility
data class ShoppingSession private constructor(
    val id: ShoppingSessionId,
    val state: SessionState,
    val createdAt: Instant,
    val recipes: ImmutableList<SessionRecipe>,
    val items: ImmutableList<SessionItem>,
) {
    /** Session は Item から独立したスナップショットなので、同じ品目かどうかを、Session が持つ表示名と Item へのつながりの組だけで決める。 */
    fun withAddedRecipe(
        sourceRecipeId: RecipeId,
        recipeName: NotBlankString,
        multiplier: Multiplier,
        ingredients: List<AddedRecipeIngredient>,
    ): RecipeAdded {
        val sessionItems = items.associateByTo(mutableMapOf()) { it.displayName to it.itemId }
        val recipeIngredients = ingredients.map { ingredient ->
            val sessionItem = sessionItems.getOrPut(ingredient.displayName to ingredient.itemId) {
                SessionItem(SessionItemId.generate(), ingredient.displayName, ingredient.itemId, manualAddition = null)
            }
            SessionRecipeIngredient(
                id = ShoppingListItemSourceId.generate(),
                sessionItemId = sessionItem.id,
                amount = ingredient.amount,
                isExcluded = ingredient.isExcluded,
            )
        }
        val sessionRecipe = SessionRecipe(
            id = SessionRecipeId.generate(),
            sourceRecipeId = sourceRecipeId,
            recipeName = recipeName,
            multiplier = multiplier,
            ingredients = recipeIngredients.toImmutableList(),
        )
        val session = copy(
            recipes = (recipes + sessionRecipe).toImmutableList(),
            items = sessionItems.values.toImmutableList(),
        )
        return RecipeAdded(session, sessionRecipe.id)
    }

    data class RecipeAdded(val session: ShoppingSession, val sessionRecipeId: SessionRecipeId)

    fun withoutRecipes(sessionRecipeIds: Set<SessionRecipeId>): RecipesRemoved {
        val recipesById = recipes.associateBy { it.id }
        if (!recipesById.keys.containsAll(sessionRecipeIds)) return RecipesRemoved.NotFound

        val removedSourceIds = sessionRecipeIds
            .flatMap { id -> recipesById.getValue(id).ingredients.map { it.id } }
            .toSet()
        val remainingRecipes = recipes.filterNot { it.id in sessionRecipeIds }.toImmutableList()
        val referencedItemIds = remainingRecipes.flatMap { recipe -> recipe.ingredients.map { it.sessionItemId } }.toSet()
        val remainingItems = items.filter { it.id in referencedItemIds || it.manualAddition != null }.toImmutableList()
        return if (remainingRecipes.isEmpty() && remainingItems.isEmpty()) {
            RecipesRemoved.BecameEmpty(removedSourceIds)
        } else {
            RecipesRemoved.Remaining(
                session = copy(recipes = remainingRecipes, items = remainingItems),
                removedSourceIds = removedSourceIds,
            )
        }
    }

    sealed interface RecipesRemoved {
        data class Remaining(
            val session: ShoppingSession,
            val removedSourceIds: Set<ShoppingListItemSourceId>,
        ) : RecipesRemoved

        data class BecameEmpty(val removedSourceIds: Set<ShoppingListItemSourceId>) : RecipesRemoved

        data object NotFound : RecipesRemoved
    }

    fun withItemLinkReplaced(mergedItemId: ItemId, remainingItemId: ItemId): ShoppingSession {
        val displayNamesAlreadyLinkedToRemainingItem = items.filter { it.itemId == remainingItemId }.map { it.displayName }.toSet()
        return copy(
            items = items
                .map {
                    if (it.itemId == mergedItemId && it.displayName !in displayNamesAlreadyLinkedToRemainingItem) {
                        it.copy(itemId = remainingItemId)
                    } else {
                        it
                    }
                }
                .toImmutableList(),
        )
    }

    fun toShoppingList(purchasedSourceIds: Set<ShoppingListItemSourceId>): ImmutableList<ShoppingListItem> {
        val recipeSources = recipes
            .flatMap { recipe ->
                recipe.ingredients.map { ingredient ->
                    ingredient.sessionItemId to ShoppingListItemSource.FromRecipe(
                        id = ingredient.id,
                        sessionRecipeId = recipe.id,
                        recipeName = recipe.recipeName,
                        multiplier = recipe.multiplier,
                        amount = ingredient.amount,
                        isExcluded = ingredient.isExcluded,
                        isPurchased = ingredient.id in purchasedSourceIds,
                    )
                }
            }
            .groupBy({ it.first }, { it.second })
        return items
            .map { item ->
                val manualSource = item.manualAddition?.let { ShoppingListItemSource.Manual(it.id, it.amount, isPurchased = it.id in purchasedSourceIds) }
                ShoppingListItem(
                    sessionItemId = item.id,
                    displayName = item.displayName,
                    itemId = item.itemId,
                    sources = (recipeSources[item.id].orEmpty() + listOfNotNull(manualSource)).toImmutableList(),
                )
            }
            .toImmutableList()
    }

    companion object {
        fun create(createdAt: Instant): ShoppingSession = ShoppingSession(
            id = ShoppingSessionId.generate(),
            state = SessionState.Active,
            createdAt = createdAt,
            recipes = persistentListOf(),
            items = persistentListOf(),
        )

        @StoredAggregateRestoration
        fun of(
            id: ShoppingSessionId,
            state: SessionState,
            createdAt: Instant,
            recipes: ImmutableList<SessionRecipe>,
            items: ImmutableList<SessionItem>,
        ): ShoppingSession? {
            val itemIds = items.map { it.id }.toSet()
            val recipeIngredients = recipes.flatMap { it.ingredients }
            val referencedItemIds = recipeIngredients.map { it.sessionItemId }.toSet()
            val sourceIds = recipeIngredients.map { it.id } + items.mapNotNull { it.manualAddition?.id }
            val satisfiesRules =
                items.distinctBy { it.displayName to it.itemId }.size == items.size &&
                    itemIds.size == items.size &&
                    recipes.distinctBy { it.id }.size == recipes.size &&
                    sourceIds.toSet().size == sourceIds.size &&
                    itemIds.containsAll(referencedItemIds) &&
                    items.all { it.id in referencedItemIds || it.manualAddition != null } &&
                    (state !is SessionState.Completed || state.completedAt >= createdAt)
            return if (satisfiesRules) ShoppingSession(id, state, createdAt, recipes, items) else null
        }
    }
}

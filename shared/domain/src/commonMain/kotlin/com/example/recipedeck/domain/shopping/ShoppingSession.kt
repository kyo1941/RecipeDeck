package com.example.recipedeck.domain.shopping

import com.example.recipedeck.domain.StoredAggregateRestoration
import com.example.recipedeck.domain.item.ItemId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.time.Instant

@ConsistentCopyVisibility
data class ShoppingSession private constructor(
    val id: ShoppingSessionId,
    val createdAt: Instant,
    val recipes: ImmutableList<SessionRecipe>,
    val items: ImmutableList<SessionItem>,
) {
    /** Session は Item から独立したスナップショットなので、同じ品目かどうかを、Session が持つ表示名と Item へのつながりの組だけで決める。 */
    fun withAddedRecipes(addedRecipes: List<AddedRecipe>): RecipesAdded {
        val sessionItems = items.associateByTo(mutableMapOf()) { it.displayName to it.itemId }
        val sessionRecipes = addedRecipes.map { addedRecipe ->
            val recipeIngredients = addedRecipe.ingredients.map { ingredient ->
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
            SessionRecipe(
                id = SessionRecipeId.generate(),
                sourceRecipeId = addedRecipe.sourceRecipeId,
                recipeName = addedRecipe.recipeName,
                multiplier = addedRecipe.multiplier,
                ingredients = recipeIngredients.toImmutableList(),
            )
        }
        val session = copy(
            recipes = (recipes + sessionRecipes).toImmutableList(),
            items = sessionItems.values.toImmutableList(),
        )
        return RecipesAdded(session, sessionRecipes.map { it.id }.toImmutableList())
    }

    data class RecipesAdded(val session: ShoppingSession, val sessionRecipeIds: ImmutableList<SessionRecipeId>)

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
            RecipesRemoved.BecameEmpty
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

        data object BecameEmpty : RecipesRemoved

        data object NotFound : RecipesRemoved
    }

    fun withRecipeSourcesMarkedExcluded(sourceIds: Set<ShoppingListItemSourceId>, isExcluded: Boolean): RecipeSourcesMarkedExcluded? {
        val markedIngredients = recipes.flatMap { it.ingredients }.filter { it.id in sourceIds }
        if (markedIngredients.size != sourceIds.size) return null

        val session = copy(
            recipes = recipes
                .map { recipe ->
                    recipe.copy(
                        ingredients = recipe.ingredients
                            .map { if (it.id in sourceIds) it.copy(isExcluded = isExcluded) else it }
                            .toImmutableList(),
                    )
                }
                .toImmutableList(),
        )
        return RecipeSourcesMarkedExcluded(
            session = session,
            changedSourceIds = markedIngredients.filter { it.isExcluded != isExcluded }.map { it.id }.toSet(),
        )
    }

    data class RecipeSourcesMarkedExcluded(val session: ShoppingSession, val changedSourceIds: Set<ShoppingListItemSourceId>)

    fun withItemLinkReplaced(itemIdToRemove: ItemId, itemIdToKeep: ItemId): ShoppingSession {
        val displayNamesAlreadyLinkedToItemToKeep = items.filter { it.itemId == itemIdToKeep }.map { it.displayName }.toSet()
        return copy(
            items = items
                .map {
                    if (it.itemId == itemIdToRemove && it.displayName !in displayNamesAlreadyLinkedToItemToKeep) {
                        it.copy(itemId = itemIdToKeep)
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
                        sourceRecipeId = recipe.sourceRecipeId,
                        recipeName = recipe.recipeName,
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
        fun createWithRecipes(createdAt: Instant, addedRecipes: List<AddedRecipe>): RecipesAdded? {
            if (addedRecipes.isEmpty()) return null

            return ShoppingSession(
                id = ShoppingSessionId.generate(),
                createdAt = createdAt,
                recipes = persistentListOf(),
                items = persistentListOf(),
            ).withAddedRecipes(addedRecipes)
        }

        @StoredAggregateRestoration
        fun of(
            id: ShoppingSessionId,
            createdAt: Instant,
            recipes: ImmutableList<SessionRecipe>,
            items: ImmutableList<SessionItem>,
        ): ShoppingSession? {
            val itemIds = items.map { it.id }.toSet()
            val recipeIngredients = recipes.flatMap { it.ingredients }
            val referencedItemIds = recipeIngredients.map { it.sessionItemId }.toSet()
            val sourceIds = recipeIngredients.map { it.id } + items.mapNotNull { it.manualAddition?.id }
            val satisfiesRules =
                (recipes.isNotEmpty() || items.isNotEmpty()) &&
                    items.distinctBy { it.displayName to it.itemId }.size == items.size &&
                    itemIds.size == items.size &&
                    recipes.distinctBy { it.id }.size == recipes.size &&
                    sourceIds.toSet().size == sourceIds.size &&
                    itemIds.containsAll(referencedItemIds) &&
                    items.all { it.id in referencedItemIds || it.manualAddition != null }
            return if (satisfiesRules) ShoppingSession(id, createdAt, recipes, items) else null
        }
    }
}

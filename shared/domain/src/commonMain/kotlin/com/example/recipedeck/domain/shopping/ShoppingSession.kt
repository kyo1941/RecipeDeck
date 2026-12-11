package com.example.recipedeck.domain.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.StoredAggregateRestoration
import com.example.recipedeck.domain.amount.Multiplier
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

    fun toShoppingList(purchasedSourceIds: Set<ShoppingListItemSourceId>): ImmutableList<ShoppingListItem> {
        val manualSources = items.mapNotNull { item ->
            item.manualAddition?.let { item.id to ShoppingListItemSource.Manual(it.id, it.amount, isPurchased = it.id in purchasedSourceIds) }
        }
        return toShoppingListItems(sourcesFromRecipes(recipes, purchasedSourceIds) + manualSources)
    }

    fun toShoppingListOfRecipes(
        sessionRecipeIds: Set<SessionRecipeId>,
        purchasedSourceIds: Set<ShoppingListItemSourceId>,
    ): ImmutableList<ShoppingListItem> =
        toShoppingListItems(sourcesFromRecipes(recipes.filter { it.id in sessionRecipeIds }, purchasedSourceIds))

    private fun sourcesFromRecipes(
        recipes: List<SessionRecipe>,
        purchasedSourceIds: Set<ShoppingListItemSourceId>,
    ): List<Pair<SessionItemId, ShoppingListItemSource>> = recipes.flatMap { recipe ->
        recipe.ingredients.map { ingredient ->
            ingredient.sessionItemId to ShoppingListItemSource.FromRecipe(
                id = ingredient.id,
                recipeName = recipe.recipeName,
                multiplier = recipe.multiplier,
                amount = ingredient.amount,
                isExcluded = ingredient.isExcluded,
                isPurchased = ingredient.id in purchasedSourceIds,
            )
        }
    }

    /** 品目は Session に初めて入った順に、内訳は渡した順に並べる。渡した内訳がない品目は出さない。 */
    private fun toShoppingListItems(sources: List<Pair<SessionItemId, ShoppingListItemSource>>): ImmutableList<ShoppingListItem> {
        val sourcesBySessionItemId = sources.groupBy({ it.first }, { it.second })
        return items
            .mapNotNull { item ->
                val itemSources = sourcesBySessionItemId[item.id] ?: return@mapNotNull null
                ShoppingListItem(
                    sessionItemId = item.id,
                    displayName = item.displayName,
                    itemId = item.itemId,
                    sources = itemSources.toImmutableList(),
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

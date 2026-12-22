package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.Recipe
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

data class RecipeIngredientWithItem(val item: Item, val amount: Amount?)

internal fun Recipe.ingredientsWithItems(items: List<Item>): Outcome<ImmutableList<RecipeIngredientWithItem>, IllegalStateException> {
    val itemsById = items.associateBy { it.id }
    val ingredientsWithItems = ingredients.map { ingredient ->
        val item = itemsById[ingredient.itemId]
            ?: return Outcome.Failure(IllegalStateException("Recipe ${id.value} の材料が指す Item ${ingredient.itemId.value} が見つからない"))
        RecipeIngredientWithItem(item, ingredient.amount)
    }
    return Outcome.Success(ingredientsWithItems.toImmutableList())
}

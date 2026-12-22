package com.example.recipedeck.domain.recipe

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.item.ItemId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlin.time.Instant

data class Recipe(
    val id: RecipeId,
    val createdAt: Instant,
    val name: NotBlankString,
    val status: RecipeStatus,
    val photoRef: String?,
    val memo: NotBlankString?,
    val ingredients: ImmutableList<RecipeIngredient>,
) {
    fun withItemReplaced(replacedItemId: ItemId, newItemId: ItemId): Recipe =
        copy(ingredients = ingredients.map { if (it.itemId == replacedItemId) it.copy(itemId = newItemId) else it }.toImmutableList())
}

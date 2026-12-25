package com.example.recipedeck.domain.recipe

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.amount.quantityOrFail
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.notBlankStringOrFail
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class RecipeTest {
    private val greenOnion = ItemId("green-onion")

    private fun recipe(
        ingredients: ImmutableList<RecipeIngredient> = persistentListOf(),
    ) = Recipe(
        id = RecipeId("mapo-tofu"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail("麻婆豆腐"),
        status = RecipeStatus.DRAFT,
        photoRef = null,
        memo = null,
        ingredients = ingredients,
    )

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前だけで材料0件のRecipeを作れる() {
        assertEquals(emptyList(), recipe().ingredients)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じItemを複数の材料行に持てる() {
        val ingredients = persistentListOf(
            RecipeIngredient(greenOnion, Amount(quantityOrFail(1, 2), QuantityNotation.FRACTION, AmountUnit.PIECE)),
            RecipeIngredient(greenOnion, null),
        )

        assertEquals(ingredients, recipe(ingredients = ingredients).ingredients)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Itemを差し替えるとそのItemの材料だけが分量と並びを保って新しいItemを指す() {
        val leek = ItemId("leek")
        val tofu = ItemId("tofu")
        val half = Amount(quantityOrFail(1, 2), QuantityNotation.FRACTION, AmountUnit.PIECE)
        val original = recipe(
            persistentListOf(RecipeIngredient(greenOnion, half), RecipeIngredient(tofu, null), RecipeIngredient(leek, null), RecipeIngredient(greenOnion, null)),
        )

        val replaced = original.withItemReplaced(replacedItemId = greenOnion, newItemId = leek)

        assertEquals(
            recipe(persistentListOf(RecipeIngredient(leek, half), RecipeIngredient(tofu, null), RecipeIngredient(leek, null), RecipeIngredient(leek, null))),
            replaced,
        )
    }
}

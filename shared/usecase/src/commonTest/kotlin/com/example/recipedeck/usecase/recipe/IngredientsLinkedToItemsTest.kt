package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.notBlankStringOrFail
import com.example.recipedeck.usecase.quantityOrFail
import kotlin.test.Test
import kotlin.test.assertEquals

class IngredientsLinkedToItemsTest {
    private val groundMeat = Item(ItemId("item-1"), notBlankStringOrFail("ひき肉"))
    private val tofu = Item(ItemId("item-2"), notBlankStringOrFail("豆腐"))
    private val existingItems = listOf(groundMeat, tofu).associateBy { it.displayName }

    private fun ingredient(
        item: ItemInput,
        quantity: Quantity? = null,
        unit: AmountUnit? = null,
    ) = IngredientInput(item, quantity, QuantityNotation.FRACTION, unit)

    @Test
    @TestCase(Situation.NORMAL)
    fun 選んだ既存のItemと分量を入力の順に材料にする() {
        val linked = linkIngredientsToItems(
            listOf(
                ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1), AmountUnit.PIECE),
                ingredient(ItemInput.Selected(groundMeat.id), quantityOrFail(200), AmountUnit.GRAM),
            ),
            existingItems,
        )

        assertEquals(listOf(tofu.id, groundMeat.id), linked.recipeIngredients.map { it.itemId })
        assertEquals(
            listOf(
                Amount(quantityOrFail(1), QuantityNotation.FRACTION, AmountUnit.PIECE),
                Amount(quantityOrFail(200), QuantityNotation.FRACTION, AmountUnit.GRAM),
            ),
            linked.recipeIngredients.map { it.amount },
        )
        assertEquals(emptyList(), linked.newItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 新しい表示名の材料は前後の空白を除いた表示名でItemを作って参照する() {
        val linked = linkIngredientsToItems(listOf(ingredient(ItemInput.Typed("　長ネギ \n"))), existingItems)

        val created = linked.newItems.single()
        assertEquals("長ネギ", created.displayName.value)
        assertEquals(created.id, linked.recipeIngredients.single().itemId)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 新しい表示名が既存のItemと完全に一致したら作らずに既存のItemを参照して寄せた分として返す() {
        val linked = linkIngredientsToItems(listOf(ingredient(ItemInput.Typed(" ひき肉 "))), existingItems)

        assertEquals(groundMeat.id, linked.recipeIngredients.single().itemId)
        assertEquals(emptyList(), linked.newItems)
        assertEquals(listOf(groundMeat), linked.matchedExistingItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ新しい表示名の材料が複数あればItemを1つだけ作って両方が参照する() {
        val linked = linkIngredientsToItems(
            listOf(ingredient(ItemInput.Typed("長ネギ")), ingredient(ItemInput.Typed("長ネギ "))),
            existingItems,
        )

        val created = linked.newItems.single()
        assertEquals(listOf(created.id, created.id), linked.recipeIngredients.map { it.itemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ既存のItemに複数の材料が寄っても寄せた分には1つだけ含める() {
        val linked = linkIngredientsToItems(
            listOf(ingredient(ItemInput.Typed("ひき肉")), ingredient(ItemInput.Typed(" ひき肉"))),
            existingItems,
        )

        assertEquals(listOf(groundMeat), linked.matchedExistingItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 無視してよい材料は除く() {
        val linked = linkIngredientsToItems(
            listOf(ingredient(ItemInput.Typed(" ")), ingredient(ItemInput.Selected(tofu.id))),
            existingItems,
        )

        assertEquals(listOf(tofu.id), linked.recipeIngredients.map { it.itemId })
    }
}

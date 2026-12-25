package com.example.recipedeck.usecase.ingredient

import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.quantityOrFail
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IngredientInputTest {
    private fun ingredient(
        item: ItemInput,
        quantity: Quantity? = null,
        unit: AmountUnit? = null,
    ) = IngredientInput(item, quantity, QuantityNotation.FRACTION, unit)

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示名がなく数量があれば表示名を求める() {
        assertTrue(ingredient(ItemInput.Typed(" "), quantityOrFail(1), AmountUnit.PIECE).requiresDisplayName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示名も分量もなければ表示名を求めない() {
        assertFalse(ingredient(ItemInput.Typed(" 　")).requiresDisplayName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示名がなく単位だけなら表示名を求めない() {
        assertFalse(ingredient(ItemInput.Typed(""), unit = AmountUnit.GRAM).requiresDisplayName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示名を打っていれば分量がなくても表示名を求めない() {
        assertFalse(ingredient(ItemInput.Typed("長ネギ")).requiresDisplayName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示名を打っていれば分量があっても表示名を求めない() {
        assertFalse(ingredient(ItemInput.Typed("長ネギ"), quantityOrFail(1), AmountUnit.PIECE).requiresDisplayName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 既存のItemを選んでいれば分量がなくても表示名を求めない() {
        assertFalse(ingredient(ItemInput.Selected(ItemId("item-1"))).requiresDisplayName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 既存のItemを選んでいれば分量があっても表示名を求めない() {
        assertFalse(ingredient(ItemInput.Selected(ItemId("item-1")), quantityOrFail(1), AmountUnit.PIECE).requiresDisplayName)
    }
}

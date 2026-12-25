package com.example.recipedeck.ui.recipe

import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class LeftoverRecipeEditTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 埋めた分量を書いていない残った編集も読めて打った文字の分量になる() {
        val stored = """
            {"name":"オムレツ","isDraft":false,"memo":"","ingredients":[
              {"name":"卵","selectedItemId":null,"quantity":"2/1","unit":"PIECE"}
            ]}
        """.trimIndent()

        val leftover = Json.decodeFromString(LeftoverRecipeEdit.serializer(), stored)
        val ingredient = RecipeForm.of(leftover).ingredients.rows.single().ingredient

        assertEquals("2/1", ingredient.quantity.text)
        val input = ingredient.toInput()
        assertEquals(Quantity.of(2), input.quantity)
        assertEquals(QuantityNotation.FRACTION, input.notation)
        assertEquals(AmountUnit.PIECE, input.unit)
    }
}

package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.fail

class SessionRecipeFormTest {
    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")
    private fun multiplier(numerator: Long, denominator: Long = 1): Multiplier = Multiplier.of(numerator, denominator) ?: fail("倍率が作れない")

    private val pork = Item(ItemId("item-pork"), NotBlankString.of("豚ひき肉") ?: fail("空白になっている"))

    private fun formWith(amount: Amount): SessionRecipeForm {
        val found = ObserveRecipeResult.Found(
            recipe = Recipe(
                id = RecipeId("recipe"),
                name = NotBlankString.of("麻婆豆腐") ?: fail("空白になっている"),
                status = RecipeStatus.READY,
                photoRef = null,
                memo = null,
                ingredients = persistentListOf(RecipeIngredient(pork.id, amount)),
            ),
            ingredients = persistentListOf(ObserveRecipeResult.Found.Ingredient(pork, amount)),
        )
        return SessionRecipeForm.of(found)
    }

    private fun porkInput(quantity: Quantity) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(pork.id), quantity, QuantityNotation.DECIMAL, AmountUnit.GRAM), isExcluded = false)

    @Test
    fun 倍率を掛けるとRecipeの材料の欄を掛けた分量で埋め今回だけ足す材料には掛けない() {
        val form = formWith(Amount(quantity(100), QuantityNotation.DECIMAL, AmountUnit.GRAM)).withExtraIngredientAdded()
        val withExtra = form.withExtraIngredientChanged(form.extraIngredients.rows.single().key) { it.withName("長ねぎ").withQuantity(TextFieldValue("1")) }

        val multiplied = assertNotNull(withExtra.multipliedBy(multiplier(2)))

        assertEquals("200", multiplied.recipeIngredients.single().ingredient.quantity.text)
        assertEquals(listOf(quantity(200), quantity(1)), multiplied.toInputs().map { it.ingredient.quantity })
    }

    @Test
    fun 掛けた分量は欄の文字で表しきれなくても欄を触らなければ誤差なく渡す() {
        val multiplied = assertNotNull(formWith(Amount(quantity(1, 8), QuantityNotation.DECIMAL, AmountUnit.GRAM)).multipliedBy(multiplier(1, 4)))

        assertEquals(listOf(porkInput(quantity(1, 32))), multiplied.toInputs())
    }

    @Test
    fun 掛けた後に欄を書き換えたら打った分量を渡す() {
        val multiplied = assertNotNull(formWith(Amount(quantity(1, 8), QuantityNotation.DECIMAL, AmountUnit.GRAM)).multipliedBy(multiplier(1, 4)))
        val row = multiplied.recipeIngredients.single()

        val edited = multiplied.withRecipeIngredientChanged(row.key) { it.withIngredientChanged { ingredient -> ingredient.withQuantity(TextFieldValue("0.5")) } }

        assertEquals(listOf(porkInput(quantity(1, 2))), edited.toInputs())
    }

    @Test
    fun 分量の欄を書き換えない操作ではどの分量でも掛けた分量が変わらない() {
        val multipliedAmounts = listOf(
            Amount(quantity(2), QuantityNotation.DECIMAL, AmountUnit.GRAM) to multiplier(2),
            Amount(quantity(1, 3), QuantityNotation.FRACTION, AmountUnit.GRAM) to multiplier(2),
            Amount(quantity(1, 8), QuantityNotation.DECIMAL, AmountUnit.GRAM) to multiplier(1, 4),
            Amount(quantity(3000), QuantityNotation.DECIMAL, AmountUnit.GRAM) to multiplier(4),
        )
        val operations = listOf<Pair<String, (RecipeIngredientForm) -> RecipeIngredientForm>>(
            "単位を変える" to { row -> row.withIngredientChanged { it.withUnit(AmountUnit.PIECE) } },
            "単位をなくす" to { row -> row.withIngredientChanged { it.withUnit(null) } },
            "今回は不要にする" to { row -> row.withExcluded(true) },
        )

        for ((amount, multiplier) in multipliedAmounts) {
            val multiplied = assertNotNull(formWith(amount).multipliedBy(multiplier))
            val expected = assertNotNull(amount.quantity.times(multiplier))
            for ((name, operation) in operations) {
                val input = multiplied.withRecipeIngredientChanged(multiplied.recipeIngredients.single().key, operation).toInputs().single().ingredient

                assertEquals(expected to amount.notation, input.quantity to input.notation, "$expected の分量で、$name")
            }
        }
    }

    @Test
    fun 掛けた後に単位を変えたら変えた単位で渡す() {
        val multiplied = assertNotNull(formWith(Amount(quantity(3000), QuantityNotation.DECIMAL, AmountUnit.GRAM)).multipliedBy(multiplier(4)))
        val key = multiplied.recipeIngredients.single().key

        val edited = multiplied.withRecipeIngredientChanged(key) { row -> row.withIngredientChanged { it.withUnit(AmountUnit.PIECE) } }

        assertEquals(AmountUnit.PIECE, edited.toInputs().single().ingredient.unit)
    }
}

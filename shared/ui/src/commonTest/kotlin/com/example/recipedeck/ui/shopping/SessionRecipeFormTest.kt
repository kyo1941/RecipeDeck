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
import kotlin.test.assertNull
import kotlin.test.fail

class SessionRecipeFormTest {
    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")
    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")
    private fun multiplier(numerator: Long, denominator: Long = 1): Multiplier = Multiplier.of(numerator, denominator) ?: fail("倍率が作れない")

    private val recipeId = RecipeId("recipe")
    private val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    private val greenOnion = Item(ItemId("item-green-onion"), notBlank("長ねぎ"))

    private fun formWith(amount: Amount?): SessionRecipeForm {
        val found = ObserveRecipeResult.Found(
            recipe = Recipe(
                id = recipeId,
                name = notBlank("麻婆豆腐"),
                status = RecipeStatus.READY,
                photoRef = null,
                memo = null,
                ingredients = persistentListOf(RecipeIngredient(pork.id, amount)),
            ),
            ingredients = persistentListOf(ObserveRecipeResult.Found.Ingredient(pork, amount)),
        )
        return SessionRecipeForm.of(found)
    }

    private fun porkInput(quantity: Quantity, unit: AmountUnit? = AmountUnit.GRAM) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(pork.id), quantity, QuantityNotation.DECIMAL, unit), isExcluded = false)

    @Test
    fun 倍率を掛けて確定するとRecipeの材料に倍率を掛け今回だけ足す材料には掛けない() {
        val form = formWith(Amount(quantity(100), QuantityNotation.DECIMAL, AmountUnit.GRAM)).withExtraIngredientAdded()
        val withExtra = form.withExtraIngredientChanged(form.extraIngredients.rows.single().key) {
            it.withName("長ねぎ").withQuantity(TextFieldValue("1"))
        }

        val inputs = assertNotNull(withExtra.toMultipliedInputs(multiplier(2)))
        val entry = assertNotNull(withExtra.toMultipliedCartEntry(recipeId, multiplier(2)))

        assertEquals(listOf(quantity(200), quantity(1)), inputs.map { it.ingredient.quantity })
        assertEquals(Amount(quantity(200), QuantityNotation.DECIMAL, AmountUnit.GRAM), entry.recipeIngredients.single().amount)
        assertEquals(Amount(quantity(1), QuantityNotation.DECIMAL, unit = null), entry.extraIngredients.single().amount)
    }

    @Test
    fun 打ちかけの分数や単位だけを確定すると分量なしになり開き直した欄は空で再入力できる() {
        val initial = formWith(Amount(quantity(100), QuantityNotation.DECIMAL, AmountUnit.GRAM))
        val key = initial.recipeIngredients.single().key
        val unfinished = initial.withRecipeIngredientChanged(key) { it.withQuantity(TextFieldValue("/120")) }

        val confirmed = unfinished.toCartEntry(recipeId, multiplier(1))
        val reopened = SessionRecipeForm.of(confirmed)
        val reopenedRow = reopened.recipeIngredients.single()

        assertNull(confirmed.recipeIngredients.single().amount)
        assertEquals("", reopenedRow.quantity.text)
        assertNull(reopenedRow.unit)

        val reentered = reopened.withRecipeIngredientChanged(reopenedRow.key) {
            it.withQuantity(TextFieldValue("250")).withUnit(AmountUnit.GRAM)
        }.toCartEntry(recipeId, multiplier(1))
        assertEquals(Amount(quantity(250), QuantityNotation.DECIMAL, AmountUnit.GRAM), reentered.recipeIngredients.single().amount)
    }

    @Test
    fun 同値の別表記や分母が1の分数は確定済みの分量から正規化した文字で開き直す() {
        val cases = listOf(
            "1.50" to "1.5",
            ".5" to "0.5",
            "1." to "1",
            "2/4" to "1/2",
            "4/2" to "2/1",
            "120/" to "120",
            "0" to "",
            "3/0" to "",
        )
        for ((typed, expectedText) in cases) {
            val form = formWith(amount = null)
            val key = form.recipeIngredients.single().key
            val confirmed = form.withRecipeIngredientChanged(key) { it.withQuantity(TextFieldValue(typed)) }.toCartEntry(recipeId, multiplier(1))

            val reopened = SessionRecipeForm.of(confirmed)

            assertEquals(expectedText, reopened.recipeIngredients.single().quantity.text, "$typed")
        }
    }

    @Test
    fun 掛けた分量は欄の文字で表しきれなくても開き直して欄を触らなければ誤差なく確定する() {
        val entry = assertNotNull(
            formWith(Amount(quantity(1, 8), QuantityNotation.DECIMAL, AmountUnit.GRAM)).toMultipliedCartEntry(recipeId, multiplier(1, 4)),
        )

        val reopened = SessionRecipeForm.of(entry)
        val confirmed = reopened.toCartEntry(recipeId, entry.appliedMultiplier)

        assertEquals("1/32", reopened.recipeIngredients.single().quantity.text)
        assertEquals(listOf(porkInput(quantity(1, 32))), confirmed.toShoppingListAdditionInput().ingredients)
    }

    @Test
    fun 開き直した後に欄を書き換えたら打った分量を確定する() {
        val entry = assertNotNull(
            formWith(Amount(quantity(1, 8), QuantityNotation.DECIMAL, AmountUnit.GRAM)).toMultipliedCartEntry(recipeId, multiplier(1, 4)),
        )
        val reopened = SessionRecipeForm.of(entry)
        val row = reopened.recipeIngredients.single()

        val edited = reopened.withRecipeIngredientChanged(row.key) { it.withQuantity(TextFieldValue("0.5")) }

        assertEquals(listOf(porkInput(quantity(1, 2))), edited.toCartEntry(recipeId, entry.appliedMultiplier).toShoppingListAdditionInput().ingredients)
    }

    @Test
    fun 分量の欄を書き換えない操作ではどの分量でも確定済みの分量が変わらない() {
        val multipliedAmounts = listOf(
            Amount(quantity(2), QuantityNotation.DECIMAL, AmountUnit.GRAM) to multiplier(2),
            Amount(quantity(1, 3), QuantityNotation.FRACTION, AmountUnit.GRAM) to multiplier(2),
            Amount(quantity(1, 8), QuantityNotation.DECIMAL, AmountUnit.GRAM) to multiplier(1, 4),
            Amount(quantity(3000), QuantityNotation.DECIMAL, AmountUnit.GRAM) to multiplier(4),
        )
        val operations = listOf<Pair<String, (RecipeIngredientForm) -> RecipeIngredientForm>>(
            "単位を変える" to { row -> row.withUnit(AmountUnit.PIECE) },
            "単位をなくす" to { row -> row.withUnit(null) },
            "今回は不要にする" to { row -> row.withExcluded(true) },
        )

        for ((amount, appliedMultiplier) in multipliedAmounts) {
            val entry = assertNotNull(formWith(amount).toMultipliedCartEntry(recipeId, appliedMultiplier))
            val reopened = SessionRecipeForm.of(entry)
            val expected = assertNotNull(amount.quantity.times(appliedMultiplier))
            for ((name, operation) in operations) {
                val updated = reopened.withRecipeIngredientChanged(reopened.recipeIngredients.single().key, operation)
                    .toCartEntry(recipeId, appliedMultiplier)
                val ingredient = updated.toShoppingListAdditionInput().ingredients.single().ingredient

                assertEquals(expected to amount.notation, ingredient.quantity to ingredient.notation, "$expected の分量で、$name")
            }
        }
    }

    @Test
    fun 開き直した後に単位を変えたら変えた単位で確定する() {
        val entry = assertNotNull(
            formWith(Amount(quantity(3000), QuantityNotation.DECIMAL, AmountUnit.GRAM)).toMultipliedCartEntry(recipeId, multiplier(4)),
        )
        val reopened = SessionRecipeForm.of(entry)
        val key = reopened.recipeIngredients.single().key

        val updated = reopened.withRecipeIngredientChanged(key) { it.withUnit(AmountUnit.PIECE) }.toCartEntry(recipeId, entry.appliedMultiplier)

        assertEquals(Amount(quantity(12000), QuantityNotation.DECIMAL, AmountUnit.PIECE), updated.recipeIngredients.single().amount)
    }

    @Test
    fun 今回だけ足す材料で名前が空白の行はカート確定時に無視し前後の空白は除いて既存Itemの選択を保つ() {
        val form = formWith(amount = null)
            .withExtraIngredientAdded()
            .withExtraIngredientAdded()
            .withExtraIngredientAdded()
            .withExtraIngredientAdded()
            .withExtraIngredientAdded()
        val keys = form.extraIngredients.rows.map { it.key }
        val edited = form
            .withExtraIngredientChanged(keys[0]) { it.withQuantity(TextFieldValue("/120")).withUnit(AmountUnit.GRAM) }
            .withExtraIngredientChanged(keys[1]) { it.withName("   ").withUnit(AmountUnit.PIECE) }
            .withExtraIngredientChanged(keys[2]) { it.withName(" 生姜 ").withQuantity(TextFieldValue("/120")).withUnit(AmountUnit.GRAM) }
            .withExtraIngredientChanged(keys[3]) { it.withItemSelected(greenOnion).withQuantity(TextFieldValue("1/2")).withUnit(AmountUnit.PIECE) }
            // keys[4] は空行のまま

        val entry = edited.toCartEntry(recipeId, multiplier(1))
        val reopened = SessionRecipeForm.of(entry)

        assertEquals(
            listOf(
                RecipeCartEntry.ExtraIngredient(RecipeCartEntry.ExtraItem.Typed(notBlank("生姜")), amount = null),
                RecipeCartEntry.ExtraIngredient(
                    RecipeCartEntry.ExtraItem.Selected(greenOnion),
                    Amount(quantity(1, 2), QuantityNotation.FRACTION, AmountUnit.PIECE),
                ),
            ),
            entry.extraIngredients,
        )
        assertEquals(listOf("生姜", "長ねぎ"), reopened.extraIngredients.rows.map { it.ingredient.name })
        assertEquals(listOf(null, greenOnion.id), reopened.extraIngredients.rows.map { it.ingredient.selectedItemId })
        assertEquals(listOf("", "1/2"), reopened.extraIngredients.rows.map { it.ingredient.quantity.text })
        assertEquals(listOf(null, AmountUnit.PIECE), reopened.extraIngredients.rows.map { it.ingredient.unit })
    }
}

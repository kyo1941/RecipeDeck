package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.TextRange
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
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.recipe.RecipeIngredientWithItem
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

class SessionRecipeFormTest {
    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")
    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")
    private fun multiplier(numerator: Long, denominator: Long = 1): Multiplier = Multiplier.of(numerator, denominator) ?: fail("倍率が作れない")

    private val recipeId = RecipeId("recipe")
    private val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    private val greenOnion = Item(ItemId("item-green-onion"), notBlank("長ねぎ"))

    private fun formWith(amount: Amount?): SessionRecipeForm {
        val found = GetRecipeResult.Found(
            recipe = Recipe(
                id = recipeId,
                createdAt = Instant.parse("2026-10-04T10:00:00Z"),
                name = notBlank("麻婆豆腐"),
                status = RecipeStatus.READY,
                photoRef = null,
                memo = null,
                ingredients = persistentListOf(RecipeIngredient(pork.id, amount)),
            ),
            ingredients = persistentListOf(RecipeIngredientWithItem(pork, amount)),
        )
        return SessionRecipeForm.of(found)
    }

    private fun porkInput(quantity: Quantity, unit: AmountUnit? = AmountUnit.GRAM) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(pork.id), quantity, QuantityNotation.DECIMAL, unit), isExcluded = false)

    private val formWithTwoIngredientsAndExtra = SessionRecipeForm.of(
        RecipeCartEntry(
            recipeId = recipeId,
            recipeName = notBlank("麻婆豆腐"),
            appliedMultiplier = multiplier(1),
            recipeIngredients = persistentListOf(
                RecipeCartEntry.RecipeIngredient(pork, amount = null, isExcluded = false),
                RecipeCartEntry.RecipeIngredient(greenOnion, amount = null, isExcluded = false),
            ),
        ),
    ).withExtraIngredientAdded()

    @Test
    @TestCase(Situation.NORMAL)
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
    @TestCase(Situation.NORMAL)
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
    @TestCase(Situation.NORMAL)
    fun 同値の別表記や分母が1の分数は確定済みの分量から正規化した文字で開き直す() {
        val cases = listOf(
            "1.50" to "1.5",
            ".5" to "0.5",
            "1." to "1",
            "2/4" to "1/2",
            "4/2" to "2",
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
    @TestCase(Situation.NORMAL)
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
    @TestCase(Situation.NORMAL)
    fun 掛けて整数になった分数は整数で開き直し欄を触らなければ分数のまま確定する() {
        val half = Amount(quantity(1, 2), QuantityNotation.FRACTION, AmountUnit.PIECE)
        val entry = assertNotNull(formWith(half).toMultipliedCartEntry(recipeId, multiplier(2)))

        val reopened = SessionRecipeForm.of(entry)

        assertEquals("1", reopened.recipeIngredients.single().quantity.text)
        assertEquals(
            Amount(quantity(1), QuantityNotation.FRACTION, AmountUnit.PIECE),
            reopened.toCartEntry(recipeId, entry.appliedMultiplier).recipeIngredients.single().amount,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回だけ足す材料の整数になった分数も開き直して欄を触らなければ分数のまま確定する() {
        val form = formWith(amount = null).withExtraIngredientAdded()
        val edited = form.withExtraIngredientChanged(form.extraIngredients.rows.single().key) {
            it.withName("長ねぎ").withQuantity(TextFieldValue("4/2"))
        }

        val reopened = SessionRecipeForm.of(edited.toCartEntry(recipeId, multiplier(1)))

        assertEquals("2", reopened.extraIngredients.rows.single().ingredient.quantity.text)
        assertEquals(
            Amount(quantity(2), QuantityNotation.FRACTION, unit = null),
            reopened.toCartEntry(recipeId, multiplier(1)).extraIngredients.single().amount,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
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
    @TestCase(Situation.NORMAL)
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
    @TestCase(Situation.NORMAL)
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
    @TestCase(Situation.NORMAL)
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

    @Test
    @TestCase(Situation.NORMAL)
    fun 通常の桁を超えた整数や小数や分数は開いたときの文字の桁まで編集して確定できる() {
        val largeInteger = formFromCart(Amount(quantity(120000), QuantityNotation.DECIMAL, AmountUnit.GRAM))
        val integerRow = largeInteger.recipeIngredients.single()
        assertEquals("120000", integerRow.quantity.text)
        assertEquals("12000", integerRow.withQuantity(TextFieldValue("12000")).quantity.text)
        assertEquals("120001", integerRow.withQuantity(TextFieldValue("120001")).quantity.text)
        assertEquals("999999", integerRow.withQuantity(TextFieldValue("999999")).quantity.text)
        assertEquals("120000", integerRow.withQuantity(TextFieldValue("1000000")).quantity.text)
        assertEquals(
            Amount(quantity(999999), QuantityNotation.DECIMAL, AmountUnit.GRAM),
            integerRow.withQuantity(TextFieldValue("999999")).confirmedAmount(),
        )

        val largeDecimal = formFromCart(Amount(quantity(1234567, 2000), QuantityNotation.DECIMAL, AmountUnit.GRAM))
        val decimalRow = largeDecimal.recipeIngredients.single()
        assertEquals("617.2835", decimalRow.quantity.text)
        assertEquals(
            Amount(quantity(700), QuantityNotation.DECIMAL, AmountUnit.GRAM),
            decimalRow.withQuantity(TextFieldValue("700")).confirmedAmount(),
        )

        val largeFraction = formFromCart(Amount(quantity(15000, 7), QuantityNotation.FRACTION, AmountUnit.GRAM))
        val fractionRow = largeFraction.recipeIngredients.single()
        assertEquals("15000/7", fractionRow.quantity.text)
        val erasedDenominator = fractionRow.withQuantity(TextFieldValue("15000/"))
        assertEquals("15000/", erasedDenominator.quantity.text)
        assertEquals("15000/", erasedDenominator.withQuantity(TextFieldValue("15000/10000")).quantity.text)
        assertEquals(
            Amount(quantity(15000, 8), QuantityNotation.FRACTION, AmountUnit.GRAM),
            erasedDenominator.withQuantity(TextFieldValue("15000/8")).confirmedAmount(),
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 通常の桁で開いた欄は通常の上限まで元の値より増やせる() {
        val row = formFromCart(Amount(quantity(250), QuantityNotation.DECIMAL, AmountUnit.GRAM)).recipeIngredients.single()

        assertEquals("9999", row.withQuantity(TextFieldValue("9999")).quantity.text)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 通常の桁で開いた欄は通常の上限を超える桁を受け付けない() {
        val row = formFromCart(Amount(quantity(250), QuantityNotation.DECIMAL, AmountUnit.GRAM)).recipeIngredients.single()

        assertEquals("250", row.withQuantity(TextFieldValue("10000")).quantity.text)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 通常の桁を超えた整数にスラッシュを足した形はそのまま確定すると整数になり分母を打つと分数になる() {
        val initial = formFromCart(Amount(quantity(120000), QuantityNotation.DECIMAL, AmountUnit.GRAM))
        val key = initial.recipeIngredients.single().key
        val withTrailingSlash = initial.withRecipeIngredientChanged(key) {
            it.withQuantity(TextFieldValue("120000", TextRange(6))).withFractionSlash()
        }
        assertEquals("120000/", withTrailingSlash.recipeIngredients.single().quantity.text)
        assertEquals(
            Amount(quantity(60000), QuantityNotation.FRACTION, AmountUnit.GRAM),
            withTrailingSlash.recipeIngredients.single().withQuantity(TextFieldValue("120000/2")).confirmedAmount(),
        )

        val confirmed = withTrailingSlash.toCartEntry(recipeId, multiplier(1))
        assertEquals(Amount(quantity(120000), QuantityNotation.DECIMAL, AmountUnit.GRAM), confirmed.recipeIngredients.single().amount)
        assertEquals("120000", SessionRecipeForm.of(confirmed).recipeIngredients.single().quantity.text)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 通常の桁を超えた打ちかけの分数を確定すると分量なしになり開き直すと空欄から通常桁で再入力できる() {
        val cases = listOf(
            Amount(quantity(120000), QuantityNotation.DECIMAL, AmountUnit.GRAM) to "120000/0",
            Amount(quantity(1, 120000), QuantityNotation.FRACTION, AmountUnit.GRAM) to "/120000",
        )
        for ((initialAmount, unfinishedText) in cases) {
            val initial = formFromCart(initialAmount)
            val key = initial.recipeIngredients.single().key
            val draft = initial.withRecipeIngredientChanged(key) { it.withQuantity(TextFieldValue(unfinishedText)) }
            assertEquals(unfinishedText, draft.recipeIngredients.single().quantity.text, unfinishedText)

            val confirmed = draft.toCartEntry(recipeId, multiplier(1))
            assertNull(confirmed.recipeIngredients.single().amount, unfinishedText)

            val reopened = SessionRecipeForm.of(confirmed)
            val reopenedRow = reopened.recipeIngredients.single()
            assertEquals("", reopenedRow.quantity.text, unfinishedText)
            assertNull(reopenedRow.unit, unfinishedText)
            assertEquals("", reopenedRow.withQuantity(TextFieldValue("10000")).quantity.text, unfinishedText)
            assertEquals(
                Amount(quantity(250), QuantityNotation.DECIMAL, AmountUnit.GRAM),
                reopenedRow.withQuantity(TextFieldValue("250")).withUnit(AmountUnit.GRAM).confirmedAmount(),
                unfinishedText,
            )
        }
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 通常の桁を超えた欄でも数量として持てない入力は拒否し直前の値を残す() {
        val maxText = Long.MAX_VALUE.toString()
        val initial = formFromCart(Amount(quantity(Long.MAX_VALUE), QuantityNotation.DECIMAL, AmountUnit.GRAM))
        val row = initial.recipeIngredients.single()
        val restored = row
            .withQuantity(TextFieldValue("${Long.MAX_VALUE - 1}"))
            .withQuantity(TextFieldValue(maxText))

        assertEquals(maxText, restored.quantity.text)
        assertEquals(maxText, restored.withQuantity(TextFieldValue("9223372036854775808")).quantity.text)
        assertEquals(maxText, restored.withQuantity(TextFieldValue("9999999999999999999/")).quantity.text)
        assertEquals(
            Amount(quantity(Long.MAX_VALUE), QuantityNotation.DECIMAL, AmountUnit.GRAM),
            restored.withQuantity(TextFieldValue("9223372036854775808")).confirmedAmount(),
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回は不要にした材料も分量を保ったまま倍率を掛けて渡す() {
        val form = formWith(Amount(quantity(100), QuantityNotation.DECIMAL, AmountUnit.GRAM))
        val excluded = form.withRecipeIngredientChanged(form.recipeIngredients.single().key) { it.withExcluded(true) }

        val input = assertNotNull(excluded.toMultipliedInputs(multiplier(2))).single()
        val ingredient = assertNotNull(excluded.toMultipliedCartEntry(recipeId, multiplier(2))).recipeIngredients.single()

        assertEquals(porkInput(quantity(200)).copy(isExcluded = true), input)
        assertTrue(ingredient.isExcluded)
        assertEquals(quantity(200), ingredient.amount?.quantity)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率で変わる分量は保存するときと同じ掛けた後の分量になる() {
        val form = formWith(Amount(quantity(1, 2), QuantityNotation.FRACTION, AmountUnit.GRAM))

        val changed = form.recipeAmountsChangedBy(multiplier(3))
        val saved = assertNotNull(form.toMultipliedCartEntry(recipeId, multiplier(3))).recipeIngredients.map { it.amount }

        assertEquals<Map<Long, Amount?>>(mapOf(0L to Amount(quantity(3, 2), QuantityNotation.FRACTION, AmountUnit.GRAM)), changed)
        assertEquals(saved, changed.values.toList())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率が1なら倍率で変わる分量はない() {
        val form = formWith(Amount(quantity(100), QuantityNotation.DECIMAL, AmountUnit.GRAM))

        val changed = form.recipeAmountsChangedBy(multiplier(1))

        assertEquals(emptyMap(), changed)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率で変わる分量には分量のない材料も分量なしとして含める() {
        val form = formWith(amount = null)

        val changed = form.recipeAmountsChangedBy(multiplier(2))

        assertEquals<Map<Long, Amount?>>(mapOf(0L to null), changed)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量のない材料は倍率を掛けても分量なしのままにする() {
        val form = formWith(amount = null)

        assertNull(assertNotNull(form.toMultipliedInputs(multiplier(2))).single().ingredient.quantity)
        assertNull(assertNotNull(form.toMultipliedCartEntry(recipeId, multiplier(2))).recipeIngredients.single().amount)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 倍率を掛けた分量があふれるなら追加にもカートにも渡さない() {
        val form = formWith(Amount(quantity(Long.MAX_VALUE), QuantityNotation.DECIMAL, AmountUnit.GRAM))

        assertNull(form.toMultipliedInputs(multiplier(2)))
        assertNull(form.toMultipliedCartEntry(recipeId, multiplier(2)))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeの材料の行を変えてもほかの行と今回だけ足す材料は変えない() {
        val (first, second) = formWithTwoIngredientsAndExtra.recipeIngredients

        val changed = formWithTwoIngredientsAndExtra.withRecipeIngredientChanged(second.key) { it.withQuantity(TextFieldValue("2")) }

        assertEquals(first, changed.recipeIngredients.first())
        assertEquals("2", changed.recipeIngredients.last().quantity.text)
        assertEquals(formWithTwoIngredientsAndExtra.extraIngredients, changed.extraIngredients)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun ないRecipeの材料の行を変えようとしても何も変えない() {
        val missingKey = formWithTwoIngredientsAndExtra.recipeIngredients.last().key + 100

        assertEquals(
            formWithTwoIngredientsAndExtra,
            formWithTwoIngredientsAndExtra.withRecipeIngredientChanged(missingKey) { it.withExcluded(true) },
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回は不要の切り替えと今回だけ足す行の増減で中身が変わり元に戻せば同じ中身になる() {
        val form = formWith(amount = null)
        val key = form.recipeIngredients.single().key
        val excluded = form.withRecipeIngredientChanged(key) { it.withExcluded(true) }
        val added = form.withExtraIngredientAdded()

        assertFalse(excluded.hasSameContentAs(form))
        assertFalse(added.hasSameContentAs(form))
        assertTrue(excluded.withRecipeIngredientChanged(key) { it.withExcluded(false) }.hasSameContentAs(form))
        assertTrue(added.withExtraIngredientRemoved(added.extraIngredients.rows.single().key).hasSameContentAs(form))
    }

    private fun formFromCart(amount: Amount?): SessionRecipeForm = SessionRecipeForm.of(
        RecipeCartEntry(
            recipeId = recipeId,
            recipeName = notBlank("麻婆豆腐"),
            appliedMultiplier = multiplier(1),
            recipeIngredients = persistentListOf(RecipeCartEntry.RecipeIngredient(pork, amount, isExcluded = false)),
        ),
    )
}

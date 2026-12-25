package com.example.recipedeck.ui.recipe

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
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
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.recipe.RecipeIngredientWithItem
import kotlinx.collections.immutable.toPersistentList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

class RecipeFormTest {
    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")
    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")

    private val pork = Item(ItemId("item-pork"), notBlank("豚肉"))
    private val ginger = Item(ItemId("item-ginger"), notBlank("生姜"))

    private fun found(status: RecipeStatus, vararg ingredients: Pair<Item, Amount?>) = GetRecipeResult.Found(
        recipe = Recipe(
            id = RecipeId("recipe"),
            createdAt = Instant.parse("2026-10-04T10:00:00Z"),
            name = notBlank("生姜焼き"),
            status = status,
            photoRef = null,
            memo = null,
            ingredients = ingredients.map { (item, amount) -> RecipeIngredient(item.id, amount) }.toPersistentList(),
        ),
        ingredients = ingredients.map { (item, amount) -> RecipeIngredientWithItem(item, amount) }.toPersistentList(),
    )

    private fun typed(name: String, quantity: String, unit: AmountUnit?) =
        IngredientForm.empty().withName(name).withQuantity(TextFieldValue(quantity, TextRange(quantity.length))).withUnit(unit)

    private fun IngredientForm.typingQuantity(text: String) = withQuantity(TextFieldValue(text, TextRange(text.length)))

    @Test
    @TestCase(Situation.NORMAL)
    fun 読んだRecipeの分量のない材料は分量の欄を空にし単位を選ばない() {
        val form = RecipeForm.of(found(RecipeStatus.READY, pork to null))

        val ingredient = form.ingredients.rows.single().ingredient
        assertEquals("", ingredient.quantity.text)
        assertNull(ingredient.unit)
        assertEquals(pork.id, ingredient.selectedItemId)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 下書きのRecipeを読むと下書きの入力になり下書きのまま保存する() {
        val form = RecipeForm.of(found(RecipeStatus.DRAFT, pork to null))

        assertTrue(form.isDraft)
        assertEquals(RecipeStatus.DRAFT, form.status)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 残った編集に書いて読み戻すと同じ中身になる() {
        val form = RecipeForm.of(found(RecipeStatus.READY, pork to Amount(quantity(1, 2), QuantityNotation.FRACTION, AmountUnit.PIECE)))
            .withIngredientAdded()
            .let { it.withIngredientChanged(it.ingredients.rows.last().key) { _ -> typed("玉ねぎ", "1.5", null) } }
            .copy(memo = "強火で")

        val restored = RecipeForm.of(form.toLeftoverEdit())

        assertTrue(restored.hasSameContentAs(form))
        assertEquals(form.ingredients.toInputs(), restored.ingredients.toInputs())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 整数になった分数は残った編集から読み戻しても書き換えるまで分数のまま渡す() {
        val form = RecipeForm.of(found(RecipeStatus.READY, pork to Amount(quantity(2), QuantityNotation.FRACTION, AmountUnit.PIECE)))

        val restored = RecipeForm.of(form.toLeftoverEdit()).ingredients.rows.single().ingredient

        assertEquals("2", restored.quantity.text)
        assertEquals(QuantityNotation.FRACTION, restored.toInput().notation)
        assertEquals(QuantityNotation.DECIMAL, restored.typingQuantity("3").toInput().notation)
        assertEquals(QuantityNotation.FRACTION, restored.typingQuantity("3").typingQuantity("2").toInput().notation)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 欄の文字が同じでも入力形式が違えば中身が違う() {
        val form = RecipeForm.of(found(RecipeStatus.READY, pork to Amount(quantity(2), QuantityNotation.FRACTION, null)))
        val retyped = form.withIngredientChanged(form.ingredients.rows.single().key) {
            IngredientForm.empty().withItemSelected(pork).typingQuantity("2")
        }

        assertFalse(retyped.hasSameContentAs(form))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料の行を変えてもほかの行は変えない() {
        val form = RecipeForm.of(found(RecipeStatus.READY, pork to null, ginger to null))
        val (first, second) = form.ingredients.rows

        val changed = form.withIngredientChanged(second.key) { it.withUnit(AmountUnit.GRAM) }

        assertEquals(first, changed.ingredients.rows[0])
        assertEquals(AmountUnit.GRAM, changed.ingredients.rows[1].ingredient.unit)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun ない行を変えたり消したりしても何も変えない() {
        val form = RecipeForm.of(found(RecipeStatus.READY, pork to null))
        val missingKey = form.ingredients.rows.single().key + 100

        assertEquals(form, form.withIngredientChanged(missingKey) { it.withName("牛肉") })
        assertEquals(form, form.withIngredientRemoved(missingKey))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 行を消した後に足した行は消した行のキーを使い回さない() {
        val form = RecipeForm.empty().withIngredientAdded()
        val lastKey = form.ingredients.rows.last().key

        val readded = form.withIngredientRemoved(lastKey).withIngredientAdded()

        assertFalse(readded.ingredients.rows.any { it.key == lastKey })
        assertEquals(readded.ingredients.rows.size, readded.ingredients.rows.map { it.key }.toSet().size)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 行のキーと欄のカーソルの位置は中身の比べに入れない() {
        val form = RecipeForm.empty()
            .let { it.withIngredientChanged(it.ingredients.rows.single().key) { row -> row.withQuantity(TextFieldValue("12", TextRange(2))) } }
        val sameContent = RecipeForm.empty().withIngredientAdded()
            .let { it.withIngredientRemoved(it.ingredients.rows.first().key) }
            .let { it.withIngredientChanged(it.ingredients.rows.single().key) { row -> row.withQuantity(TextFieldValue("12", TextRange(0))) } }

        assertNotEquals(form.ingredients.rows.single().key, sameContent.ingredients.rows.single().key)
        assertNotEquals(form.ingredients.rows.single().ingredient.quantity, sameContent.ingredients.rows.single().ingredient.quantity)

        assertTrue(sameContent.hasSameContentAs(form))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料の並びが違えば中身が違う() {
        val form = RecipeForm.of(found(RecipeStatus.READY, pork to null, ginger to null))
        val swapped = RecipeForm.of(found(RecipeStatus.READY, ginger to null, pork to null))

        assertFalse(swapped.hasSameContentAs(form))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料の名前を変えると選んでいたItemを外し分量と単位は変えない() {
        val ingredient = IngredientForm.empty().withItemSelected(pork).typingQuantity("200").withUnit(AmountUnit.GRAM)

        val renamed = ingredient.withName("豚バラ肉")

        assertNull(renamed.selectedItemId)
        assertEquals(ItemInput.Typed("豚バラ肉"), renamed.toInput().item)
        assertEquals(ingredient.quantity, renamed.quantity)
        assertEquals(AmountUnit.GRAM, renamed.unit)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料の名前が変わらなければ選んでいたItemを外さない() {
        val ingredient = IngredientForm.empty().withItemSelected(pork)

        assertEquals(ingredient, ingredient.withName(pork.displayName.value))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Itemを選ぶと名前をその表示名にし分量と単位は変えない() {
        val ingredient = typed("ぶた", "200", AmountUnit.GRAM)

        val selected = ingredient.withItemSelected(pork)

        assertEquals("豚肉", selected.name)
        assertEquals(ItemInput.Selected(pork.id), selected.toInput().item)
        assertEquals(ingredient.quantity, selected.quantity)
        assertEquals(AmountUnit.GRAM, selected.unit)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 単位を変えても分量の欄は変えない() {
        val ingredient = typed("豚肉", "1/2", AmountUnit.PIECE)

        val changed = ingredient.withUnit(AmountUnit.GRAM)

        assertEquals(ingredient.quantity, changed.quantity)
        assertEquals(ingredient.name, changed.name)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量の欄は整数4桁と小数3桁まで受け付ける() {
        listOf("9999", "9999.999", ".999", "9999.").forEach { text ->
            assertEquals(text, IngredientForm.empty().typingQuantity(text).quantity.text, "「$text」を受け付けなかった")
        }
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量の欄は分子と分母を4桁まで受け付ける() {
        listOf("9999/9999", "1/9999", "9999/1").forEach { text ->
            assertEquals(text, IngredientForm.empty().typingQuantity(text).quantity.text, "「$text」を受け付けなかった")
        }
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量の欄で受け付けた入力はカーソルの位置を保つ() {
        val ingredient = IngredientForm.empty().withQuantity(TextFieldValue("123", TextRange(1)))

        assertEquals(TextFieldValue("123", TextRange(1)), ingredient.quantity)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量の欄から除いた文字があればカーソルを末尾に置く() {
        val ingredient = IngredientForm.empty().withQuantity(TextFieldValue("1a23", TextRange(2)))

        assertEquals(TextFieldValue("123", TextRange(3)), ingredient.quantity)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun スラッシュは選んでいる範囲を置き換えて入れる() {
        val ingredient = IngredientForm.empty().withQuantity(TextFieldValue("1234", TextRange(1, 3)))

        assertEquals(TextFieldValue("1/4", TextRange(2)), ingredient.withFractionSlash().quantity)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun スラッシュがある欄にはもう1つ入れない() {
        val ingredient = IngredientForm.empty().withQuantity(TextFieldValue("1/2", TextRange(3)))

        assertEquals(ingredient, ingredient.withFractionSlash())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 打った分量は欄の文字から入力形式を決める() {
        assertEquals(QuantityNotation.FRACTION, typed("豚肉", "2/1", null).toInput().notation)
        assertEquals(quantity(2), typed("豚肉", "2/1", null).toInput().quantity)
        assertEquals(QuantityNotation.DECIMAL, typed("豚肉", "2", null).toInput().notation)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 読んだ分量は打ったときの入力形式のまま渡す() {
        val form = RecipeForm.of(
            found(
                RecipeStatus.READY,
                pork to Amount(quantity(2), QuantityNotation.FRACTION, AmountUnit.PIECE),
                ginger to Amount(quantity(3, 2), QuantityNotation.DECIMAL, AmountUnit.GRAM),
            ),
        )

        val inputs = form.ingredients.toInputs()

        assertEquals(listOf(QuantityNotation.FRACTION, QuantityNotation.DECIMAL), inputs.map { it.notation })
        assertEquals(listOf(quantity(2), quantity(3, 2)), inputs.map { it.quantity })
        assertEquals(listOf(AmountUnit.PIECE, AmountUnit.GRAM), inputs.map { it.unit })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 空の入力は名前も分量もない材料の行を1つ持つ() {
        val form = RecipeForm.empty()

        assertEquals(listOf(IngredientForm.empty()), form.ingredients.rows.map { it.ingredient })
        assertEquals(RecipeStatus.READY, form.status)
    }
}

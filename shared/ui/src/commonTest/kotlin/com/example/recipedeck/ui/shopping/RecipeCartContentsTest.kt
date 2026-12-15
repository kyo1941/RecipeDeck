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
import com.example.recipedeck.usecase.shopping.RecipeAdditionInput
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.fail

class RecipeCartContentsTest {
    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")
    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")
    private fun multiplier(numerator: Long): Multiplier = Multiplier.of(numerator) ?: fail("倍率が作れない")

    private val tofu = Item(ItemId("item-tofu"), notBlank("豆腐"))
    private val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    private val mapoTofuId = RecipeId("recipe-mapo-tofu")
    private val misoSoupId = RecipeId("recipe-miso-soup")

    private fun mapoTofu() = mapoTofuOf(
        ObserveRecipeResult.Found.Ingredient(tofu, Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.PIECE)),
        ObserveRecipeResult.Found.Ingredient(pork, Amount(quantity(1, 2), QuantityNotation.FRACTION, AmountUnit.GRAM)),
    )

    private fun tofuTwice() = mapoTofuOf(
        ObserveRecipeResult.Found.Ingredient(tofu, Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.PIECE)),
        ObserveRecipeResult.Found.Ingredient(tofu, Amount(quantity(3), QuantityNotation.DECIMAL, AmountUnit.PIECE)),
    )

    private fun mapoTofuOf(vararg ingredients: ObserveRecipeResult.Found.Ingredient): SessionRecipeForm {
        val recipe = Recipe(mapoTofuId, notBlank("麻婆豆腐"), RecipeStatus.READY, photoRef = null, memo = null, persistentListOf(*ingredients.map { RecipeIngredient(it.item.id, it.amount) }.toTypedArray()))
        return SessionRecipeForm.of(ObserveRecipeResult.Found(recipe, persistentListOf(*ingredients)))
    }

    private fun misoSoup(): SessionRecipeForm {
        val recipe = Recipe(misoSoupId, notBlank("味噌汁"), RecipeStatus.READY, photoRef = null, memo = null, persistentListOf())
        return SessionRecipeForm.of(ObserveRecipeResult.Found(recipe, persistentListOf()))
    }

    private fun SessionRecipeForm.withRow(index: Int, transform: (RecipeIngredientForm) -> RecipeIngredientForm) =
        withRecipeIngredientChanged(recipeIngredients[index].key, transform)

    private fun SessionRecipeForm.withExtra(name: String, quantity: String): SessionRecipeForm {
        val added = withExtraIngredientAdded()
        return added.withExtraIngredientChanged(added.extraIngredients.rows.last().key) { it.withName(name).withQuantity(TextFieldValue(quantity)) }
    }

    private fun tofuInput(quantity: Quantity, unit: AmountUnit = AmountUnit.PIECE) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(tofu.id), quantity, QuantityNotation.DECIMAL, unit), isExcluded = false)

    private fun porkInput(quantity: Quantity, isExcluded: Boolean = false) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(pork.id), quantity, QuantityNotation.FRACTION, AmountUnit.GRAM), isExcluded)

    private fun RecipeCartContents.placedAfterMultiplying(recipeId: RecipeId, form: SessionRecipeForm, multiplier: Multiplier) =
        placed(RecipeCartEntry(recipeId, multiplier, assertNotNull(form.multipliedBy(multiplier))))

    private fun RecipeCartContents.inputsOf(recipeId: RecipeId) = entries.single { it.recipeId == recipeId }.form.toInputs()

    @Test
    fun 初めて入れる1件は掛けた後の分量のまま末尾に持つ() {
        val contents = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(2)))

        assertEquals(listOf(tofuInput(quantity(2)), porkInput(quantity(1))), contents.inputsOf(mapoTofuId))
    }

    @Test
    fun 同じRecipeを入れ直すと1件に足し込み倍率も足す() {
        val once = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(1)))

        val twice = assertNotNull(once.placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(3)))

        val entry = twice.entries.single()
        assertEquals(multiplier(4), entry.appliedMultiplier)
        assertEquals(listOf(tofuInput(quantity(4)), porkInput(quantity(2))), entry.form.toInputs())
    }

    @Test
    fun 足し込むときは両方で不要にした材料だけを不要のままにし片方だけなら不要にしていない方の分量を使う() {
        val excluded = mapoTofu().withRow(1) { it.withExcluded(true) }
        val once = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, excluded, multiplier(1)))

        assertEquals(porkInput(quantity(1), isExcluded = true), once.placedAfterMultiplying(mapoTofuId, excluded, multiplier(1))?.inputsOf(mapoTofuId)?.last())
        assertEquals(porkInput(quantity(3, 2)), once.placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(3))?.inputsOf(mapoTofuId)?.last())
    }

    @Test
    fun 単位が違う材料は足し込まずに別の行として並べる() {
        val inGrams = mapoTofu().withRow(0) { it.withIngredientChanged { ingredient -> ingredient.withUnit(AmountUnit.GRAM) } }
        val once = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, inGrams, multiplier(1)))

        val twice = assertNotNull(once.placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(1)))

        assertEquals(listOf(tofuInput(quantity(1), AmountUnit.GRAM), porkInput(quantity(1)), tofuInput(quantity(1))), twice.inputsOf(mapoTofuId))
    }

    @Test
    fun 単位が違って別の行になった材料も次に同じ単位で入れたら足し込む() {
        val inGrams = mapoTofu().withRow(0) { it.withIngredientChanged { ingredient -> ingredient.withUnit(AmountUnit.GRAM) } }
        val once = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, inGrams, multiplier(1)))

        val fourTimes = (1..3).fold(once) { contents, _ -> assertNotNull(contents.placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(1))) }

        assertEquals(listOf(tofuInput(quantity(1), AmountUnit.GRAM), porkInput(quantity(2)), tofuInput(quantity(3))), fourTimes.inputsOf(mapoTofuId))
    }

    @Test
    fun Recipeの中で同じ材料が2行あるときは行ごとに足し込む() {
        val once = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, tofuTwice(), multiplier(1)))

        val twice = assertNotNull(once.placedAfterMultiplying(mapoTofuId, tofuTwice(), multiplier(1)))

        assertEquals(listOf(tofuInput(quantity(2)), tofuInput(quantity(6))), twice.inputsOf(mapoTofuId))
    }

    @Test
    fun Recipeの中で同じ材料が2行あり片方の単位が違えば足せる行にまとめる() {
        val secondInGrams = tofuTwice().withRow(1) { it.withIngredientChanged { ingredient -> ingredient.withUnit(AmountUnit.GRAM) } }
        val once = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, secondInGrams, multiplier(1)))

        val twice = assertNotNull(once.placedAfterMultiplying(mapoTofuId, tofuTwice(), multiplier(1)))

        assertEquals(listOf(tofuInput(quantity(5)), tofuInput(quantity(3), AmountUnit.GRAM)), twice.inputsOf(mapoTofuId))
    }

    @Test
    fun 今回だけ足す材料は倍率を掛けずに後ろに続ける() {
        val once = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, mapoTofu().withExtra("長ねぎ", "1"), multiplier(2)))

        val twice = assertNotNull(once.placedAfterMultiplying(mapoTofuId, mapoTofu().withExtra("生姜", "2"), multiplier(1)))

        assertEquals(listOf("長ねぎ", "生姜"), twice.inputsOf(mapoTofuId).drop(2).map { (it.ingredient.item as ItemInput.Typed).text })
        assertEquals(listOf(quantity(1), quantity(2)), twice.inputsOf(mapoTofuId).drop(2).map { it.ingredient.quantity })
    }

    @Test
    fun 差し替えると前の中身に足さずに渡した入力をそのまま持つ() {
        val placed = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(1)))
        val edited = placed.entries.single().form.withRow(0) { it.withIngredientChanged { ingredient -> ingredient.withQuantity(TextFieldValue("5")) } }

        val replaced = placed.replaced(placed.entries.single().copy(form = edited))

        assertEquals(listOf(tofuInput(quantity(5)), porkInput(quantity(1, 2))), replaced.inputsOf(mapoTofuId))
    }

    @Test
    fun 外した1件は元の位置に戻せる() {
        val contents = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(1))?.placedAfterMultiplying(misoSoupId, misoSoup(), multiplier(1)))
        val removal = assertNotNull(contents.removalOf(mapoTofuId))

        val removed = contents.removed(removal)

        assertEquals(listOf(misoSoupId), removed.entries.map { it.recipeId })
        assertEquals(contents, removed.restored(removal))
    }

    @Test
    fun 外した後に入れ直したRecipeを元に戻すと足し込んで1件のまま元の位置に戻す() {
        val contents = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(1))?.placedAfterMultiplying(misoSoupId, misoSoup(), multiplier(1)))
        val removal = assertNotNull(contents.removalOf(mapoTofuId))
        val placedAgain = assertNotNull(contents.removed(removal).placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(2)))

        val restored = placedAgain.restored(removal)

        assertEquals(listOf(mapoTofuId, misoSoupId), restored.entries.map { it.recipeId })
        assertEquals(multiplier(3), restored.entries.first().appliedMultiplier)
        assertEquals(listOf(tofuInput(quantity(3)), porkInput(quantity(3, 2))), restored.inputsOf(mapoTofuId))
    }

    @Test
    fun 買う材料には今回は不要の材料と名前のない今回だけの材料を含めない() {
        val form = mapoTofu().withRow(1) { it.withExcluded(true) }.withExtra("長ねぎ", "1").withExtra(" ", "2")

        val entry = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, form, multiplier(1))).entries.single()

        assertEquals(listOf("豆腐", "長ねぎ"), entry.ingredientsToBuy.map { it.name })
    }

    @Test
    fun 追加に渡すときはカートの1件ごとに倍率と掛けた後の分量を渡す() {
        val contents = assertNotNull(RecipeCartContents().placedAfterMultiplying(mapoTofuId, mapoTofu(), multiplier(2)))

        assertEquals(
            listOf(RecipeAdditionInput(mapoTofuId, multiplier(2), listOf(tofuInput(quantity(2)), porkInput(quantity(1))))),
            contents.toShoppingListAdditionInputs(),
        )
    }
}

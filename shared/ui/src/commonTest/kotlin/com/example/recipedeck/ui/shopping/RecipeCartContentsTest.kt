package com.example.recipedeck.ui.shopping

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
import com.example.recipedeck.usecase.shopping.RecipeAdditionInput
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.fail
import kotlin.time.Instant

class RecipeCartContentsTest {
    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")
    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")
    private fun multiplier(numerator: Long): Multiplier = Multiplier.of(numerator) ?: fail("倍率が作れない")

    private val tofu = Item(ItemId("item-tofu"), notBlank("豆腐"))
    private val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    private val mapoTofuId = RecipeId("recipe-mapo-tofu")
    private val misoSoupId = RecipeId("recipe-miso-soup")

    private fun mapoTofu(appliedMultiplier: Multiplier = multiplier(1)) = mapoTofuOf(
        appliedMultiplier,
        RecipeIngredientWithItem(tofu, Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.PIECE)),
        RecipeIngredientWithItem(pork, Amount(quantity(1, 2), QuantityNotation.FRACTION, AmountUnit.GRAM)),
    )

    private fun tofuTwice(appliedMultiplier: Multiplier = multiplier(1)) = mapoTofuOf(
        appliedMultiplier,
        RecipeIngredientWithItem(tofu, Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.PIECE)),
        RecipeIngredientWithItem(tofu, Amount(quantity(3), QuantityNotation.DECIMAL, AmountUnit.PIECE)),
    )

    private fun mapoTofuOf(appliedMultiplier: Multiplier, vararg ingredients: RecipeIngredientWithItem): RecipeCartEntry =
        assertNotNull(RecipeCartEntry.of(foundMapoTofu(*ingredients), appliedMultiplier))

    private fun foundMapoTofu(vararg ingredients: RecipeIngredientWithItem): GetRecipeResult.Found {
        val recipe = Recipe(
            mapoTofuId,
            createdAt = Instant.parse("2026-10-04T10:00:00Z"),
            notBlank("麻婆豆腐"),
            RecipeStatus.READY,
            photoRef = null,
            memo = null,
            persistentListOf(*ingredients.map { RecipeIngredient(it.item.id, it.amount) }.toTypedArray()),
        )
        return GetRecipeResult.Found(recipe, persistentListOf(*ingredients))
    }

    private fun misoSoup(appliedMultiplier: Multiplier = multiplier(1)): RecipeCartEntry {
        val recipe = Recipe(misoSoupId, createdAt = Instant.parse("2026-10-04T10:00:00Z"), notBlank("味噌汁"), RecipeStatus.READY, photoRef = null, memo = null, persistentListOf())
        return assertNotNull(RecipeCartEntry.of(GetRecipeResult.Found(recipe, persistentListOf()), appliedMultiplier))
    }

    private fun RecipeCartEntry.withRow(index: Int, transform: (RecipeCartEntry.RecipeIngredient) -> RecipeCartEntry.RecipeIngredient) =
        copy(recipeIngredients = recipeIngredients.mapIndexed { current, row -> if (current == index) transform(row) else row }.toImmutableList())

    private fun RecipeCartEntry.withExtra(name: String, amount: Amount? = null): RecipeCartEntry =
        copy(extraIngredients = (extraIngredients + RecipeCartEntry.ExtraIngredient(RecipeCartEntry.ExtraItem.Typed(notBlank(name)), amount)).toImmutableList())

    private fun tofuInput(quantity: Quantity?, unit: AmountUnit? = AmountUnit.PIECE) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(tofu.id), quantity, QuantityNotation.DECIMAL, unit), isExcluded = false)

    private fun porkInput(quantity: Quantity, isExcluded: Boolean = false) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(pork.id), quantity, QuantityNotation.FRACTION, AmountUnit.GRAM), isExcluded)

    private fun RecipeCartContents.inputsOf(recipeId: RecipeId) = entries.single { it.recipeId == recipeId }.toShoppingListAdditionInput().ingredients

    @Test
    @TestCase(Situation.NORMAL)
    fun 初めて入れる1件は掛けた後の分量のまま末尾に持つ() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu(multiplier(2))))

        assertEquals(listOf(tofuInput(quantity(2)), porkInput(quantity(1))), contents.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを入れ直すと1件に足し込み倍率も足す() {
        val once = assertNotNull(RecipeCartContents().placed(mapoTofu(multiplier(1))))

        val twice = assertNotNull(once.placed(mapoTofu(multiplier(3))))

        val entry = twice.entries.single()
        assertEquals(multiplier(4), entry.appliedMultiplier)
        assertEquals(listOf(tofuInput(quantity(4)), porkInput(quantity(2))), entry.toShoppingListAdditionInput().ingredients)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 足し込むときは両方で不要にした材料だけを不要のままにし片方だけなら不要にしていない方の分量を使う() {
        val excluded = mapoTofu(multiplier(1)).withRow(1) { it.copy(isExcluded = true) }
        val once = assertNotNull(RecipeCartContents().placed(excluded))

        assertEquals(porkInput(quantity(1), isExcluded = true), once.placed(excluded)?.inputsOf(mapoTofuId)?.last())
        assertEquals(porkInput(quantity(3, 2)), once.placed(mapoTofu(multiplier(3)))?.inputsOf(mapoTofuId)?.last())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 単位が違う材料は足し込まずに別の行として並べる() {
        val inGrams = mapoTofu(multiplier(1)).withRow(0) { it.copy(amount = it.amount?.copy(unit = AmountUnit.GRAM)) }
        val once = assertNotNull(RecipeCartContents().placed(inGrams))

        val twice = assertNotNull(once.placed(mapoTofu(multiplier(1))))

        assertEquals(listOf(tofuInput(quantity(1), AmountUnit.GRAM), porkInput(quantity(1)), tofuInput(quantity(1))), twice.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 単位が違って別の行になった材料も次に同じ単位で入れたら足し込む() {
        val inGrams = mapoTofu(multiplier(1)).withRow(0) { it.copy(amount = it.amount?.copy(unit = AmountUnit.GRAM)) }
        val once = assertNotNull(RecipeCartContents().placed(inGrams))

        val fourTimes = (1..3).fold(once) { contents, _ -> assertNotNull(contents.placed(mapoTofu(multiplier(1)))) }

        assertEquals(listOf(tofuInput(quantity(1), AmountUnit.GRAM), porkInput(quantity(2)), tofuInput(quantity(3))), fourTimes.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量なしの材料どうしは1行にまとめ片方だけ分量があれば別の行として並べる() {
        val withoutTofuAmount = mapoTofu(multiplier(1)).withRow(0) { it.copy(amount = null) }
        val once = assertNotNull(RecipeCartContents().placed(withoutTofuAmount))

        val bothUnspecified = assertNotNull(once.placed(withoutTofuAmount))
        val mixed = assertNotNull(once.placed(mapoTofu(multiplier(1))))

        assertEquals(listOf(tofuInput(quantity = null, unit = null), porkInput(quantity(1))), bothUnspecified.inputsOf(mapoTofuId))
        assertEquals(
            listOf(tofuInput(quantity = null, unit = null), porkInput(quantity(1)), tofuInput(quantity(1))),
            mixed.inputsOf(mapoTofuId),
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeの中で同じ材料が2行あるときは行ごとに足し込む() {
        val once = assertNotNull(RecipeCartContents().placed(tofuTwice(multiplier(1))))

        val twice = assertNotNull(once.placed(tofuTwice(multiplier(1))))

        assertEquals(listOf(tofuInput(quantity(2)), tofuInput(quantity(6))), twice.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeの中で同じ材料が2行あり片方の単位が違えば足せる行にまとめる() {
        val secondInGrams = tofuTwice(multiplier(1)).withRow(1) { it.copy(amount = it.amount?.copy(unit = AmountUnit.GRAM)) }
        val once = assertNotNull(RecipeCartContents().placed(secondInGrams))

        val twice = assertNotNull(once.placed(tofuTwice(multiplier(1))))

        assertEquals(listOf(tofuInput(quantity(5)), tofuInput(quantity(3), AmountUnit.GRAM)), twice.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回だけ足す材料は倍率を掛けずに後ろに続ける() {
        val one = Amount(quantity(1), QuantityNotation.DECIMAL, unit = null)
        val two = Amount(quantity(2), QuantityNotation.DECIMAL, unit = null)
        val once = assertNotNull(RecipeCartContents().placed(mapoTofu(multiplier(2)).withExtra("長ねぎ", one)))

        val twice = assertNotNull(once.placed(mapoTofu(multiplier(1)).withExtra("生姜", two)))

        assertEquals(listOf("長ねぎ", "生姜"), twice.inputsOf(mapoTofuId).drop(2).map { (it.ingredient.item as ItemInput.Typed).text })
        assertEquals(listOf(quantity(1), quantity(2)), twice.inputsOf(mapoTofuId).drop(2).map { it.ingredient.quantity })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 差し替えると前の中身に足さずに渡した入力をそのまま持つ() {
        val placed = assertNotNull(RecipeCartContents().placed(mapoTofu(multiplier(1))))
        val edited = placed.entries.single().withRow(0) { it.copy(amount = Amount(quantity(5), QuantityNotation.DECIMAL, AmountUnit.PIECE)) }

        val replaced = placed.replaced(edited)

        assertEquals(listOf(tofuInput(quantity(5)), porkInput(quantity(1, 2))), replaced.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 外した1件は元の位置に戻せる() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu(multiplier(1)))?.placed(misoSoup(multiplier(1))))
        val removal = assertNotNull(contents.removalOf(mapoTofuId))

        val removed = contents.removed(removal)

        assertEquals(listOf(misoSoupId), removed.entries.map { it.recipeId })
        assertEquals(contents, removed.restored(removal))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 外した後に入れ直したRecipeを元に戻すと足し込んで1件のまま元の位置に戻す() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu(multiplier(1)))?.placed(misoSoup(multiplier(1))))
        val removal = assertNotNull(contents.removalOf(mapoTofuId))
        val placedAgain = assertNotNull(contents.removed(removal).placed(mapoTofu(multiplier(2))))

        val restored = placedAgain.restored(removal)

        assertEquals(listOf(mapoTofuId, misoSoupId), restored.entries.map { it.recipeId })
        assertEquals(multiplier(3), restored.entries.first().appliedMultiplier)
        assertEquals(listOf(tofuInput(quantity(3)), porkInput(quantity(3, 2))), restored.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを入れ直してもほかの1件と並びは変えない() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu())?.placed(misoSoup()))

        val placedAgain = assertNotNull(contents.placed(mapoTofu()))

        assertEquals(listOf(mapoTofuId, misoSoupId), placedAgain.entries.map { it.recipeId })
        assertEquals(contents.entries.last(), placedAgain.entries.last())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 足し込んだ分量は整数でない小数が混じらなければ分数のままにする() {
        val decimalPork = mapoTofu().withRow(1) { it.copy(amount = it.amount?.copy(notation = QuantityNotation.DECIMAL)) }

        val wholePork = mapoTofu().withRow(1) { it.copy(amount = Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.GRAM)) }

        val fractions = assertNotNull(mapoTofu().mergedWith(mapoTofu()))
        val withWhole = assertNotNull(wholePork.mergedWith(mapoTofu()))
        val mixed = listOf(mapoTofu().mergedWith(decimalPork), decimalPork.mergedWith(mapoTofu()))

        assertEquals(Amount(quantity(1), QuantityNotation.FRACTION, AmountUnit.GRAM), fractions.recipeIngredients[1].amount)
        assertEquals(Amount(quantity(3, 2), QuantityNotation.FRACTION, AmountUnit.GRAM), withWhole.recipeIngredients[1].amount)
        mixed.forEach { assertEquals(Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.GRAM), it?.recipeIngredients?.get(1)?.amount) }
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 足した分量があふれる材料は別の行として並べる() {
        val largest = Amount(quantity(Long.MAX_VALUE), QuantityNotation.DECIMAL, AmountUnit.PIECE)
        val once = assertNotNull(RecipeCartContents().placed(mapoTofu().withRow(0) { it.copy(amount = largest) }))

        val twice = assertNotNull(once.placed(mapoTofu()))

        assertEquals(listOf(tofuInput(quantity(Long.MAX_VALUE)), porkInput(quantity(1)), tofuInput(quantity(1))), twice.inputsOf(mapoTofuId))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 足した倍率があふれるなら入れない() {
        val contents = assertNotNull(RecipeCartContents().placed(misoSoup(multiplier(Long.MAX_VALUE))))

        assertNull(contents.placed(misoSoup()))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 元に戻すと倍率があふれるなら今の中身を変えない() {
        val contents = assertNotNull(RecipeCartContents().placed(misoSoup(multiplier(Long.MAX_VALUE))))
        val removal = assertNotNull(contents.removalOf(misoSoupId))
        val placedAgain = assertNotNull(contents.removed(removal).placed(misoSoup()))

        assertEquals(placedAgain, placedAgain.restored(removal))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 倍率を掛けた分量があふれるRecipeは1件にしない() {
        val found = foundMapoTofu(RecipeIngredientWithItem(tofu, Amount(quantity(2), QuantityNotation.DECIMAL, AmountUnit.PIECE)))

        assertNull(RecipeCartEntry.of(found, multiplier(Long.MAX_VALUE)))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量のない材料は倍率を掛けても分量なしのままにする() {
        val entry = mapoTofuOf(multiplier(2), RecipeIngredientWithItem(tofu, amount = null))

        assertNull(entry.recipeIngredients.single().amount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回だけ足す材料は名前が同じでも足し込まずに行を並べる() {
        val one = Amount(quantity(1), QuantityNotation.DECIMAL, unit = null)
        val withGreenOnion = mapoTofu().withExtra("長ねぎ", one)

        val twice = assertNotNull(withGreenOnion.mergedWith(withGreenOnion))

        assertEquals(List(2) { RecipeCartIngredient("長ねぎ", one) }, twice.ingredientsToBuy.takeLast(2))
        assertEquals(2, twice.extraIngredients.size)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 差し替えてもほかの1件と並びは変えない() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu())?.placed(misoSoup()))
        val edited = contents.entries.first().withExtra("長ねぎ")

        assertEquals(listOf(edited, contents.entries.last()), contents.replaced(edited).entries)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun カートにないRecipeで差し替えようとしても何も変えない() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu())?.placed(misoSoup()))

        assertEquals(contents, contents.replaced(contents.entries.first().copy(recipeId = RecipeId("recipe-missing"))))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 末尾の1件も外した後に元の位置に戻せる() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu())?.placed(misoSoup()))
        val removal = assertNotNull(contents.removalOf(misoSoupId))

        assertEquals(contents, contents.removed(removal).restored(removal))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun カートにないRecipeは外す対象にならない() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu())?.placed(misoSoup()))
        val removed = contents.removed(assertNotNull(contents.removalOf(misoSoupId)))

        assertNull(removed.removalOf(misoSoupId))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買う材料には今回は不要の材料を含めない() {
        val entry = mapoTofu(multiplier(1))
            .withRow(1) { it.copy(isExcluded = true) }
            .withExtra("長ねぎ", Amount(quantity(1), QuantityNotation.DECIMAL, unit = null))

        val placed = assertNotNull(RecipeCartContents().placed(entry)).entries.single()

        assertEquals(listOf("豆腐", "長ねぎ"), placed.ingredientsToBuy.map { it.name })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 追加に渡すときはカートの1件ごとに倍率と掛けた後の分量を渡す() {
        val contents = assertNotNull(RecipeCartContents().placed(mapoTofu(multiplier(2))))

        assertEquals(
            listOf(RecipeAdditionInput(mapoTofuId, multiplier(2), listOf(tofuInput(quantity(2)), porkInput(quantity(1))))),
            contents.toShoppingListAdditionInputs(),
        )
    }
}

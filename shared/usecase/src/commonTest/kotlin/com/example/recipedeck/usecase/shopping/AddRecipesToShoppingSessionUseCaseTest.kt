package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.item.FakeItemRepository
import com.example.recipedeck.usecase.multiplierOrFail
import com.example.recipedeck.usecase.notBlankStringOrFail
import com.example.recipedeck.usecase.quantityOrFail
import com.example.recipedeck.usecase.recipe.FakeRecipeRepository
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Instant

class AddRecipesToShoppingSessionUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val now = Instant.parse("2026-10-09T10:00:00Z")
    private val addRecipes = AddRecipesToShoppingSessionUseCase(
        PlanAddingRecipesToShoppingSessionUseCase(
            recipeRepository,
            itemRepository,
            shoppingSessionRepository,
            clock = object : Clock {
                override fun now() = this@AddRecipesToShoppingSessionUseCaseTest.now
            },
        ),
        shoppingSessionRepository,
    )

    private suspend fun addRecipe(recipeId: RecipeId, multiplier: Multiplier, ingredients: List<SessionIngredientInput>) =
        addRecipes(listOf(RecipeAdditionInput(recipeId, multiplier, ingredients)))

    private val tofu = Item(ItemId("item-tofu"), notBlankStringOrFail("豆腐"))
    private val greenOnion = Item(ItemId("item-green-onion"), notBlankStringOrFail("長ネギ"))

    private val mapoTofu = Recipe(
        id = RecipeId("recipe-mapo-tofu"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail("麻婆豆腐"),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(
            RecipeIngredient(tofu.id, amount = null),
        ),
    )

    private fun ingredient(
        item: ItemInput,
        quantity: Quantity? = null,
        unit: AmountUnit? = null,
        isExcluded: Boolean = false,
    ) = SessionIngredientInput(IngredientInput(item, quantity, QuantityNotation.FRACTION, unit), isExcluded)

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionが無ければ作ってRecipeを追加する() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        val result = addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1, 2),
            ingredients = listOf(ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1, 2), AmountUnit.PIECE)),
        )

        val saved = shoppingSessionRepository.savedSessions.single()
        val sessionRecipe = saved.recipes.single()
        assertEquals(persistentListOf(), assertIs<AddRecipesToShoppingSessionResult.Added>(result).matchedExistingItems)
        assertEquals(now, saved.createdAt)
        assertEquals(mapoTofu.id, sessionRecipe.sourceRecipeId)
        assertEquals("麻婆豆腐", sessionRecipe.recipeName.value)
        assertEquals(multiplierOrFail(1, 2), sessionRecipe.multiplier)
        assertEquals(tofu.displayName to tofu.id, saved.items.single().let { it.displayName to it.itemId })
        assertEquals(
            Amount(quantityOrFail(1, 2), QuantityNotation.FRACTION, AmountUnit.PIECE),
            sessionRecipe.ingredients.single().amount,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionがあればそこに追加する() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += listOf(tofu, greenOnion)
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(tofu.id))))
        val active = shoppingSessionRepository.savedSessions.single()

        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(greenOnion.id))))

        val saved = shoppingSessionRepository.savedSessions.last()
        assertEquals(active.id, saved.id)
        assertEquals(2, saved.recipes.size)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 追加したSession内のRecipeのIDを返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(tofu.id))))

        val result = addRecipe(mapoTofu.id, multiplierOrFail(2), listOf(ingredient(ItemInput.Selected(tofu.id))))

        val added = shoppingSessionRepository.savedSessions.last().recipes.single { it.multiplier == multiplierOrFail(2) }
        assertEquals(added.id, assertIs<AddRecipesToShoppingSessionResult.Added>(result).sessionRecipeIds.single())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを2回追加すると追加したときの倍率を持つ別々のSessionRecipeになる() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1))))

        addRecipe(mapoTofu.id, multiplierOrFail(1, 2), listOf(ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1, 2))))

        assertEquals(
            listOf(multiplierOrFail(1), multiplierOrFail(1, 2)),
            shoppingSessionRepository.savedSessions.last().recipes.map { it.multiplier },
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを2回追加しても同じItemのSessionItemを使い回す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1))))

        addRecipe(mapoTofu.id, multiplierOrFail(1, 2), listOf(ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1, 2))))

        val saved = shoppingSessionRepository.savedSessions.last()
        val sessionItem = saved.items.single()
        assertEquals(listOf(sessionItem.id, sessionItem.id), saved.recipes.map { it.ingredients.single().sessionItemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 除外した材料も除外した行として追加する() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += listOf(tofu, greenOnion)

        addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(
                ingredient(ItemInput.Selected(tofu.id)),
                ingredient(ItemInput.Selected(greenOnion.id), isExcluded = true),
            ),
        )

        val recipeIngredients = shoppingSessionRepository.savedSessions.single().recipes.single().ingredients
        assertEquals(listOf(false, true), recipeIngredients.map { it.isExcluded })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 新しい表示名が既存のItemと一致すれば既存のItemを指し寄せた分として返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += greenOnion

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Typed(" 長ネギ"))))

        assertEquals(
            listOf("長ネギ" to greenOnion.id),
            shoppingSessionRepository.savedSessions.single().items.map { it.displayName.value to it.itemId },
        )
        assertEquals(persistentListOf(greenOnion), assertIs<AddRecipesToShoppingSessionResult.Added>(result).matchedExistingItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 新しい表示名が既存のItemと一致しなければItemを作らずSession限定の品目にする() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += greenOnion

        val result = addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(ingredient(ItemInput.Typed("豆板醤 "), quantityOrFail(15), AmountUnit.GRAM)),
        )

        assertEquals(
            listOf("豆板醤" to null),
            shoppingSessionRepository.savedSessions.single().items.map { it.displayName.value to it.itemId },
        )
        assertEquals(listOf(greenOnion), itemRepository.savedItems)
        assertEquals(persistentListOf(), assertIs<AddRecipesToShoppingSessionResult.Added>(result).matchedExistingItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ既存のItemに複数の材料が寄っても寄せた分には1つだけ含める() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += greenOnion

        val result = addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(
                ingredient(ItemInput.Typed("長ネギ")),
                ingredient(ItemInput.Typed(" 長ネギ")),
                ingredient(ItemInput.Selected(greenOnion.id)),
            ),
        )

        assertEquals(persistentListOf(greenOnion), assertIs<AddRecipesToShoppingSessionResult.Added>(result).matchedExistingItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ表示名のSession限定の品目は1つにまとめる() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Typed("豆板醤"))))

        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Typed("豆板醤"))))

        val saved = shoppingSessionRepository.savedSessions.last()
        assertEquals("豆板醤" to null, saved.items.single().let { it.displayName.value to it.itemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選んだItemの表示名を追加したときのものとしてSessionに写す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += greenOnion
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(greenOnion.id))))
        itemRepository.savedItems -= greenOnion
        itemRepository.savedItems += greenOnion.copy(displayName = notBlankStringOrFail("白ネギ"))

        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(greenOnion.id))))

        val saved = shoppingSessionRepository.savedSessions.last()
        assertEquals(listOf("長ネギ", "白ネギ"), saved.items.map { it.displayName.value })
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 選んだItemが見つからなければその材料の位置を返して何も保存しない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        val result = addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(
                ingredient(ItemInput.Selected(tofu.id)),
                ingredient(ItemInput.Selected(ItemId("item-deleted"))),
            ),
        )

        assertEquals(AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists(additionIndex = 0, persistentListOf(1)), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示名も分量もない材料は追加しない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(ingredient(ItemInput.Typed(" ")), ingredient(ItemInput.Selected(tofu.id))),
        )

        assertEquals(1, shoppingSessionRepository.savedSessions.single().recipes.single().ingredients.size)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料が無くてもRecipeを追加できる() = runTest {
        recipeRepository.savedRecipes += mapoTofu

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(persistentListOf(), assertIs<AddRecipesToShoppingSessionResult.Added>(result).matchedExistingItems)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions.single().recipes.single().ingredients)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 表示名を求める材料の位置を返して何も保存しない() = runTest {
        recipeRepository.savedRecipes += mapoTofu

        val result = addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(
                ingredient(ItemInput.Selected(tofu.id)),
                ingredient(ItemInput.Typed(" "), quantityOrFail(1), AmountUnit.PIECE),
            ),
        )

        assertEquals(AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired(additionIndex = 0, persistentListOf(1)), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 下書きのRecipeは追加せずに失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu.copy(status = RecipeStatus.DRAFT)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipesToShoppingSessionResult.RecipeIsDraft(additionIndex = 0), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Recipeが無ければ追加せずに失敗を返す() = runTest {
        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipesToShoppingSessionResult.RecipeNoLongerExists(additionIndex = 0), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Recipeの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        recipeRepository.findFailure = RecipeRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipesToShoppingSessionResult.Unexpected(cause), result)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Itemの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先から読み込めない")
        itemRepository.findFailure = ItemRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipesToShoppingSessionResult.Unexpected(cause), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 進行中のSessionの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先から読み込めない")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipesToShoppingSessionResult.Unexpected(cause), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Sessionの保存に失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先に書き込めない")
        shoppingSessionRepository.saveFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipesToShoppingSessionResult.Unexpected(cause), result)
    }

    private val misoSoup = Recipe(
        id = RecipeId("recipe-miso-soup"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail("味噌汁"),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(RecipeIngredient(greenOnion.id, amount = null)),
    )

    private fun pieces(item: ItemInput, quantity: Quantity? = null) =
        SessionIngredientInput(IngredientInput(item, quantity, QuantityNotation.DECIMAL, AmountUnit.PIECE), isExcluded = false)

    private fun addition(recipe: Recipe, vararg ingredients: SessionIngredientInput, multiplier: Int = 1) =
        RecipeAdditionInput(recipe.id, multiplierOrFail(multiplier.toLong()), ingredients.toList())

    @Test
    @TestCase(Situation.NORMAL)
    fun 複数のRecipeを1回の保存でまとめて追加しそれぞれ別のSession内のRecipeにする() = runTest {
        recipeRepository.savedRecipes += listOf(mapoTofu, misoSoup)
        itemRepository.savedItems += listOf(tofu, greenOnion)

        val result = addRecipes(
            listOf(
                addition(mapoTofu, pieces(ItemInput.Selected(tofu.id), quantityOrFail(2)), multiplier = 2),
                addition(misoSoup, pieces(ItemInput.Selected(greenOnion.id), quantityOrFail(1))),
            ),
        )

        val saved = shoppingSessionRepository.savedSessions.single()
        assertEquals(now, saved.createdAt)
        assertEquals(listOf("麻婆豆腐", "味噌汁"), saved.recipes.map { it.recipeName.value })
        assertEquals(listOf(multiplierOrFail(2), multiplierOrFail(1)), saved.recipes.map { it.multiplier })
        assertEquals(saved.recipes.map { it.id }, assertIs<AddRecipesToShoppingSessionResult.Added>(result).sessionRecipeIds)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionがあればそこにまとめて追加する() = runTest {
        recipeRepository.savedRecipes += listOf(mapoTofu, misoSoup)
        itemRepository.savedItems += listOf(tofu, greenOnion)
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(pieces(ItemInput.Selected(tofu.id))))
        val active = shoppingSessionRepository.savedSessions.single()

        addRecipes(listOf(addition(misoSoup, pieces(ItemInput.Selected(greenOnion.id)))))

        val saved = shoppingSessionRepository.savedSessions.last()
        assertEquals(active.id, saved.id)
        assertEquals(listOf("麻婆豆腐", "味噌汁"), saved.recipes.map { it.recipeName.value })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ品目を持つRecipeをまとめて追加すると同じ品目を使い回す() = runTest {
        recipeRepository.savedRecipes += listOf(mapoTofu, misoSoup)
        itemRepository.savedItems += tofu

        addRecipes(
            listOf(
                addition(mapoTofu, pieces(ItemInput.Selected(tofu.id))),
                addition(misoSoup, pieces(ItemInput.Typed("豆腐"))),
            ),
        )

        val saved = shoppingSessionRepository.savedSessions.single()
        val sessionItem = saved.items.single()
        assertEquals(tofu.id, sessionItem.itemId)
        assertEquals(listOf(sessionItem.id, sessionItem.id), saved.recipes.map { it.ingredients.single().sessionItemId })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 追加するRecipeが無ければ何も読まず何も保存せずに追加したRecipeなしで返す() = runTest {
        recipeRepository.findFailure = RecipeRepositoryFailure.Unexpected(IllegalStateException("読まれないはず"))

        val result = addRecipes(emptyList())

        assertEquals(AddRecipesToShoppingSessionResult.Added(persistentListOf(), persistentListOf()), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 追加できないRecipeが1つでもあればその位置を返して何も保存しない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        val result = addRecipes(listOf(addition(mapoTofu, pieces(ItemInput.Selected(tofu.id))), addition(misoSoup)))

        assertEquals(AddRecipesToShoppingSessionResult.RecipeNoLongerExists(additionIndex = 1), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 下書きのRecipeがあればその位置を返して何も保存しない() = runTest {
        val draft = mapoTofu.copy(id = RecipeId("recipe-draft"), status = RecipeStatus.DRAFT)
        recipeRepository.savedRecipes += listOf(mapoTofu, draft)

        val result = addRecipes(listOf(addition(mapoTofu), addition(draft)))

        assertEquals(AddRecipesToShoppingSessionResult.RecipeIsDraft(additionIndex = 1), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 選んだItemが見つからない材料があればその位置を返して何も保存しない() = runTest {
        recipeRepository.savedRecipes += listOf(mapoTofu, misoSoup)
        itemRepository.savedItems += tofu

        val result = addRecipes(
            listOf(
                addition(mapoTofu, pieces(ItemInput.Selected(tofu.id))),
                addition(misoSoup, pieces(ItemInput.Selected(greenOnion.id))),
            ),
        )

        assertEquals(AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists(additionIndex = 1, persistentListOf(0)), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 表示名がなく分量がある材料があればその位置を返して何も保存しない() = runTest {
        recipeRepository.savedRecipes += listOf(mapoTofu, misoSoup)

        val result = addRecipes(listOf(addition(mapoTofu), addition(misoSoup, pieces(ItemInput.Typed(" "), quantityOrFail(1)))))

        assertEquals(AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired(additionIndex = 1, persistentListOf(0)), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }
}

package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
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
import com.example.recipedeck.domain.shopping.SessionState
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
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

class AddRecipeToShoppingSessionUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val now = Instant.parse("2026-10-09T10:00:00Z")
    private val addRecipe = AddRecipeToShoppingSessionUseCase(
        recipeRepository,
        itemRepository,
        shoppingSessionRepository,
        clock = object : Clock {
            override fun now() = this@AddRecipeToShoppingSessionUseCaseTest.now
        },
    )

    private val tofu = Item(ItemId("item-tofu"), notBlankStringOrFail("豆腐"))
    private val greenOnion = Item(ItemId("item-green-onion"), notBlankStringOrFail("長ネギ"))

    private val mapoTofu = Recipe(
        id = RecipeId("recipe-mapo-tofu"),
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
        assertEquals(AddRecipeToShoppingSessionResult.Added(shoppingSessionRepository.savedSessions.last().recipes.last().id, persistentListOf()), result)
        assertEquals(SessionState.Active, saved.state)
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
    fun 追加したSession内のRecipeのIDを返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(tofu.id))))

        val result = addRecipe(mapoTofu.id, multiplierOrFail(2), listOf(ingredient(ItemInput.Selected(tofu.id))))

        val added = shoppingSessionRepository.savedSessions.last().recipes.single { it.multiplier == multiplierOrFail(2) }
        assertEquals(added.id, assertIs<AddRecipeToShoppingSessionResult.Added>(result).sessionRecipeId)
    }

    @Test
    fun 同じRecipeを2回追加すると別々のSessionRecipeになり同じItemのSessionItemを使い回す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1))))

        addRecipe(mapoTofu.id, multiplierOrFail(1, 2), listOf(ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1, 2))))

        val saved = shoppingSessionRepository.savedSessions.last()
        val sessionItem = saved.items.single()
        assertEquals(listOf(multiplierOrFail(1), multiplierOrFail(1, 2)), saved.recipes.map { it.multiplier })
        assertEquals(listOf(sessionItem.id, sessionItem.id), saved.recipes.map { it.ingredients.single().sessionItemId })
    }

    @Test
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
    fun 新しい表示名は既存のItemと一致すれば既存のItemを指し一致しなければSession限定の品目になる() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += greenOnion

        val result = addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(
                ingredient(ItemInput.Typed(" 長ネギ")),
                ingredient(ItemInput.Typed("豆板醤 "), quantityOrFail(15), AmountUnit.GRAM),
            ),
        )

        assertEquals(
            listOf("長ネギ" to greenOnion.id, "豆板醤" to null),
            shoppingSessionRepository.savedSessions.single().items.map { it.displayName.value to it.itemId },
        )
        assertEquals(listOf(greenOnion), itemRepository.savedItems)
        assertEquals(AddRecipeToShoppingSessionResult.Added(shoppingSessionRepository.savedSessions.last().recipes.last().id, persistentListOf(greenOnion)), result)
    }

    @Test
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

        assertEquals(AddRecipeToShoppingSessionResult.Added(shoppingSessionRepository.savedSessions.last().recipes.last().id, persistentListOf(greenOnion)), result)
    }

    @Test
    fun 同じ表示名のSession限定の品目は1つにまとめる() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Typed("豆板醤"))))

        addRecipe(mapoTofu.id, multiplierOrFail(1), listOf(ingredient(ItemInput.Typed("豆板醤"))))

        val saved = shoppingSessionRepository.savedSessions.last()
        assertEquals("豆板醤" to null, saved.items.single().let { it.displayName.value to it.itemId })
    }

    @Test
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

        assertEquals(AddRecipeToShoppingSessionResult.SelectedItemNoLongerExists(persistentListOf(1)), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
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
    fun 材料が無くてもRecipeを追加できる() = runTest {
        recipeRepository.savedRecipes += mapoTofu

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipeToShoppingSessionResult.Added(shoppingSessionRepository.savedSessions.last().recipes.last().id, persistentListOf()), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions.single().recipes.single().ingredients)
    }

    @Test
    fun 不正な材料の位置を返して何も保存しない() = runTest {
        recipeRepository.savedRecipes += mapoTofu

        val result = addRecipe(
            recipeId = mapoTofu.id,
            multiplier = multiplierOrFail(1),
            ingredients = listOf(
                ingredient(ItemInput.Selected(tofu.id)),
                ingredient(ItemInput.Typed(" "), quantityOrFail(1), AmountUnit.PIECE),
            ),
        )

        assertEquals(AddRecipeToShoppingSessionResult.IngredientDisplayNameRequired(persistentListOf(1)), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun 下書きのRecipeは追加せずに失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu.copy(status = RecipeStatus.DRAFT)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipeToShoppingSessionResult.RecipeIsDraft, result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun Recipeが無ければ追加せずに失敗を返す() = runTest {
        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipeToShoppingSessionResult.RecipeNoLongerExists, result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun Recipeの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        recipeRepository.findFailure = RecipeRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipeToShoppingSessionResult.Unexpected(cause), result)
    }

    @Test
    fun Itemの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先から読み込めない")
        itemRepository.findFailure = ItemRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipeToShoppingSessionResult.Unexpected(cause), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun 進行中のSessionの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先から読み込めない")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipeToShoppingSessionResult.Unexpected(cause), result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun Sessionの保存に失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先に書き込めない")
        shoppingSessionRepository.saveFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = addRecipe(mapoTofu.id, multiplierOrFail(1), emptyList())

        assertEquals(AddRecipeToShoppingSessionResult.Unexpected(cause), result)
    }
}

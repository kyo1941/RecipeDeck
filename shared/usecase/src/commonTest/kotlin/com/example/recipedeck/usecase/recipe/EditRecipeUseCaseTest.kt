package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.TransactionRunnerFailure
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
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.FakeTransactionRunner
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.item.FakeItemRepository
import com.example.recipedeck.usecase.notBlankStringOrFail
import com.example.recipedeck.usecase.quantityOrFail
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class EditRecipeUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val transactionRunner = FakeTransactionRunner()
    private val editRecipe = EditRecipeUseCase(recipeRepository, itemRepository, transactionRunner)

    private val groundMeat = Item(ItemId("item-1"), notBlankStringOrFail("ひき肉"))
    private val tofu = Item(ItemId("item-2"), notBlankStringOrFail("豆腐"))

    private val recipe = Recipe(
        id = RecipeId("recipe-1"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail("麻婆豆腐"),
        status = RecipeStatus.DRAFT,
        photoRef = "photo-1",
        memo = null,
        ingredients = persistentListOf(
            RecipeIngredient(itemId = groundMeat.id, amount = null),
        ),
    )

    private fun ingredient(
        item: ItemInput,
        quantity: Quantity? = null,
        unit: AmountUnit? = null,
    ) = IngredientInput(item, quantity, QuantityNotation.FRACTION, unit)

    @Test
    @TestCase(Situation.NORMAL)
    fun 指定された名前と状態とメモでRecipeを更新する() = runTest {
        recipeRepository.savedRecipes += recipe

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐（辛口）",
            status = RecipeStatus.READY,
            memo = "花椒を多めに",
            ingredients = emptyList(),
        )

        assertEquals(EditRecipeResult.Saved(persistentListOf()), result)
        val saved = recipeRepository.savedRecipes.last()
        assertEquals("麻婆豆腐（辛口）", saved.name.value)
        assertEquals(RecipeStatus.READY, saved.status)
        assertEquals("花椒を多めに", saved.memo?.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 作成日時と写真は変えずに保存する() = runTest {
        recipeRepository.savedRecipes += recipe

        editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐（辛口）",
            status = RecipeStatus.READY,
            memo = "",
            ingredients = emptyList(),
        )

        val saved = recipeRepository.savedRecipes.last()
        assertEquals(recipe.id, saved.id)
        assertEquals(recipe.createdAt, saved.createdAt)
        assertEquals(recipe.photoRef, saved.photoRef)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料を入力の内容で置き換える() = runTest {
        recipeRepository.savedRecipes += recipe
        itemRepository.savedItems += listOf(groundMeat, tofu)

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = listOf(
                ingredient(ItemInput.Selected(tofu.id), quantityOrFail(1), AmountUnit.PIECE),
                ingredient(ItemInput.Typed("長ネギ")),
                ingredient(ItemInput.Typed(" ひき肉")),
            ),
        )

        val created = itemRepository.savedItems.single { it.displayName.value == "長ネギ" }
        val ingredients = recipeRepository.savedRecipes.last().ingredients
        assertEquals(EditRecipeResult.Saved(persistentListOf(groundMeat)), result)
        assertEquals(listOf(tofu.id, created.id, groundMeat.id), ingredients.map { it.itemId })
        assertEquals(
            listOf(Amount(quantityOrFail(1), QuantityNotation.FRACTION, AmountUnit.PIECE), null, null),
            ingredients.map { it.amount },
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前とメモの前後の空白を除いて保存する() = runTest {
        recipeRepository.savedRecipes += recipe

        editRecipe(
            recipeId = recipe.id,
            name = "　麻婆豆腐 \n",
            status = RecipeStatus.DRAFT,
            memo = " 花椒を多めに\n",
            ingredients = emptyList(),
        )

        val saved = recipeRepository.savedRecipes.last()
        assertEquals("麻婆豆腐", saved.name.value)
        assertEquals("花椒を多めに", saved.memo?.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun メモが空白だけならメモなしとして保存する() = runTest {
        recipeRepository.savedRecipes += recipe.copy(memo = notBlankStringOrFail("花椒を多めに"))

        editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = " 　\n",
            ingredients = emptyList(),
        )

        assertNull(recipeRepository.savedRecipes.last().memo)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 名前が空白だけなら保存せずに失敗を返す() = runTest {
        recipeRepository.savedRecipes += recipe

        val result = editRecipe(
            recipeId = recipe.id,
            name = " 　\n",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = emptyList(),
        )

        assertEquals(EditRecipeResult.NameRequired, result)
        assertEquals(listOf(recipe), recipeRepository.savedRecipes)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 表示名を求める材料の位置を返して何も保存しない() = runTest {
        recipeRepository.savedRecipes += recipe

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = listOf(
                ingredient(ItemInput.Typed("長ネギ")),
                ingredient(ItemInput.Typed(" "), quantityOrFail(1), AmountUnit.PIECE),
            ),
        )

        assertEquals(EditRecipeResult.IngredientDisplayNameRequired(persistentListOf(1)), result)
        assertEquals(emptyList(), itemRepository.savedItems)
        assertEquals(listOf(recipe), recipeRepository.savedRecipes)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Recipeが無ければ保存せずに失敗を返す() = runTest {
        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = emptyList(),
        )

        assertEquals(EditRecipeResult.RecipeNoLongerExists, result)
        assertEquals(emptyList(), recipeRepository.savedRecipes)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Recipeの読み込みに失敗したら取り消して原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        recipeRepository.findFailure = RecipeRepositoryFailure.Unexpected(cause)

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = emptyList(),
        )

        assertEquals(EditRecipeResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Itemの読み込みに失敗したら取り消して原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += recipe
        val cause = IllegalStateException("保存先から読み込めない")
        itemRepository.findFailure = ItemRepositoryFailure.Unexpected(cause)

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = listOf(ingredient(ItemInput.Typed("長ネギ"))),
        )

        assertEquals(EditRecipeResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
        assertEquals(listOf(recipe), recipeRepository.savedRecipes)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Itemの保存に失敗したら取り消して原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += recipe
        val cause = IllegalStateException("保存先に書き込めない")
        itemRepository.saveFailure = ItemRepositoryFailure.Unexpected(cause)

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = listOf(ingredient(ItemInput.Typed("長ネギ"))),
        )

        assertEquals(EditRecipeResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
        assertEquals(listOf(recipe), recipeRepository.savedRecipes)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Recipeの保存に失敗したら取り消して原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += recipe
        val cause = IllegalStateException("保存先に書き込めない")
        recipeRepository.saveFailure = RecipeRepositoryFailure.Unexpected(cause)

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = listOf(ingredient(ItemInput.Typed("長ネギ"))),
        )

        assertEquals(EditRecipeResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun トランザクションが失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += recipe
        val cause = IllegalStateException("データベースを開けない")
        transactionRunner.runFailure = TransactionRunnerFailure.Unexpected(cause)

        val result = editRecipe(
            recipeId = recipe.id,
            name = "麻婆豆腐",
            status = RecipeStatus.DRAFT,
            memo = "",
            ingredients = listOf(ingredient(ItemInput.Typed("長ネギ"))),
        )

        assertEquals(EditRecipeResult.Unexpected(cause), result)
    }
}

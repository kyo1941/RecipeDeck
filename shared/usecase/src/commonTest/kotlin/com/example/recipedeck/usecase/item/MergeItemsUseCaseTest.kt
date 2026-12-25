package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.TransactionRunnerFailure
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.AddedRecipe
import com.example.recipedeck.domain.shopping.AddedRecipeIngredient
import com.example.recipedeck.domain.shopping.ShoppingSession
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.FakeTransactionRunner
import com.example.recipedeck.usecase.notBlankStringOrFail
import com.example.recipedeck.usecase.recipe.FakeRecipeRepository
import com.example.recipedeck.usecase.shopping.FakeShoppingSessionRepository
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class MergeItemsUseCaseTest {
    private val misspelledOnion = Item(ItemId("item-misspelled-onion"), notBlankStringOrFail("玉ねき"))
    private val onion = Item(ItemId("item-onion"), notBlankStringOrFail("玉ねぎ"))
    private val tofu = Item(ItemId("item-tofu"), notBlankStringOrFail("豆腐"))

    private val itemRepository = FakeItemRepository().apply { savedItems += listOf(misspelledOnion, onion, tofu) }
    private val recipeRepository = FakeRecipeRepository()
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val transactionRunner = FakeTransactionRunner()
    private val mergeItems = MergeItemsUseCase(itemRepository, recipeRepository, shoppingSessionRepository, transactionRunner)

    private fun recipe(id: String, item: Item) = Recipe(
        id = RecipeId(id),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail("味噌汁"),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(RecipeIngredient(item.id, null)),
    )

    private fun sessionWith(item: Item) = assertNotNull(
        ShoppingSession.createWithRecipes(
            Instant.parse("2026-10-04T10:00:00Z"),
            listOf(
                AddedRecipe(
                    sourceRecipeId = RecipeId("recipe-1"),
                    recipeName = notBlankStringOrFail("味噌汁"),
                    multiplier = assertNotNull(Multiplier.of(1)),
                    ingredients = listOf(AddedRecipeIngredient(item.displayName, item.id, amount = null, isExcluded = false)),
                ),
            ),
        ),
    ).session

    @Test
    @TestCase(Situation.NORMAL)
    fun まとめられるItemを使うすべてのRecipeを付け替えてからItemを消す() = runTest {
        recipeRepository.savedRecipes += listOf(recipe("recipe-1", misspelledOnion), recipe("recipe-2", misspelledOnion), recipe("recipe-3", tofu))

        val result = mergeItems(itemIdToRemove = misspelledOnion.id, itemIdToKeep = onion.id)

        assertEquals(MergeItemsResult.Merged, result)
        assertEquals(
            listOf(recipe("recipe-1", onion), recipe("recipe-2", onion), recipe("recipe-3", tofu)),
            recipeRepository.savedRecipes.associateBy { it.id }.values.toList(),
        )
        assertEquals(listOf(onion, tofu), itemRepository.savedItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionは表示名を変えずにItemへのつながりだけを付け替える() = runTest {
        shoppingSessionRepository.savedSessions += sessionWith(misspelledOnion)

        mergeItems(itemIdToRemove = misspelledOnion.id, itemIdToKeep = onion.id)

        val sessionItem = shoppingSessionRepository.savedSessions.last().items.single()
        assertEquals(misspelledOnion.displayName, sessionItem.displayName)
        assertEquals(onion.id, sessionItem.itemId)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun まとめられるItemがSessionになければSessionを保存しない() = runTest {
        shoppingSessionRepository.savedSessions += sessionWith(tofu)

        assertEquals(MergeItemsResult.Merged, mergeItems(misspelledOnion.id, onion.id))

        assertEquals(1, shoppingSessionRepository.savedSessions.size)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 同じItemどうしなら何も変えずにそのことを返す() = runTest {
        assertEquals(MergeItemsResult.SameItem, mergeItems(onion.id, onion.id))
        assertEquals(listOf(misspelledOnion, onion, tofu), itemRepository.savedItems)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun どちらかのItemがもうなければ取り消してそのことを返す() = runTest {
        val missing = ItemId("item-missing")

        assertEquals(MergeItemsResult.ItemNoLongerExists, mergeItems(misspelledOnion.id, missing))
        assertEquals(MergeItemsResult.ItemNoLongerExists, mergeItems(missing, onion.id))
        assertTrue(transactionRunner.rolledBack)
        assertEquals(listOf(misspelledOnion, onion, tofu), itemRepository.savedItems)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Recipeの保存に失敗したら取り消して原因を返す() = runTest {
        val cause = IllegalStateException("保存先に書き込めない")
        recipeRepository.savedRecipes += recipe("recipe-1", misspelledOnion)
        recipeRepository.saveFailure = RecipeRepositoryFailure.Unexpected(cause)

        assertEquals(MergeItemsResult.Unexpected(cause), mergeItems(misspelledOnion.id, onion.id))
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Sessionの保存に失敗したら取り消して原因を返す() = runTest {
        val cause = IllegalStateException("保存先に書き込めない")
        shoppingSessionRepository.savedSessions += sessionWith(misspelledOnion)
        shoppingSessionRepository.saveFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        assertEquals(MergeItemsResult.Unexpected(cause), mergeItems(misspelledOnion.id, onion.id))
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Itemの削除に失敗したら取り消して原因を返す() = runTest {
        val cause = IllegalStateException("保存先に書き込めない")
        itemRepository.deleteFailure = ItemRepositoryFailure.Unexpected(cause)

        assertEquals(MergeItemsResult.Unexpected(cause), mergeItems(misspelledOnion.id, onion.id))
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun トランザクションを始められなければ原因を返す() = runTest {
        val cause = IllegalStateException("データベースを開けない")
        transactionRunner.runFailure = TransactionRunnerFailure.Unexpected(cause)

        assertEquals(MergeItemsResult.Unexpected(cause), mergeItems(misspelledOnion.id, onion.id))
    }
}

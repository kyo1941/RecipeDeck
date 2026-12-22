package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.TransactionRunnerFailure
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.AddedRecipeIngredient
import com.example.recipedeck.domain.shopping.PurchaseRecordRepositoryFailure
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingSession
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
import com.example.recipedeck.usecase.FakeTransactionRunner
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class UndoAddingRecipesToShoppingSessionUseCaseTest {
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val purchaseRecordRepository = FakePurchaseRecordRepository()
    private val transactionRunner = FakeTransactionRunner()
    private val useCase = UndoAddingRecipesToShoppingSessionUseCase(
        shoppingSessionRepository = shoppingSessionRepository,
        purchaseRecordRepository = purchaseRecordRepository,
        transactionRunner = transactionRunner,
    )

    private val createdAt = Instant.parse("2026-10-04T10:00:00Z")
    private val greenOnionId = ItemId("green-onion")

    private fun ingredient(displayName: String, itemId: ItemId? = null) =
        AddedRecipeIngredient(notBlankStringOrFail(displayName), itemId, amount = null, isExcluded = false)

    private fun sessionWithRecipe(recipeId: String, name: String, vararg ingredients: AddedRecipeIngredient) =
        ShoppingSession.createWithRecipe(createdAt, RecipeId(recipeId), notBlankStringOrFail(name), assertNotNull(Multiplier.of(1)), ingredients.toList())

    private fun ShoppingSession.addRecipe(recipeId: String, name: String, vararg ingredients: AddedRecipeIngredient) =
        withAddedRecipe(RecipeId(recipeId), notBlankStringOrFail(name), assertNotNull(Multiplier.of(1)), ingredients.toList())

    @Test
    fun 空の一覧を渡したら何も読まず書かずに完了を返す() = runTest {
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(IllegalStateException())

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Undone, useCase(emptyList()))
        assertTrue(shoppingSessionRepository.savedSessions.isEmpty())
        assertTrue(shoppingSessionRepository.deletedSessionIds.isEmpty())
    }

    @Test
    fun 進行中のSessionがなければNoActiveSessionを返す() = runTest {
        assertEquals(
            UndoAddingRecipesToShoppingSessionResult.NoActiveSession,
            useCase(listOf(SessionRecipeId("session-recipe-1"))),
        )
        assertFalse(transactionRunner.rolledBack)
    }

    @Test
    fun 指定したRecipeが1つでもSessionになければ何も変えずSessionRecipeNoLongerExistsを返す() = runTest {
        val added = sessionWithRecipe("recipe-1", "麻婆豆腐", ingredient("長ネギ", greenOnionId))
        shoppingSessionRepository.save(added.session)
        val sourceId = added.session.recipes.single().ingredients.single().id
        purchaseRecordRepository.purchasedSourceIds[added.session.id] = setOf(sourceId)

        val result = useCase(listOf(added.sessionRecipeId, SessionRecipeId("missing")))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.SessionRecipeNoLongerExists, result)
        assertEquals(1, shoppingSessionRepository.savedSessions.size)
        assertTrue(shoppingSessionRepository.deletedSessionIds.isEmpty())
        assertEquals(setOf(sourceId), purchaseRecordRepository.purchasedSourceIds[added.session.id])
        assertFalse(transactionRunner.rolledBack)
    }

    @Test
    fun 残るRecipeがあるときは外したRecipeの購入記録を消し残りのSessionを保存する() = runTest {
        val first = sessionWithRecipe("recipe-1", "麻婆豆腐", ingredient("長ネギ", greenOnionId))
        val second = first.session.addRecipe("recipe-2", "炒飯", ingredient("長ネギ", greenOnionId), ingredient("卵"))
        val third = second.session.addRecipe("recipe-3", "味噌汁", ingredient("豆腐"))
        shoppingSessionRepository.save(third.session)
        val keptSourceId = third.session.recipes[0].ingredients.single().id
        val removedSourceIds = third.session.recipes.drop(1).flatMap { recipe -> recipe.ingredients.map { it.id } }.toSet()
        purchaseRecordRepository.purchasedSourceIds[third.session.id] = removedSourceIds + keptSourceId

        val result = useCase(listOf(second.sessionRecipeId, third.sessionRecipeId))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Undone, result)
        assertEquals(first.session, shoppingSessionRepository.savedSessions.last())
        assertEquals(2, shoppingSessionRepository.savedSessions.size)
        assertTrue(shoppingSessionRepository.deletedSessionIds.isEmpty())
        assertEquals(setOf(keptSourceId), purchaseRecordRepository.purchasedSourceIds[third.session.id])
        assertFalse(transactionRunner.rolledBack)
    }

    @Test
    fun 全てのRecipeを外して空になったときは購入記録を消してSessionごと削除する() = runTest {
        val first = sessionWithRecipe("recipe-1", "麻婆豆腐", ingredient("長ネギ", greenOnionId))
        val second = first.session.addRecipe("recipe-2", "炒飯", ingredient("卵"))
        shoppingSessionRepository.save(second.session)
        val allSourceIds = second.session.recipes.flatMap { recipe -> recipe.ingredients.map { it.id } }.toSet()
        purchaseRecordRepository.purchasedSourceIds[second.session.id] = allSourceIds

        val result = useCase(listOf(first.sessionRecipeId, second.sessionRecipeId))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Undone, result)
        assertEquals(listOf(second.session.id), shoppingSessionRepository.deletedSessionIds)
        assertTrue(shoppingSessionRepository.savedSessions.isEmpty())
        assertEquals(emptySet(), purchaseRecordRepository.purchasedSourceIds[second.session.id])
        assertFalse(transactionRunner.rolledBack)
    }

    @Test
    fun 材料のないRecipeだけを外して空になったときは購入記録に触れずSessionを削除する() = runTest {
        val added = sessionWithRecipe("recipe-1", "麻婆豆腐")
        shoppingSessionRepository.save(added.session)
        purchaseRecordRepository.recordFailure = PurchaseRecordRepositoryFailure.Unexpected(IllegalStateException())

        val result = useCase(listOf(added.sessionRecipeId))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Undone, result)
        assertEquals(listOf(added.session.id), shoppingSessionRepository.deletedSessionIds)
    }

    @Test
    fun Sessionの読み込みに失敗したらロールバックしてUnexpectedを返す() = runTest {
        val cause = IllegalStateException("read failed")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = useCase(listOf(SessionRecipeId("session-recipe-1")))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    fun 購入記録の削除に失敗したらロールバックしてUnexpectedを返す() = runTest {
        val added = sessionWithRecipe("recipe-1", "麻婆豆腐", ingredient("長ネギ", greenOnionId))
        shoppingSessionRepository.save(added.session)
        val cause = IllegalStateException("record failed")
        purchaseRecordRepository.recordFailure = PurchaseRecordRepositoryFailure.Unexpected(cause)

        val result = useCase(listOf(added.sessionRecipeId))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
        assertTrue(shoppingSessionRepository.deletedSessionIds.isEmpty())
    }

    @Test
    fun Sessionの保存に失敗したらロールバックしてUnexpectedを返す() = runTest {
        val first = sessionWithRecipe("recipe-1", "麻婆豆腐", ingredient("長ネギ", greenOnionId))
        val second = first.session.addRecipe("recipe-2", "炒飯", ingredient("卵"))
        shoppingSessionRepository.save(second.session)
        val cause = IllegalStateException("save failed")
        shoppingSessionRepository.saveFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = useCase(listOf(second.sessionRecipeId))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    fun Sessionの削除に失敗したらロールバックしてUnexpectedを返す() = runTest {
        val added = sessionWithRecipe("recipe-1", "麻婆豆腐", ingredient("長ネギ", greenOnionId))
        shoppingSessionRepository.save(added.session)
        val cause = IllegalStateException("delete failed")
        shoppingSessionRepository.deleteFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = useCase(listOf(added.sessionRecipeId))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Unexpected(cause), result)
        assertTrue(transactionRunner.rolledBack)
    }

    @Test
    fun トランザクションの実行に失敗したらUnexpectedを返す() = runTest {
        val cause = IllegalStateException("tx failed")
        transactionRunner.runFailure = TransactionRunnerFailure.Unexpected(cause)

        val result = useCase(listOf(SessionRecipeId("session-recipe-1")))

        assertEquals(UndoAddingRecipesToShoppingSessionResult.Unexpected(cause), result)
    }
}

package com.example.recipedeck.data.shopping

import com.example.recipedeck.data.RoomTransactionRunner
import com.example.recipedeck.data.notBlankStringOrFail
import com.example.recipedeck.data.recipe.amountOrFail
import com.example.recipedeck.data.runTestWithRecipeDeckFileDatabase
import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.AddedRecipeIngredient
import com.example.recipedeck.domain.shopping.ShoppingSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

class RoomShoppingSessionRepositoryTransactionTest {
    private val createdAt = Instant.parse("2026-10-29T10:00:00.123Z")

    private fun sessionWithMapoTofu(): ShoppingSession = ShoppingSession.createWithRecipe(
        createdAt,
        RecipeId("recipe-mapo-tofu"),
        notBlankStringOrFail("麻婆豆腐"),
        assertNotNull(Multiplier.of(1)),
        listOf(
            AddedRecipeIngredient(
                notBlankStringOrFail("長ネギ"),
                ItemId("item-green-onion"),
                amountOrFail(1, 2, QuantityNotation.FRACTION, AmountUnit.PIECE),
                isExcluded = false,
            ),
        ),
    ).session

    @Test
    fun 同じトランザクションで購入の記録を消してからSessionを消せる() = runTestWithRecipeDeckFileDatabase { database ->
        val sessionRepository = RoomShoppingSessionRepository(database)
        val purchaseRecordRepository = RoomPurchaseRecordRepository(database)
        val session = sessionWithMapoTofu()
        val purchased = session.recipes.single().ingredients.map { it.id }.toSet()
        sessionRepository.save(session)
        purchaseRecordRepository.record(session.id, purchased, isPurchased = true)

        val result = RoomTransactionRunner(database).run {
            purchaseRecordRepository.record(session.id, purchased, isPurchased = false)
            sessionRepository.delete(session.id)
        }

        assertEquals(Outcome.Success(Outcome.Success(Unit)), result)
        assertEquals(Outcome.Success(null), sessionRepository.findActive())
        assertEquals(Outcome.Success(emptySet()), purchaseRecordRepository.findPurchasedSourceIds(session.id))
    }

    @Test
    fun 取り消すと購入の記録もSessionも残る() = runTestWithRecipeDeckFileDatabase { database ->
        val sessionRepository = RoomShoppingSessionRepository(database)
        val purchaseRecordRepository = RoomPurchaseRecordRepository(database)
        val session = sessionWithMapoTofu()
        val purchased = session.recipes.single().ingredients.map { it.id }.toSet()
        sessionRepository.save(session)
        purchaseRecordRepository.record(session.id, purchased, isPurchased = true)

        RoomTransactionRunner(database).run {
            purchaseRecordRepository.record(session.id, purchased, isPurchased = false)
            sessionRepository.delete(session.id)
            rollback(Unit)
        }

        assertEquals(Outcome.Success(session), sessionRepository.findActive())
        assertEquals(Outcome.Success(purchased), purchaseRecordRepository.findPurchasedSourceIds(session.id))
    }
}

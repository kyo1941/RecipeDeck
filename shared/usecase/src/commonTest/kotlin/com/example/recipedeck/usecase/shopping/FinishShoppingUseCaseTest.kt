package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.AddedRecipe
import com.example.recipedeck.domain.shopping.ShoppingSession
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.multiplierOrFail
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

class FinishShoppingUseCaseTest {
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val finishShopping = FinishShoppingUseCase(shoppingSessionRepository)

    private val session = assertNotNull(
        ShoppingSession.createWithRecipes(
            createdAt = Instant.parse("2026-12-22T10:00:00Z"),
            listOf(
                AddedRecipe(
                    sourceRecipeId = RecipeId("recipe-mapo-tofu"),
                    recipeName = notBlankStringOrFail("麻婆豆腐"),
                    multiplier = multiplierOrFail(1),
                    ingredients = emptyList(),
                ),
            ),
        ),
    ).session

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionを削除する() = runTest {
        shoppingSessionRepository.save(session)

        assertEquals(FinishShoppingResult.Finished, finishShopping())
        assertEquals(listOf(session.id), shoppingSessionRepository.deletedSessionIds)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 進行中のSessionがなければそのことを返す() = runTest {
        assertEquals(FinishShoppingResult.NoActiveSession, finishShopping())
        assertEquals(emptyList(), shoppingSessionRepository.deletedSessionIds)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Sessionを読めなければ原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        assertEquals(FinishShoppingResult.Unexpected(cause), finishShopping())
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Sessionを削除できなければ原因を持った予期しない失敗を返す() = runTest {
        shoppingSessionRepository.save(session)
        val cause = IllegalStateException("保存先に書き込めない")
        shoppingSessionRepository.deleteFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        assertEquals(FinishShoppingResult.Unexpected(cause), finishShopping())
        assertEquals(listOf(session), shoppingSessionRepository.savedSessions)
    }
}

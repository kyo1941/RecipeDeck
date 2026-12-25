package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.AddedRecipe
import com.example.recipedeck.domain.shopping.AddedRecipeIngredient
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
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

class MarkShoppingListItemSourcesExcludedUseCaseTest {
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val markSourcesExcluded = MarkShoppingListItemSourcesExcludedUseCase(shoppingSessionRepository)

    private fun savedSession(): ShoppingSession {
        val ingredients = listOf("長ネギ", "豆腐").map { AddedRecipeIngredient(notBlankStringOrFail(it), itemId = null, amount = null, isExcluded = false) }
        val recipe = AddedRecipe(RecipeId("mapo-tofu"), notBlankStringOrFail("麻婆豆腐"), multiplierOrFail(1), ingredients)
        return assertNotNull(ShoppingSession.createWithRecipes(Instant.parse("2026-10-14T10:00:00Z"), listOf(recipe))).session
            .also { shoppingSessionRepository.savedSessions += it }
    }

    private val ShoppingSession.sourceIds: List<ShoppingListItemSourceId>
        get() = recipes.single().ingredients.map { it.id }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回は不要にした内訳をSessionに保存する() = runTest {
        val greenOnionSource = savedSession().sourceIds.first()

        val result = markSourcesExcluded(setOf(greenOnionSource), isExcluded = true)

        assertEquals(MarkShoppingListItemSourcesExcludedResult.Marked(setOf(greenOnionSource)), result)
        assertEquals(listOf(true, false), shoppingSessionRepository.savedSessions.last().recipes.single().ingredients.map { it.isExcluded })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回は不要にした内訳を戻すと元のSessionを保存する() = runTest {
        val session = savedSession()
        val greenOnionSource = session.sourceIds.first()
        markSourcesExcluded(setOf(greenOnionSource), isExcluded = true)

        val result = markSourcesExcluded(setOf(greenOnionSource), isExcluded = false)

        assertEquals(MarkShoppingListItemSourcesExcludedResult.Marked(setOf(greenOnionSource)), result)
        assertEquals(session, shoppingSessionRepository.savedSessions.last())
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 進行中のSessionが無ければそのことを返す() = runTest {
        val result = markSourcesExcluded(setOf(ShoppingListItemSourceId("green-onion")), isExcluded = true)

        assertEquals(MarkShoppingListItemSourcesExcludedResult.NoActiveSession, result)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 内訳が進行中のSessionに無ければ何も保存せずにそのことを返す() = runTest {
        val session = savedSession()

        val result = markSourcesExcluded(setOf(session.sourceIds.first(), ShoppingListItemSourceId("not-in-session")), isExcluded = true)

        assertEquals(MarkShoppingListItemSourcesExcludedResult.SourceNoLongerExists, result)
        assertEquals(listOf(session), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = markSourcesExcluded(setOf(ShoppingListItemSourceId("green-onion")), isExcluded = true)

        assertEquals(MarkShoppingListItemSourcesExcludedResult.Unexpected(cause), result)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 保存に失敗したら原因を持った予期しない失敗を返す() = runTest {
        val session = savedSession()
        val cause = IllegalStateException("保存先に書き込めない")
        shoppingSessionRepository.saveFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        assertEquals(MarkShoppingListItemSourcesExcludedResult.Unexpected(cause), markSourcesExcluded(session.sourceIds.toSet(), isExcluded = true))
    }
}

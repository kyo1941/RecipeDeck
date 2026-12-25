package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.AddedRecipe
import com.example.recipedeck.domain.shopping.AddedRecipeIngredient
import com.example.recipedeck.domain.shopping.PurchaseRecordRepositoryFailure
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

class MarkShoppingListItemPurchasedUseCaseTest {
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val purchaseRecordRepository = FakePurchaseRecordRepository()
    private val markShoppingListItemPurchased = MarkShoppingListItemPurchasedUseCase(shoppingSessionRepository, purchaseRecordRepository)
    private val greenOnion = notBlankStringOrFail("長ネギ")
    private val tofu = notBlankStringOrFail("豆腐")

    private fun ingredient(displayName: NotBlankString, isExcluded: Boolean = false) =
        AddedRecipeIngredient(displayName, itemId = null, amount = null, isExcluded = isExcluded)

    private fun ShoppingSession.withAddedRecipe(recipeName: String, vararg ingredients: AddedRecipeIngredient) =
        withAddedRecipes(listOf(AddedRecipe(RecipeId("recipe-$recipeName"), notBlankStringOrFail(recipeName), multiplierOrFail(1), ingredients.toList()))).session

    private fun savedSession(
        vararg ingredients: AddedRecipeIngredient,
        build: ShoppingSession.() -> ShoppingSession = { this },
    ): ShoppingSession =
        assertNotNull(
            ShoppingSession.createWithRecipes(
                Instant.parse("2026-10-14T10:00:00Z"),
                listOf(
                    AddedRecipe(
                        RecipeId("recipe-麻婆豆腐"),
                        notBlankStringOrFail("麻婆豆腐"),
                        multiplierOrFail(1),
                        ingredients.toList(),
                    ),
                ),
            ),
        ).session.build().also { shoppingSessionRepository.savedSessions += it }

    @Test
    @TestCase(Situation.NORMAL)
    fun 購入済みにすると渡した内訳だけを購入済みとして記録する() = runTest {
        val session = savedSession(ingredient(greenOnion)) {
            withAddedRecipe("炒飯", ingredient(greenOnion))
        }
        val mapoTofuGreenOnion = session.recipes.first().ingredients.single().id

        val result = markShoppingListItemPurchased(setOf(mapoTofuGreenOnion), isPurchased = true)

        assertEquals(MarkShoppingListItemPurchasedResult.Marked, result)
        assertEquals(setOf(mapoTofuGreenOnion), purchaseRecordRepository.purchasedSourceIds[session.id])
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 渡した内訳は後から今回は不要になっていても記録する() = runTest {
        val session = savedSession(ingredient(greenOnion, isExcluded = true))
        val greenOnionSource = session.recipes.single().ingredients.single().id

        val result = markShoppingListItemPurchased(setOf(greenOnionSource), isPurchased = true)

        assertEquals(MarkShoppingListItemPurchasedResult.Marked, result)
        assertEquals(setOf(greenOnionSource), purchaseRecordRepository.purchasedSourceIds[session.id])
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 未購入にすると品目の内訳の購入済みの記録を外しほかの品目の記録は残す() = runTest {
        val session = savedSession(ingredient(greenOnion), ingredient(tofu))
        val (greenOnionSource, tofuSource) = session.recipes.single().ingredients.map { it.id }
        purchaseRecordRepository.purchasedSourceIds[session.id] = setOf(greenOnionSource, tofuSource)

        val result = markShoppingListItemPurchased(setOf(greenOnionSource), isPurchased = false)

        assertEquals(MarkShoppingListItemPurchasedResult.Marked, result)
        assertEquals(setOf(tofuSource), purchaseRecordRepository.purchasedSourceIds[session.id])
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 進行中のSessionが無ければ何も記録せずにそのことを返す() = runTest {
        val result = markShoppingListItemPurchased(setOf(ShoppingListItemSourceId("green-onion")), isPurchased = true)

        assertEquals(MarkShoppingListItemPurchasedResult.NoActiveSession, result)
        assertEquals(emptyMap(), purchaseRecordRepository.purchasedSourceIds)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 渡した内訳のうち進行中のSessionにあるものだけを記録する() = runTest {
        val session = savedSession(ingredient(greenOnion))
        val greenOnionSource = session.recipes.single().ingredients.single().id

        val result = markShoppingListItemPurchased(setOf(greenOnionSource, ShoppingListItemSourceId("not-in-session")), isPurchased = true)

        assertEquals(MarkShoppingListItemPurchasedResult.Marked, result)
        assertEquals(setOf(greenOnionSource), purchaseRecordRepository.purchasedSourceIds[session.id])
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 渡した内訳が進行中のSessionに1つも無ければ何も記録せずにそのことを返す() = runTest {
        savedSession(ingredient(greenOnion))

        val result = markShoppingListItemPurchased(setOf(ShoppingListItemSourceId("not-in-session")), isPurchased = true)

        assertEquals(MarkShoppingListItemPurchasedResult.SourceNoLongerExists, result)
        assertEquals(emptyMap(), purchaseRecordRepository.purchasedSourceIds)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 進行中のSessionの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        assertEquals(MarkShoppingListItemPurchasedResult.Unexpected(cause), markShoppingListItemPurchased(setOf(ShoppingListItemSourceId("green-onion")), isPurchased = true))
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 購入の記録の書き込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val session = savedSession(ingredient(greenOnion))
        val cause = IllegalStateException("保存先に書き込めない")
        purchaseRecordRepository.recordFailure = PurchaseRecordRepositoryFailure.Unexpected(cause)

        assertEquals(MarkShoppingListItemPurchasedResult.Unexpected(cause), markShoppingListItemPurchased(session.recipes.single().ingredients.map { it.id }.toSet(), isPurchased = true))
    }
}

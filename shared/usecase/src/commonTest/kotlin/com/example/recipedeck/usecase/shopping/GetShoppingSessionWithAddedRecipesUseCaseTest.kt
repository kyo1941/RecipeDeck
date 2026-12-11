package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.SessionState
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

class GetShoppingSessionWithAddedRecipesUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val now = Instant.parse("2026-12-11T10:00:00Z")
    private val getShoppingSessionWithAddedRecipes = GetShoppingSessionWithAddedRecipesUseCase(
        recipeRepository,
        itemRepository,
        shoppingSessionRepository,
        clock = object : Clock {
            override fun now() = this@GetShoppingSessionWithAddedRecipesUseCaseTest.now
        },
    )
    private val addRecipes = AddRecipesToShoppingSessionUseCase(getShoppingSessionWithAddedRecipes, shoppingSessionRepository)

    private val tofu = Item(ItemId("item-tofu"), notBlankStringOrFail("豆腐"))
    private val mapoTofu = Recipe(
        id = RecipeId("recipe-mapo-tofu"),
        name = notBlankStringOrFail("麻婆豆腐"),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(RecipeIngredient(tofu.id, amount = null)),
    )

    private fun addition(multiplier: Long = 1) = RecipeAdditionInput(
        mapoTofu.id,
        multiplierOrFail(multiplier),
        listOf(SessionIngredientInput(IngredientInput(ItemInput.Selected(tofu.id), quantityOrFail(1), QuantityNotation.DECIMAL, AmountUnit.PIECE), false)),
    )

    @Test
    fun 進行中のSessionが無ければ新しいSessionに足した結果を返し保存はしない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        val result = getShoppingSessionWithAddedRecipes(listOf(addition()))

        val found = assertIs<GetShoppingSessionWithAddedRecipesResult.Found>(result)
        assertEquals(SessionState.Active, found.session.state)
        assertEquals(now, found.session.createdAt)
        assertEquals(found.session.recipes.map { it.id }, found.sessionRecipeIds)
        assertEquals(listOf(mapoTofu), found.additions.map { it.recipe })
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun 進行中のSessionがあればそこに足した結果を返し保存はしない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipes(listOf(addition()))
        val active = shoppingSessionRepository.savedSessions.single()

        val result = getShoppingSessionWithAddedRecipes(listOf(addition(multiplier = 2)))

        val found = assertIs<GetShoppingSessionWithAddedRecipesResult.Found>(result)
        assertEquals(active.id, found.session.id)
        assertEquals(listOf(multiplierOrFail(1), multiplierOrFail(2)), found.session.recipes.map { it.multiplier })
        assertEquals(listOf(active), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun 追加できないRecipeがあればその位置を返す() = runTest {
        val result = getShoppingSessionWithAddedRecipes(listOf(addition()))

        assertEquals(GetShoppingSessionWithAddedRecipesResult.RecipeNoLongerExists(additionIndex = 0), result)
    }
}

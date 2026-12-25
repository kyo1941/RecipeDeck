package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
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

class PlanAddingRecipesToShoppingSessionUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val now = Instant.parse("2026-12-11T10:00:00Z")
    private val planAddingRecipesToShoppingSession = PlanAddingRecipesToShoppingSessionUseCase(
        recipeRepository,
        itemRepository,
        shoppingSessionRepository,
        clock = object : Clock {
            override fun now() = this@PlanAddingRecipesToShoppingSessionUseCaseTest.now
        },
    )
    private val addRecipes = AddRecipesToShoppingSessionUseCase(planAddingRecipesToShoppingSession, shoppingSessionRepository)

    private val tofu = Item(ItemId("item-tofu"), notBlankStringOrFail("豆腐"))
    private val mapoTofu = Recipe(
        id = RecipeId("recipe-mapo-tofu"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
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
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionが無ければ新しいSessionに足した結果を返し保存はしない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        val result = planAddingRecipesToShoppingSession(listOf(addition()))

        val planned = assertIs<PlanAddingRecipesToShoppingSessionResult.Planned>(result)
        assertEquals(now, planned.session.createdAt)
        assertEquals(planned.session.recipes.map { it.id }, planned.sessionRecipeIds)
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionがあればそこに足した結果を返し保存はしない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipes(listOf(addition()))
        val active = shoppingSessionRepository.savedSessions.single()

        val result = planAddingRecipesToShoppingSession(listOf(addition(multiplier = 2)))

        val planned = assertIs<PlanAddingRecipesToShoppingSessionResult.Planned>(result)
        assertEquals(active.id, planned.session.id)
        assertEquals(listOf(multiplierOrFail(1), multiplierOrFail(2)), planned.session.recipes.map { it.multiplier })
        assertEquals(listOf(active), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 追加できないRecipeがあればその位置を返す() = runTest {
        val result = planAddingRecipesToShoppingSession(listOf(addition()))

        assertEquals(PlanAddingRecipesToShoppingSessionResult.RecipeNoLongerExists(additionIndex = 0), result)
    }
}

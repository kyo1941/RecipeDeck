package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.PurchaseRecordRepositoryFailure
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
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

class GetPlannedShoppingListUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-12-11T10:00:00Z")
    }
    private val planAddingRecipesToShoppingSession =
        PlanAddingRecipesToShoppingSessionUseCase(recipeRepository, itemRepository, shoppingSessionRepository, clock)
    private val purchaseRecordRepository = FakePurchaseRecordRepository()
    private val getPlannedShoppingList = GetPlannedShoppingListUseCase(planAddingRecipesToShoppingSession, purchaseRecordRepository)
    private val addRecipes = AddRecipesToShoppingSessionUseCase(planAddingRecipesToShoppingSession, shoppingSessionRepository)

    private val tofu = Item(ItemId("item-tofu"), notBlankStringOrFail("豆腐"))
    private val greenOnion = Item(ItemId("item-green-onion"), notBlankStringOrFail("長ネギ"))

    private val mapoTofu = Recipe(
        id = RecipeId("recipe-mapo-tofu"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail("麻婆豆腐"),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(RecipeIngredient(tofu.id, amount = null)),
    )

    private fun tofuIngredient(pieces: Long) = SessionIngredientInput(
        IngredientInput(ItemInput.Selected(tofu.id), quantityOrFail(pieces), QuantityNotation.DECIMAL, AmountUnit.PIECE),
        isExcluded = false,
    )

    private fun pieces(count: Long) = Amount(quantityOrFail(count), QuantityNotation.DECIMAL, AmountUnit.PIECE)

    private fun ShoppingListItemSource.amountOrNull() = (this as ShoppingListItemSource.FromRecipe).amount

    private fun GetPlannedShoppingListResult.Listed.sourcesOfAddedRecipes() =
        items.flatMap { it.sources }.filter { it is ShoppingListItemSource.FromRecipe && it.sessionRecipeId in sessionRecipeIds }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今のリストに足した後の買い物リストと足したSession内のRecipeを返し何も保存しない() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += listOf(tofu, greenOnion)
        addRecipes(
            listOf(
                RecipeAdditionInput(
                    mapoTofu.id,
                    multiplierOrFail(1),
                    listOf(
                        tofuIngredient(1),
                        SessionIngredientInput(IngredientInput(ItemInput.Selected(greenOnion.id), null, QuantityNotation.DECIMAL, null), isExcluded = false),
                    ),
                ),
            ),
        )
        val savedBefore = shoppingSessionRepository.savedSessions.toList()

        val result = getPlannedShoppingList(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(2), listOf(tofuIngredient(2)))))

        val listed = assertIs<GetPlannedShoppingListResult.Listed>(result)
        assertEquals(listOf("豆腐", "長ネギ"), listed.items.map { it.displayName.value })
        assertEquals(listOf(pieces(1), pieces(2)), listed.items.first().sources.map { it.amountOrNull() })
        assertEquals(listOf(pieces(2)), listed.sourcesOfAddedRecipes().map { it.amountOrNull() })
        assertEquals(savedBefore, shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionが無ければ足した後の買い物リストの内訳はすべて足したSession内のRecipeのものになる() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        val result = getPlannedShoppingList(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), listOf(tofuIngredient(1)))))

        val listed = assertIs<GetPlannedShoppingListResult.Listed>(result)
        assertEquals(listed.items.flatMap { it.sources }, listed.sourcesOfAddedRecipes())
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 足すRecipeがなければ何も読まずにそのことを返す() = runTest {
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(IllegalStateException("読まれないはず"))

        assertEquals(GetPlannedShoppingListResult.NoRecipesToAdd, getPlannedShoppingList(emptyList()))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 追加できないRecipeがあればその位置を返す() = runTest {
        val result = getPlannedShoppingList(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), emptyList())))

        assertEquals(GetPlannedShoppingListResult.RecipeNoLongerExists(additionIndex = 0), result)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 進行中のSessionの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先から読み込めない")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = getPlannedShoppingList(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), emptyList())))

        assertEquals(GetPlannedShoppingListResult.Unexpected(cause), result)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今ある内訳は購入の記録どおりの購入状態で今足す内訳は未購入で返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        addRecipes(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), listOf(tofuIngredient(1)))))
        val active = shoppingSessionRepository.savedSessions.single()
        val purchasedSourceId = active.recipes.single().ingredients.single().id
        purchaseRecordRepository.purchasedSourceIds[active.id] = setOf(purchasedSourceId)

        val result = getPlannedShoppingList(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(2), listOf(tofuIngredient(2)))))

        val listed = assertIs<GetPlannedShoppingListResult.Listed>(result)
        assertEquals(listOf(true, false), listed.items.single().sources.map { it.isPurchased })
        assertEquals(false, listed.items.single().isPurchased)
        assertEquals(listOf(false), listed.sourcesOfAddedRecipes().map { it.isPurchased })
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 購入の記録を読めなければ原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu
        val cause = IllegalStateException("保存先から読み込めない")
        purchaseRecordRepository.findFailure = PurchaseRecordRepositoryFailure.Unexpected(cause)

        val result = getPlannedShoppingList(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), listOf(tofuIngredient(1)))))

        assertEquals(GetPlannedShoppingListResult.Unexpected(cause), result)
    }
}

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
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure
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

class GetShoppingListAfterAddingRecipesUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val shoppingSessionRepository = FakeShoppingSessionRepository()
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-12-11T10:00:00Z")
    }
    private val getShoppingSessionWithAddedRecipes =
        GetShoppingSessionWithAddedRecipesUseCase(recipeRepository, itemRepository, shoppingSessionRepository, clock)
    private val getShoppingListAfterAddingRecipes = GetShoppingListAfterAddingRecipesUseCase(getShoppingSessionWithAddedRecipes)
    private val addRecipes = AddRecipesToShoppingSessionUseCase(getShoppingSessionWithAddedRecipes, shoppingSessionRepository)

    private val tofu = Item(ItemId("item-tofu"), notBlankStringOrFail("豆腐"))
    private val greenOnion = Item(ItemId("item-green-onion"), notBlankStringOrFail("長ネギ"))

    private val mapoTofu = Recipe(
        id = RecipeId("recipe-mapo-tofu"),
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

    @Test
    fun 追加する分だけの買い物リストと今のリストに足した後の買い物リストを返し何も保存しない() = runTest {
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

        val result = getShoppingListAfterAddingRecipes(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(2), listOf(tofuIngredient(2)))))

        val listed = assertIs<GetShoppingListAfterAddingRecipesResult.Listed>(result)
        assertEquals(listOf("豆腐"), listed.itemsOfAddedRecipes.map { it.displayName.value })
        assertEquals(listOf(pieces(2)), listed.itemsOfAddedRecipes.single().sources.map { it.amountOrNull() })
        assertEquals(listOf("豆腐", "長ネギ"), listed.itemsAfterAdding.map { it.displayName.value })
        assertEquals(listOf(pieces(1), pieces(2)), listed.itemsAfterAdding.first().sources.map { it.amountOrNull() })
        assertEquals(savedBefore, shoppingSessionRepository.savedSessions)
    }

    @Test
    fun 進行中のSessionが無ければ足した後の買い物リストは追加する分だけと同じになる() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        itemRepository.savedItems += tofu

        val result = getShoppingListAfterAddingRecipes(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), listOf(tofuIngredient(1)))))

        val listed = assertIs<GetShoppingListAfterAddingRecipesResult.Listed>(result)
        assertEquals(listed.itemsOfAddedRecipes.map { it.displayName }, listed.itemsAfterAdding.map { it.displayName })
        assertEquals(emptyList(), shoppingSessionRepository.savedSessions)
    }

    @Test
    fun 追加できないRecipeがあればその位置を返す() = runTest {
        val result = getShoppingListAfterAddingRecipes(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), emptyList())))

        assertEquals(GetShoppingListAfterAddingRecipesResult.RecipeNoLongerExists(additionIndex = 0), result)
    }

    @Test
    fun 進行中のSessionの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += mapoTofu
        val cause = IllegalStateException("保存先から読み込めない")
        shoppingSessionRepository.findFailure = ShoppingSessionRepositoryFailure.Unexpected(cause)

        val result = getShoppingListAfterAddingRecipes(listOf(RecipeAdditionInput(mapoTofu.id, multiplierOrFail(1), emptyList())))

        assertEquals(GetShoppingListAfterAddingRecipesResult.Unexpected(cause), result)
    }
}

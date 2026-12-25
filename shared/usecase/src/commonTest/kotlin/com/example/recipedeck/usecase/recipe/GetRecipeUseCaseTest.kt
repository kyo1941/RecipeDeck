package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.item.FakeItemRepository
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

class GetRecipeUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val itemRepository = FakeItemRepository()
    private val getRecipe = GetRecipeUseCase(recipeRepository, itemRepository)

    private val pork = Item(ItemId("item-pork"), notBlankStringOrFail("豚肉"))
    private val onion = Item(ItemId("item-onion"), notBlankStringOrFail("たまねぎ"))

    private fun recipe(vararg items: Item) = Recipe(
        id = RecipeId("recipe-1"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail("生姜焼き"),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = items.map { RecipeIngredient(it.id, null) }.toImmutableList(),
    )

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeを材料の並びのままItemと組にして返す() = runTest {
        itemRepository.savedItems += listOf(pork, onion)
        val gingerPork = recipe(onion, pork)
        recipeRepository.savedRecipes += gingerPork

        val expected = GetRecipeResult.Found(gingerPork, persistentListOf(RecipeIngredientWithItem(onion, null), RecipeIngredientWithItem(pork, null)))
        assertEquals(expected, getRecipe(RecipeId("recipe-1")))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Recipeがなければ見つからないことを返す() = runTest {
        assertEquals(GetRecipeResult.RecipeNoLongerExists, getRecipe(RecipeId("recipe-1")))
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 材料が指すItemが見つからなければ予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += recipe(pork)

        assertIs<GetRecipeResult.Unexpected>(getRecipe(RecipeId("recipe-1")))
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Recipeの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        recipeRepository.findFailure = RecipeRepositoryFailure.Unexpected(cause)

        assertEquals(GetRecipeResult.Unexpected(cause), getRecipe(RecipeId("recipe-1")))
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Itemの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        recipeRepository.savedRecipes += recipe(pork)
        val cause = IllegalStateException("保存先から読み込めない")
        itemRepository.findFailure = ItemRepositoryFailure.Unexpected(cause)

        assertEquals(GetRecipeResult.Unexpected(cause), getRecipe(RecipeId("recipe-1")))
    }
}

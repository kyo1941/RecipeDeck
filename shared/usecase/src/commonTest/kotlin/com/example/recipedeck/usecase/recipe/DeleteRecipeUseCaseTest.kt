package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DeleteRecipeUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val deleteRecipe = DeleteRecipeUseCase(recipeRepository)

    private fun recipe(id: String) = Recipe(
        id = RecipeId(id),
        createdAt = Instant.parse("2026-12-24T10:00:00Z"),
        name = notBlankStringOrFail("麻婆豆腐"),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(),
    )

    @Test
    @TestCase(Situation.NORMAL)
    fun 指定したRecipeだけを削除する() = runTest {
        val kept = recipe("recipe-2")
        recipeRepository.savedRecipes += listOf(recipe("recipe-1"), kept)

        assertEquals(DeleteRecipeResult.Deleted, deleteRecipe(RecipeId("recipe-1")))
        assertEquals(listOf(kept), recipeRepository.savedRecipes)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun すでにないRecipeも削除したものとして返す() = runTest {
        assertEquals(DeleteRecipeResult.Deleted, deleteRecipe(RecipeId("recipe-1")))
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 削除できなければ原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先に書き込めない")
        recipeRepository.savedRecipes += recipe("recipe-1")
        recipeRepository.deleteFailure = RecipeRepositoryFailure.Unexpected(cause)

        assertEquals(DeleteRecipeResult.Unexpected(cause), deleteRecipe(RecipeId("recipe-1")))
        assertEquals(listOf(recipe("recipe-1")), recipeRepository.savedRecipes)
    }
}

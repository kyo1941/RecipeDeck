package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class GetRecipeListUseCaseTest {
    private val recipeRepository = FakeRecipeRepository()
    private val getRecipeList = GetRecipeListUseCase(recipeRepository)

    private fun recipe(id: String, name: String) = Recipe(
        id = RecipeId(id),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = notBlankStringOrFail(name),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(),
    )

    @Test
    @TestCase(Situation.NORMAL)
    fun 登録されているRecipeを返す() = runTest {
        val gingerPork = recipe("recipe-1", "生姜焼き")
        val salad = recipe("recipe-2", "サラダ")
        recipeRepository.savedRecipes += listOf(gingerPork, salad)

        assertEquals(GetRecipeListResult.Listed(persistentSetOf(gingerPork, salad)), getRecipeList())
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Recipeの読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        recipeRepository.findFailure = RecipeRepositoryFailure.Unexpected(cause)

        assertEquals(GetRecipeListResult.Unexpected(cause), getRecipeList())
    }
}

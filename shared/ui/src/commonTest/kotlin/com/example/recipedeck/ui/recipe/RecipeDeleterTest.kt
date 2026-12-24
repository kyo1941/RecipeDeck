package com.example.recipedeck.ui.recipe

import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.usecase.recipe.DeleteRecipeResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDeleterTest {
    private val recipeId = RecipeId("recipe-1")
    private val key = LeftoverRecipeEditKey.OfRecipe(recipeId)
    private val otherKey = LeftoverRecipeEditKey.OfRecipe(RecipeId("recipe-2"))
    private val leftover = LeftoverRecipeEdit(name = "生姜焼き", isDraft = false, memo = "", ingredients = emptyList())
    private val leftoverEdits = FakeLeftoverRecipeEditStore(key to leftover, otherKey to leftover)

    @Test
    fun Recipeを削除できたらそのRecipeの残った編集だけを消す() = runTest {
        val deleted = mutableListOf<RecipeId>()
        val deleter = RecipeDeleter(
            deleteRecipe = {
                deleted += it
                DeleteRecipeResult.Deleted
            },
            leftoverRecipeEditStore = leftoverEdits,
            applicationScope = backgroundScope,
        )

        assertEquals(DeleteRecipeResult.Deleted, deleter.delete(recipeId))
        assertEquals(listOf(recipeId), deleted)
        assertEquals(setOf<LeftoverRecipeEditKey>(otherKey), leftoverEdits.edits.value.keys)
    }

    @Test
    fun Recipeを削除できなければ残った編集を消さずに失敗を返す() = runTest {
        val failure = DeleteRecipeResult.Unexpected(IllegalStateException())
        val deleter = RecipeDeleter({ failure }, leftoverEdits, backgroundScope)

        assertEquals(failure, deleter.delete(recipeId))
        assertEquals(setOf<LeftoverRecipeEditKey>(key, otherKey), leftoverEdits.edits.value.keys)
    }

    @Test
    fun 残った編集を消せなくてもRecipeは削除したものとして返す() = runTest {
        leftoverEdits.failsWrites = true
        val deleter = RecipeDeleter({ DeleteRecipeResult.Deleted }, leftoverEdits, backgroundScope)

        assertEquals(DeleteRecipeResult.Deleted, deleter.delete(recipeId))
    }

    @Test
    fun 呼び出し元が途中でいなくなっても残った編集まで消す() = runTest(UnconfinedTestDispatcher()) {
        val finishDeletion = CompletableDeferred<Unit>()
        val deleter = RecipeDeleter(
            deleteRecipe = {
                finishDeletion.await()
                DeleteRecipeResult.Deleted
            },
            leftoverRecipeEditStore = leftoverEdits,
            applicationScope = backgroundScope,
        )
        val caller = launch { deleter.delete(recipeId) }

        caller.cancel()
        finishDeletion.complete(Unit)

        assertEquals(setOf<LeftoverRecipeEditKey>(otherKey), leftoverEdits.edits.value.keys)
    }
}

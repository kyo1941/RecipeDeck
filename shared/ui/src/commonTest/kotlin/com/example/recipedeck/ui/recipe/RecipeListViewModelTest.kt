package com.example.recipedeck.ui.recipe

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeListResult
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeListViewModelTest {
    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun recipe(
        id: String,
        name: String,
        status: RecipeStatus = RecipeStatus.READY,
        ingredients: List<RecipeIngredient> = emptyList(),
        createdAt: Instant = Instant.parse("2026-10-04T10:00:00Z"),
    ) = Recipe(
        id = RecipeId(id),
        createdAt = createdAt,
        name = NotBlankString.of(name) ?: fail("名前が空白になっている"),
        status = status,
        photoRef = null,
        memo = null,
        ingredients = ingredients.toImmutableList(),
    )

    private fun TestScope.subscribe(viewModel: RecipeListViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private fun TestScope.viewModelWithLeftoverNewRecipe(): RecipeListViewModel {
        val leftoverEdits = FakeLeftoverRecipeEditStore(
            LeftoverRecipeEditKey.NewRecipe to LeftoverRecipeEdit(name = "途中", isDraft = false, memo = "", ingredients = emptyList()),
        )
        val viewModel = RecipeListViewModel(observeRecipeList = { flowOf(ObserveRecipeListResult.Listed(persistentSetOf())) }, leftoverEdits = leftoverEdits)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.hasLeftoverNewRecipe.collect {} }
        return viewModel
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 最初の結果が届くまでは読み込み中になる() = runTest {
        val results = MutableSharedFlow<ObserveRecipeListResult>()
        val viewModel = RecipeListViewModel(observeRecipeList = { results }, leftoverEdits = FakeLeftoverRecipeEditStore())
        subscribe(viewModel)

        assertEquals(RecipeListUiState.Loading, viewModel.uiState.value)

        results.emit(ObserveRecipeListResult.Listed(persistentSetOf()))

        assertEquals(RecipeListUiState.NoRecipes, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeが1件もなければそのことを状態にする() = runTest {
        val viewModel = RecipeListViewModel(observeRecipeList = { flowOf(ObserveRecipeListResult.Listed(persistentSetOf())) }, leftoverEdits = FakeLeftoverRecipeEditStore())
        subscribe(viewModel)

        assertEquals(RecipeListUiState.NoRecipes, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeを作成日時の新しい順に並べ同じならIDの順に並べる() = runTest {
        val older = Instant.parse("2026-10-04T10:00:00Z")
        val newer = Instant.parse("2026-10-05T10:00:00Z")
        val recipes = persistentSetOf(
            recipe("recipe-1", "サラダ", createdAt = older),
            recipe("recipe-3", "麻婆豆腐", createdAt = newer),
            recipe("recipe-2", "生姜焼き", createdAt = newer),
        )
        val viewModel = RecipeListViewModel(observeRecipeList = { flowOf(ObserveRecipeListResult.Listed(recipes)) }, leftoverEdits = FakeLeftoverRecipeEditStore())
        subscribe(viewModel)

        val expected = persistentListOf(
            RecipeListItem(RecipeId("recipe-2"), "生姜焼き", isDraft = false, ingredientCount = 0),
            RecipeListItem(RecipeId("recipe-3"), "麻婆豆腐", isDraft = false, ingredientCount = 0),
            RecipeListItem(RecipeId("recipe-1"), "サラダ", isDraft = false, ingredientCount = 0),
        )
        assertEquals(RecipeListUiState.Shown(expected), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 下書きのRecipeはそのことを行に持つ() = runTest {
        val recipes = persistentSetOf(recipe("recipe-1", "生姜焼き", RecipeStatus.DRAFT), recipe("recipe-2", "麻婆豆腐"))
        val viewModel = RecipeListViewModel(observeRecipeList = { flowOf(ObserveRecipeListResult.Listed(recipes)) }, leftoverEdits = FakeLeftoverRecipeEditStore())
        subscribe(viewModel)

        val expected = persistentListOf(
            RecipeListItem(RecipeId("recipe-1"), "生姜焼き", isDraft = true, ingredientCount = 0),
            RecipeListItem(RecipeId("recipe-2"), "麻婆豆腐", isDraft = false, ingredientCount = 0),
        )
        assertEquals(RecipeListUiState.Shown(expected), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料の件数は同じItemの行もそれぞれ数える() = runTest {
        val onion = RecipeIngredient(ItemId("item-1"), amount = null)
        val ginger = RecipeIngredient(ItemId("item-2"), amount = null)
        val recipes = persistentSetOf(recipe("recipe-1", "生姜焼き", ingredients = listOf(onion, ginger, onion)))
        val viewModel = RecipeListViewModel(observeRecipeList = { flowOf(ObserveRecipeListResult.Listed(recipes)) }, leftoverEdits = FakeLeftoverRecipeEditStore())
        subscribe(viewModel)

        val expected = persistentListOf(RecipeListItem(RecipeId("recipe-1"), "生姜焼き", isDraft = false, ingredientCount = 3))
        assertEquals(RecipeListUiState.Shown(expected), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 読み込みに失敗したらそのことを状態にする() = runTest {
        val viewModel = RecipeListViewModel(observeRecipeList = { flowOf(ObserveRecipeListResult.Unexpected(IllegalStateException())) }, leftoverEdits = FakeLeftoverRecipeEditStore())
        subscribe(viewModel)

        assertEquals(RecipeListUiState.LoadFailed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 結果が届き直すたびに状態を置き換える() = runTest {
        val results = MutableSharedFlow<ObserveRecipeListResult>()
        val viewModel = RecipeListViewModel(observeRecipeList = { results }, leftoverEdits = FakeLeftoverRecipeEditStore())
        subscribe(viewModel)

        results.emit(ObserveRecipeListResult.Listed(persistentSetOf(recipe("recipe-1", "生姜焼き"))))
        assertEquals(RecipeListUiState.Shown(persistentListOf(RecipeListItem(RecipeId("recipe-1"), "生姜焼き", isDraft = false, ingredientCount = 0))), viewModel.uiState.value)

        results.emit(ObserveRecipeListResult.Unexpected(IllegalStateException()))
        assertEquals(RecipeListUiState.LoadFailed, viewModel.uiState.value)

        results.emit(ObserveRecipeListResult.Listed(persistentSetOf()))
        assertEquals(RecipeListUiState.NoRecipes, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 再試行するとRecipeの一覧を読み直して新しい結果を状態にする() = runTest {
        var calls = 0
        val viewModel = RecipeListViewModel(
            observeRecipeList = {
                calls++
                if (calls == 1) {
                    flowOf(ObserveRecipeListResult.Unexpected(IllegalStateException()))
                } else {
                    flowOf(ObserveRecipeListResult.Listed(persistentSetOf()))
                }
            },
            leftoverEdits = FakeLeftoverRecipeEditStore(),
        )
        subscribe(viewModel)
        assertEquals(RecipeListUiState.LoadFailed, viewModel.uiState.value)

        viewModel.retry()

        assertEquals(RecipeListUiState.NoRecipes, viewModel.uiState.value)
        assertEquals(2, calls)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 作りかけの新しいRecipeの残った編集があればそのことを示す() = runTest {
        val viewModel = viewModelWithLeftoverNewRecipe()

        assertEquals(true, viewModel.hasLeftoverNewRecipe.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 作りかけの新しいRecipeの残った編集を破棄すると示すのをやめる() = runTest {
        val viewModel = viewModelWithLeftoverNewRecipe()

        viewModel.discardLeftoverNewRecipe()

        assertEquals(false, viewModel.hasLeftoverNewRecipe.value)
    }
}

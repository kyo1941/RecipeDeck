package com.example.recipedeck.ui.recipe

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.ui.shopping.UndoableRecipeAddition
import com.example.recipedeck.ui.shopping.UndoableRecipeAdditions
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.RecipeIngredientWithItem
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionResult
import kotlinx.collections.immutable.persistentListOf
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.fail
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RecipeViewModelTest {
    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")

    private val pork = Item(ItemId("item-pork"), notBlank("豚肉"))
    private val ginger = Item(ItemId("item-ginger"), notBlank("生姜"))
    private val porkAmount = Amount(Quantity.of(200) ?: fail("数量が作れない"), QuantityNotation.DECIMAL, AmountUnit.GRAM)

    private fun found(status: RecipeStatus = RecipeStatus.READY, memo: String? = null, ingredients: List<RecipeIngredientWithItem> = emptyList()) =
        ObserveRecipeResult.Found(
            recipe = Recipe(
                id = RecipeId("recipe-1"),
                createdAt = Instant.parse("2026-10-04T10:00:00Z"),
                name = notBlank("生姜焼き"),
                status = status,
                photoRef = null,
                memo = memo?.let(::notBlank),
                ingredients = ingredients.map { RecipeIngredient(it.item.id, it.amount) }.toImmutableList(),
            ),
            ingredients = ingredients.toImmutableList(),
        )

    private fun TestScope.subscribe(viewModel: RecipeViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun 最初の結果が届くまでは読み込み中になる() = runTest {
        val results = MutableSharedFlow<ObserveRecipeResult>()
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { results }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = UndoableRecipeAdditions())
        subscribe(viewModel)

        assertEquals(RecipeUiState.Loading, viewModel.uiState.value)

        results.emit(found())

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = false, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
    }

    @Test
    fun 開いたRecipeのIDで読む() = runTest {
        var observedRecipeId: RecipeId? = null
        val viewModel = RecipeViewModel(
            recipeId = RecipeId("recipe-1"),
            observeRecipe = { recipeId ->
                observedRecipeId = recipeId
                flowOf(found())
            },
            undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone },
            undoableRecipeAdditions = UndoableRecipeAdditions(),
        )
        subscribe(viewModel)

        assertEquals(RecipeId("recipe-1"), observedRecipeId)
    }

    @Test
    fun 材料を並びのまま表示名と分量にしメモも持つ() = runTest {
        val result = found(memo = "強火で焼く", ingredients = listOf(RecipeIngredientWithItem(pork, porkAmount), RecipeIngredientWithItem(ginger, null)))
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(result) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = UndoableRecipeAdditions())
        subscribe(viewModel)

        val expected = RecipeUiState.Shown(
            name = "生姜焼き",
            isDraft = false,
            ingredients = persistentListOf(RecipeIngredientItem("豚肉", porkAmount), RecipeIngredientItem("生姜", null)),
            memo = "強火で焼く",
        )
        assertEquals(expected, viewModel.uiState.value)
    }

    @Test
    fun 下書きのRecipeはそのことを状態に持つ() = runTest {
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(found(status = RecipeStatus.DRAFT)) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = UndoableRecipeAdditions())
        subscribe(viewModel)

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = true, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
    }

    @Test
    fun Recipeが見つからなければそのことを状態にする() = runTest {
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(ObserveRecipeResult.RecipeNoLongerExists) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = UndoableRecipeAdditions())
        subscribe(viewModel)

        assertEquals(RecipeUiState.NoLongerExists, viewModel.uiState.value)
    }

    @Test
    fun 読み込みに失敗したらそのことを状態にする() = runTest {
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(ObserveRecipeResult.Unexpected(IllegalStateException())) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = UndoableRecipeAdditions())
        subscribe(viewModel)

        assertEquals(RecipeUiState.LoadFailed, viewModel.uiState.value)
    }

    @Test
    fun 再試行するとRecipeを読み直して新しい結果を状態にする() = runTest {
        var calls = 0
        val viewModel = RecipeViewModel(
            recipeId = RecipeId("recipe-1"),
            observeRecipe = {
                calls++
                if (calls == 1) flowOf(ObserveRecipeResult.Unexpected(IllegalStateException())) else flowOf(found())
            },
            undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone },
            undoableRecipeAdditions = UndoableRecipeAdditions(),
        )
        subscribe(viewModel)
        assertEquals(RecipeUiState.LoadFailed, viewModel.uiState.value)

        viewModel.retry()

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = false, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
        assertEquals(2, calls)
    }

    @Test
    fun このRecipeを買い物リストに追加したことを示し閉じたら消す() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(found()) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))
        assertEquals(SessionRecipeId("session-recipe-1"), assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)

        viewModel.discardUndoTarget()
        assertNull(assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    fun 時間切れになった対象を空にしても後から来た対象は残す() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(found()) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-2")))

        viewModel.discardUndoTargetIfStill(SessionRecipeId("session-recipe-1"))

        assertEquals(SessionRecipeId("session-recipe-2"), assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    fun 別のRecipeの追加は示さない() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(found()) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-2"), SessionRecipeId("session-recipe-1")))

        assertNull(assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    fun 買い物リストからの追加は示さず今示している追加も置き換えない() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = RecipeViewModel(recipeId = RecipeId("recipe-1"), observeRecipe = { flowOf(found()) }, undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Undone }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)
        val fromShoppingList = UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-2")))

        undoableRecipeAdditions.notifyAdded(fromShoppingList)
        assertNull(assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))
        undoableRecipeAdditions.notifyAdded(fromShoppingList)
        assertEquals(SessionRecipeId("session-recipe-1"), assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    fun 元に戻すと追加したSession内のRecipeを渡して示すのをやめる() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        var undone: List<SessionRecipeId>? = null
        val viewModel = RecipeViewModel(
            recipeId = RecipeId("recipe-1"),
            observeRecipe = { flowOf(found()) },
            undoAddingRecipes = {
                undone = it
                UndoAddingRecipesToShoppingSessionResult.Undone
            },
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))

        viewModel.undoAddition()

        assertEquals(listOf(SessionRecipeId("session-recipe-1")), undone)
        assertNull(assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    fun 元に戻すのに失敗しても画面の状態はそのままにする() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = RecipeViewModel(
            recipeId = RecipeId("recipe-1"),
            observeRecipe = { flowOf(found()) },
            undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Unexpected(IllegalStateException()) },
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))

        viewModel.undoAddition()

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = false, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
    }
}

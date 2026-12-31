package com.example.recipedeck.ui.recipe

import androidx.lifecycle.viewModelScope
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
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.shopping.UndoableRecipeAddition
import com.example.recipedeck.ui.shopping.UndoableRecipeAdditions
import com.example.recipedeck.usecase.recipe.DeleteRecipeResult
import com.example.recipedeck.usecase.recipe.DeleteRecipeUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.recipe.RecipeIngredientWithItem
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionUseCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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

    private fun recipeViewModel(
        observeRecipe: ObserveRecipeUseCase,
        deleteRecipe: DeleteRecipeUseCase = DeleteRecipeUseCase { DeleteRecipeResult.Deleted },
        leftoverRecipeEditStore: LeftoverRecipeEditStore = FakeLeftoverRecipeEditStore(),
        undoAddingRecipes: UndoAddingRecipesToShoppingSessionUseCase =
            UndoAddingRecipesToShoppingSessionUseCase { UndoAddingRecipesToShoppingSessionResult.Undone },
        undoableRecipeAdditions: UndoableRecipeAdditions = UndoableRecipeAdditions(),
    ) = RecipeViewModel(
        recipeId = RecipeId("recipe-1"),
        observeRecipe = observeRecipe,
        deleteRecipe = deleteRecipe,
        leftoverRecipeEditStore = leftoverRecipeEditStore,
        applicationScope = CoroutineScope(UnconfinedTestDispatcher()),
        undoAddingRecipes = undoAddingRecipes,
        undoableRecipeAdditions = undoableRecipeAdditions,
    )

    private fun RecipeViewModel.deletionStatus(): RecipeDeletionStatus = assertIs<RecipeUiState.Shown>(uiState.value).deletionStatus

    private fun TestScope.subscribe(viewModel: RecipeViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 最初の結果が届くまでは読み込み中になる() = runTest {
        val results = MutableSharedFlow<ObserveRecipeResult>()
        val viewModel = recipeViewModel(observeRecipe = { results })
        subscribe(viewModel)

        assertEquals(RecipeUiState.Loading, viewModel.uiState.value)

        results.emit(found())

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = false, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 開いたRecipeのIDで読む() = runTest {
        var observedRecipeId: RecipeId? = null
        val viewModel = recipeViewModel(
            observeRecipe = { recipeId ->
                observedRecipeId = recipeId
                flowOf(found())
            },
        )
        subscribe(viewModel)

        assertEquals(RecipeId("recipe-1"), observedRecipeId)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料を並びのまま表示名と分量にしメモも持つ() = runTest {
        val result = found(memo = "強火で焼く", ingredients = listOf(RecipeIngredientWithItem(pork, porkAmount), RecipeIngredientWithItem(ginger, null)))
        val viewModel = recipeViewModel(observeRecipe = { flowOf(result) })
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
    @TestCase(Situation.NORMAL)
    fun 下書きのRecipeはそのことを状態に持つ() = runTest {
        val viewModel = recipeViewModel(observeRecipe = { flowOf(found(status = RecipeStatus.DRAFT)) })
        subscribe(viewModel)

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = true, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Recipeが見つからなければそのことを状態にする() = runTest {
        val viewModel = recipeViewModel(observeRecipe = { flowOf(ObserveRecipeResult.RecipeNoLongerExists) })
        subscribe(viewModel)

        assertEquals(RecipeUiState.NoLongerExists, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 読み込みに失敗したらそのことを状態にする() = runTest {
        val viewModel = recipeViewModel(observeRecipe = { flowOf(ObserveRecipeResult.Unexpected(IllegalStateException())) })
        subscribe(viewModel)

        assertEquals(RecipeUiState.LoadFailed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 再試行するとRecipeを読み直して新しい結果を状態にする() = runTest {
        var calls = 0
        val viewModel = recipeViewModel(
            observeRecipe = {
                calls++
                if (calls == 1) flowOf(ObserveRecipeResult.Unexpected(IllegalStateException())) else flowOf(found())
            },
        )
        subscribe(viewModel)
        assertEquals(RecipeUiState.LoadFailed, viewModel.uiState.value)

        viewModel.retry()

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = false, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
        assertEquals(2, calls)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun このRecipeを買い物リストに追加したことを示す() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = recipeViewModel(observeRecipe = { flowOf(found()) }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))

        assertEquals(SessionRecipeId("session-recipe-1"), assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストに追加した知らせを閉じたら示すのをやめる() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = recipeViewModel(observeRecipe = { flowOf(found()) }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))

        viewModel.discardUndoTarget()

        assertNull(assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 時間切れになった対象を空にしても後から来た対象は残す() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = recipeViewModel(observeRecipe = { flowOf(found()) }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-2")))

        viewModel.discardUndoTargetIfStill(SessionRecipeId("session-recipe-1"))

        assertEquals(SessionRecipeId("session-recipe-2"), assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 別のRecipeの追加は示さない() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = recipeViewModel(observeRecipe = { flowOf(found()) }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-2"), SessionRecipeId("session-recipe-1")))

        assertNull(assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストからの追加は示さない() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = recipeViewModel(observeRecipe = { flowOf(found()) }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-2"))))

        assertNull(assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストからの追加があっても今示している追加を置き換えない() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = recipeViewModel(observeRecipe = { flowOf(found()) }, undoableRecipeAdditions = undoableRecipeAdditions)
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-2"))))

        assertEquals(SessionRecipeId("session-recipe-1"), assertIs<RecipeUiState.Shown>(viewModel.uiState.value).undoTarget)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 元に戻すと追加したSession内のRecipeを渡して示すのをやめる() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        var undone: List<SessionRecipeId>? = null
        val viewModel = recipeViewModel(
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
    @TestCase(Situation.NORMAL)
    fun 元に戻す途中で画面が閉じても最後まで元に戻す() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val finishUndo = CompletableDeferred<Unit>()
        var undone: List<SessionRecipeId>? = null
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            undoAddingRecipes = {
                finishUndo.await()
                undone = it
                UndoAddingRecipesToShoppingSessionResult.Undone
            },
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))
        viewModel.undoAddition()

        viewModel.viewModelScope.cancel()
        finishUndo.complete(Unit)

        assertEquals(listOf(SessionRecipeId("session-recipe-1")), undone)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 元に戻すのに失敗しても画面の状態はそのままにする() = runTest {
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Unexpected(IllegalStateException()) },
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))

        viewModel.undoAddition()

        assertEquals(RecipeUiState.Shown("生姜焼き", isDraft = false, ingredients = persistentListOf(), memo = null), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 確かめる前に削除しようとしても何も消さない() = runTest {
        var deletions = 0
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            deleteRecipe = {
                deletions++
                DeleteRecipeResult.Deleted
            },
        )
        subscribe(viewModel)

        viewModel.confirmDeletion()

        assertEquals(0, deletions)
        assertEquals(RecipeDeletionStatus.NOT_REQUESTED, viewModel.deletionStatus())
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 確かめている途中でやめたら何も消さない() = runTest {
        var deletions = 0
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            deleteRecipe = {
                deletions++
                DeleteRecipeResult.Deleted
            },
        )
        subscribe(viewModel)
        viewModel.requestDeletion()
        assertEquals(RecipeDeletionStatus.CONFIRMING, viewModel.deletionStatus())

        viewModel.cancelDeletion()

        assertEquals(0, deletions)
        assertEquals(RecipeDeletionStatus.NOT_REQUESTED, viewModel.deletionStatus())
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 削除の途中でもう一度削除しようとしても二重に削除しない() = runTest {
        var deletions = 0
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            deleteRecipe = {
                deletions++
                awaitCancellation()
            },
        )
        subscribe(viewModel)
        viewModel.requestDeletion()
        viewModel.confirmDeletion()

        viewModel.requestDeletion()
        viewModel.confirmDeletion()

        assertEquals(1, deletions)
        assertEquals(RecipeDeletionStatus.DELETING, viewModel.deletionStatus())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 削除を始めたRecipeがなくなったら結果を待たずに閉じる() = runTest {
        val results = MutableStateFlow<ObserveRecipeResult>(found())
        val viewModel = recipeViewModel(observeRecipe = { results }, deleteRecipe = { awaitCancellation() })
        subscribe(viewModel)
        viewModel.requestDeletion()
        viewModel.confirmDeletion()

        results.value = ObserveRecipeResult.RecipeNoLongerExists

        assertEquals(RecipeUiState.Closed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 削除して閉じる間も追加を元に戻せる() = runTest {
        val results = MutableStateFlow<ObserveRecipeResult>(found())
        val undoableRecipeAdditions = UndoableRecipeAdditions()
        var undone: List<SessionRecipeId>? = null
        val viewModel = recipeViewModel(
            observeRecipe = { results },
            deleteRecipe = { awaitCancellation() },
            undoAddingRecipes = {
                undone = it
                UndoAddingRecipesToShoppingSessionResult.Undone
            },
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
        subscribe(viewModel)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))
        viewModel.requestDeletion()
        viewModel.confirmDeletion()
        results.value = ObserveRecipeResult.RecipeNoLongerExists

        viewModel.undoAddition()

        assertEquals(listOf(SessionRecipeId("session-recipe-1")), undone)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 削除の途中で画面が閉じてもそのRecipeの残った編集だけを消す() = runTest {
        val leftover = LeftoverRecipeEdit(name = "生姜焼き", isDraft = false, memo = "", ingredients = emptyList())
        val otherKey = LeftoverRecipeEditKey.OfRecipe(RecipeId("recipe-2"))
        val store = FakeLeftoverRecipeEditStore(LeftoverRecipeEditKey.OfRecipe(RecipeId("recipe-1")) to leftover, otherKey to leftover)
        val finishDeletion = CompletableDeferred<Unit>()
        var deletedRecipeId: RecipeId? = null
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            deleteRecipe = {
                finishDeletion.await()
                deletedRecipeId = it
                DeleteRecipeResult.Deleted
            },
            leftoverRecipeEditStore = store,
        )
        subscribe(viewModel)
        viewModel.requestDeletion()
        viewModel.confirmDeletion()

        viewModel.viewModelScope.cancel()
        finishDeletion.complete(Unit)

        assertEquals(RecipeId("recipe-1"), deletedRecipeId)
        assertEquals(setOf<LeftoverRecipeEditKey>(otherKey), store.edits.value.keys)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 削除に失敗したら残った編集を消さずに知らせる() = runTest {
        val key = LeftoverRecipeEditKey.OfRecipe(RecipeId("recipe-1"))
        val store = FakeLeftoverRecipeEditStore(key to LeftoverRecipeEdit(name = "生姜焼き", isDraft = false, memo = "", ingredients = emptyList()))
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            deleteRecipe = { DeleteRecipeResult.Unexpected(IllegalStateException()) },
            leftoverRecipeEditStore = store,
        )
        subscribe(viewModel)

        viewModel.requestDeletion()
        viewModel.confirmDeletion()

        assertEquals(RecipeDeletionStatus.FAILED, viewModel.deletionStatus())
        assertEquals(setOf<LeftoverRecipeEditKey>(key), store.edits.value.keys)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 削除の失敗を知らせ終えたら削除を始める前に戻す() = runTest {
        val viewModel = recipeViewModel(
            observeRecipe = { flowOf(found()) },
            deleteRecipe = { DeleteRecipeResult.Unexpected(IllegalStateException()) },
        )
        subscribe(viewModel)
        viewModel.requestDeletion()
        viewModel.confirmDeletion()
        assertEquals(RecipeDeletionStatus.FAILED, viewModel.deletionStatus())

        viewModel.discardDeletionFailure()

        assertEquals(RecipeDeletionStatus.NOT_REQUESTED, viewModel.deletionStatus())
    }
}

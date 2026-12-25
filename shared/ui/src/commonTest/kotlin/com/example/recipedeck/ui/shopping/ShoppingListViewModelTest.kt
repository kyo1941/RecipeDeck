package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingListItem
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.shopping.FinishShoppingResult
import com.example.recipedeck.usecase.shopping.FinishShoppingUseCase
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemPurchasedResult
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemPurchasedUseCase
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemSourcesExcludedResult
import com.example.recipedeck.usecase.shopping.MarkShoppingListItemSourcesExcludedUseCase
import com.example.recipedeck.usecase.shopping.ObserveShoppingListResult
import com.example.recipedeck.usecase.shopping.ObserveShoppingListUseCase
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.UndoAddingRecipesToShoppingSessionUseCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

@OptIn(ExperimentalCoroutinesApi::class)
class ShoppingListViewModelTest {
    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private val undoableRecipeAdditions = UndoableRecipeAdditions()
    private val exclusionRequests = mutableListOf<Pair<Set<ShoppingListItemSourceId>, Boolean>>()
    private val undoRequests = mutableListOf<List<SessionRecipeId>>()

    private fun shoppingListViewModel(
        observeShoppingList: ObserveShoppingListUseCase,
        markShoppingListItemPurchased: MarkShoppingListItemPurchasedUseCase = MarkShoppingListItemPurchasedUseCase { _, _ ->
            MarkShoppingListItemPurchasedResult.Marked
        },
        undoAddingRecipes: UndoAddingRecipesToShoppingSessionUseCase = UndoAddingRecipesToShoppingSessionUseCase {
            undoRequests += it
            UndoAddingRecipesToShoppingSessionResult.Undone
        },
        finishShopping: FinishShoppingUseCase = FinishShoppingUseCase { FinishShoppingResult.Finished },
        markSourcesExcluded: MarkShoppingListItemSourcesExcludedUseCase = MarkShoppingListItemSourcesExcludedUseCase { sourceIds, isExcluded ->
            exclusionRequests += sourceIds to isExcluded
            MarkShoppingListItemSourcesExcludedResult.Marked(sourceIds)
        },
    ) = ShoppingListViewModel(
        observeShoppingList = observeShoppingList,
        markShoppingListItemPurchased = markShoppingListItemPurchased,
        markSourcesExcluded = markSourcesExcluded,
        undoAddingRecipes = undoAddingRecipes,
        finishShopping = finishShopping,
        undoableRecipeAdditions = undoableRecipeAdditions,
    )

    private fun TestScope.shownViewModel(
        vararg items: ShoppingListItem,
        finishShopping: FinishShoppingUseCase = FinishShoppingUseCase { FinishShoppingResult.Finished },
        undoAddingRecipes: UndoAddingRecipesToShoppingSessionUseCase = UndoAddingRecipesToShoppingSessionUseCase {
            undoRequests += it
            UndoAddingRecipesToShoppingSessionResult.Undone
        },
        markSourcesExcluded: MarkShoppingListItemSourcesExcludedUseCase = MarkShoppingListItemSourcesExcludedUseCase { sourceIds, isExcluded ->
            exclusionRequests += sourceIds to isExcluded
            MarkShoppingListItemSourcesExcludedResult.Marked(sourceIds)
        },
        markShoppingListItemPurchased: MarkShoppingListItemPurchasedUseCase = MarkShoppingListItemPurchasedUseCase { _, _ ->
            MarkShoppingListItemPurchasedResult.Marked
        },
    ): ShoppingListViewModel {
        val viewModel = shoppingListViewModel(
            observeShoppingList = { flowOf(ObserveShoppingListResult.Listed(persistentListOf(*items))) },
            markShoppingListItemPurchased = markShoppingListItemPurchased,
            markSourcesExcluded = markSourcesExcluded,
            undoAddingRecipes = undoAddingRecipes,
            finishShopping = finishShopping,
        )
        subscribe(viewModel)
        return viewModel
    }

    private val ShoppingListViewModel.shown: ShoppingListUiState.Shown
        get() = uiState.value as? ShoppingListUiState.Shown ?: fail("買い物リストが表示されていない")

    private fun shoppingListItem(displayName: String, vararg sources: ShoppingListItemSource) = ShoppingListItem(
        sessionItemId = SessionItemId("session-item-$displayName"),
        displayName = NotBlankString.of(displayName) ?: fail("表示名が空白になっている"),
        itemId = null,
        sources = persistentListOf(*sources),
    )

    private fun recipeSource(
        id: String,
        amount: Amount?,
        isExcluded: Boolean = false,
        isPurchased: Boolean = false,
        sourceRecipeId: String = "mapo-tofu",
        recipeName: String = "麻婆豆腐",
    ) = ShoppingListItemSource.FromRecipe(
        id = ShoppingListItemSourceId(id),
        sessionRecipeId = SessionRecipeId("session-recipe-$id"),
        sourceRecipeId = RecipeId(sourceRecipeId),
        recipeName = NotBlankString.of(recipeName) ?: fail("Recipe 名が空白になっている"),
        amount = amount,
        isExcluded = isExcluded,
        isPurchased = isPurchased,
    )

    private fun manualSource(id: String, amount: Amount?) =
        ShoppingListItemSource.Manual(ShoppingListItemSourceId(id), amount, isPurchased = false)

    private fun amount(numerator: Long, denominator: Long, notation: QuantityNotation, unit: AmountUnit?) =
        Amount(Quantity.of(numerator, denominator) ?: fail("数量にならない"), notation, unit)

    private fun fraction(numerator: Long, denominator: Long, unit: AmountUnit? = AmountUnit.PIECE) =
        amount(numerator, denominator, QuantityNotation.FRACTION, unit)

    private fun decimal(numerator: Long, denominator: Long = 1, unit: AmountUnit? = AmountUnit.PIECE) =
        amount(numerator, denominator, QuantityNotation.DECIMAL, unit)

    private fun TestScope.combinedAmountOf(vararg sources: ShoppingListItemSource): CombinedAmount {
        return shownViewModel(shoppingListItem("長ネギ", *sources)).shown.items.single().combinedAmount
    }

    private fun TestScope.shownSourcesOf(vararg sources: ShoppingListItemSource): List<ShoppingListItemSourceUiModel> =
        shownViewModel(shoppingListItem("長ネギ", *sources)).shown.items.single().sources

    private fun shownRecipeSource(recipeName: String, vararg combined: ShoppingListItemSource.FromRecipe) =
        ShoppingListItemSourceUiModel.FromRecipe(
            recipeId = combined.first().sourceRecipeId,
            recipeName = recipeName,
            combinedAmount = CombinedAmount.of(combined.toList()),
            sourceIds = combined.map { it.id }.toSet(),
        )

    private val ShoppingListUiState.itemNames: List<String>
        get() = (this as? ShoppingListUiState.Shown ?: fail("買い物リストが表示されていない")).items.map { it.displayName }

    private fun TestScope.subscribe(viewModel: ShoppingListViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            launch { viewModel.uiState.collect {} }
            viewModel.showsPurchaseSaveFailure.collect {}
        }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 最初の結果が届くまでは読み込み中になる() = runTest {
        val results = MutableSharedFlow<ObserveShoppingListResult>()
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)

        assertEquals(ShoppingListUiState.Loading, viewModel.uiState.value)

        results.emit(ObserveShoppingListResult.NoActiveSession)

        assertEquals(ShoppingListUiState.NoActiveSession, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 進行中のSessionが無ければそのことを状態にする() = runTest {
        val viewModel = shoppingListViewModel(observeShoppingList = { flowOf(ObserveShoppingListResult.NoActiveSession) })
        subscribe(viewModel)

        assertEquals(ShoppingListUiState.NoActiveSession, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物項目を買い物リストの順に表示名と内訳を付けて状態にする() = runTest {
        val negiSource = recipeSource("negi-1", fraction(1, 2))
        val items = persistentListOf(
            shoppingListItem("長ネギ", negiSource, recipeSource("negi-excluded", fraction(1, 3), isExcluded = true)),
            shoppingListItem("ごま油", recipeSource("oil-excluded", amount = null, isExcluded = true)),
            shoppingListItem("豆腐", recipeSource("tofu-1", amount = null)),
        )
        val viewModel = shoppingListViewModel(observeShoppingList = { flowOf(ObserveShoppingListResult.Listed(items)) })
        subscribe(viewModel)

        val state = viewModel.uiState.value as? ShoppingListUiState.Shown ?: fail("買い物リストが表示されていない")
        assertEquals(listOf("長ネギ", "豆腐"), state.items.map { it.displayName })
        assertEquals(listOf(SessionItemId("session-item-長ネギ"), SessionItemId("session-item-豆腐")), state.items.map { it.sessionItemId })
        assertEquals(listOf<ShoppingListItemSourceUiModel>(shownRecipeSource("麻婆豆腐", negiSource)), state.items.first().sources)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ単位の分量は足して合わせた分量にする() = runTest {
        val combined = combinedAmountOf(recipeSource("1", fraction(1, 2)), recipeSource("2", fraction(1, 3)), manualSource("3", fraction(1, 6)))

        assertEquals(persistentListOf(fraction(1, 1)), combined.amounts)
        assertEquals(false, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 小数どうしを足して整数になっても分数を合わせた分量は小数で見せる() = runTest {
        val combined = combinedAmountOf(
            recipeSource("1", decimal(1, 2)),
            recipeSource("2", decimal(1, 2)),
            recipeSource("3", fraction(1, 2)),
        )

        assertEquals(persistentListOf(decimal(3, 2)), combined.amounts)
        assertEquals(false, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 除外した内訳は合わせた分量に数えない() = runTest {
        val combined = combinedAmountOf(recipeSource("1", fraction(1, 2)), recipeSource("2", fraction(1, 3), isExcluded = true))

        assertEquals(persistentListOf(fraction(1, 2)), combined.amounts)
        assertEquals(false, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 購入済みの内訳も合わせた分量に数える() = runTest {
        val combined = combinedAmountOf(recipeSource("1", fraction(1, 2), isPurchased = true), recipeSource("2", fraction(1, 3)))

        assertEquals(persistentListOf(fraction(5, 6)), combined.amounts)
        assertEquals(false, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 単位の違う分量は足さずに最初に現れた順に並べる() = runTest {
        val combined = combinedAmountOf(
            recipeSource("1", decimal(200, unit = AmountUnit.GRAM)),
            recipeSource("2", decimal(1, unit = null)),
            recipeSource("3", decimal(100, unit = AmountUnit.GRAM)),
            recipeSource("4", decimal(1, unit = AmountUnit.KILOGRAM)),
        )

        assertEquals(
            persistentListOf(decimal(300, unit = AmountUnit.GRAM), decimal(1, unit = null), decimal(1, unit = AmountUnit.KILOGRAM)),
            combined.amounts,
        )
        assertEquals(false, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量のない内訳は0として足さずに分量のない内訳があることを残す() = runTest {
        val combined = combinedAmountOf(recipeSource("1", fraction(1, 2)), recipeSource("2", amount = null))

        assertEquals(persistentListOf(fraction(1, 2)), combined.amounts)
        assertEquals(true, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 除外した分量のない内訳は分量のない内訳として数えない() = runTest {
        val combined = combinedAmountOf(recipeSource("1", fraction(1, 2)), recipeSource("2", amount = null, isExcluded = true))

        assertEquals(persistentListOf(fraction(1, 2)), combined.amounts)
        assertEquals(false, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 足すと桁があふれる分量は足さずに並べる() = runTest {
        val large = fraction(Long.MAX_VALUE - 1, 1)
        val combined = combinedAmountOf(recipeSource("1", large), recipeSource("2", large), recipeSource("3", fraction(1, 1)))

        assertEquals(persistentListOf(fraction(Long.MAX_VALUE, 1), large), combined.amounts)
        assertEquals(false, combined.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeを何度か足した内訳は最初に足した位置で1件にまとめ最後に足した回の名前を出す() = runTest {
        val first = recipeSource("1", fraction(1, 2))
        val misoSoup = recipeSource("2", fraction(1, 3), sourceRecipeId = "miso-soup", recipeName = "味噌汁")
        val renamed = recipeSource("3", fraction(1, 4), recipeName = "辛い麻婆豆腐")
        val manual = manualSource("4", fraction(1, 1))

        assertEquals(
            listOf(
                shownRecipeSource("辛い麻婆豆腐", first, renamed),
                shownRecipeSource("味噌汁", misoSoup),
                ShoppingListItemSourceUiModel.Manual(fraction(1, 1)),
            ),
            shownSourcesOf(first, misoSoup, renamed, manual),
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前が同じでも別のRecipeから来た内訳はまとめない() = runTest {
        val mapoTofu = recipeSource("1", fraction(1, 2))
        val anotherMapoTofu = recipeSource("2", fraction(1, 3), sourceRecipeId = "another-mapo-tofu")

        assertEquals(
            listOf<ShoppingListItemSourceUiModel>(shownRecipeSource("麻婆豆腐", mapoTofu), shownRecipeSource("麻婆豆腐", anotherMapoTofu)),
            shownSourcesOf(mapoTofu, anotherMapoTofu),
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeの内訳をまとめるとき除外した内訳は分量にも名前にも使わない() = runTest {
        val toBuy = recipeSource("1", fraction(1, 2))
        val excluded = recipeSource("2", fraction(1, 3), isExcluded = true, recipeName = "辛い麻婆豆腐")

        assertEquals(listOf<ShoppingListItemSourceUiModel>(shownRecipeSource("麻婆豆腐", toBuy)), shownSourcesOf(toBuy, excluded))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じRecipeの内訳をまとめても同じ単位だけを足し分量のない回があることを残す() = runTest {
        val source = shownSourcesOf(
            recipeSource("1", fraction(1, 2)),
            recipeSource("2", decimal(100, unit = AmountUnit.GRAM)),
            recipeSource("3", amount = null),
            recipeSource("4", fraction(1, 2)),
        ).single() as? ShoppingListItemSourceUiModel.FromRecipe ?: fail("Recipe 由来の内訳になっていない")

        assertEquals(persistentListOf(fraction(1, 1), decimal(100, unit = AmountUnit.GRAM)), source.combinedAmount.amounts)
        assertEquals(true, source.combinedAmount.hasUnspecifiedAmount)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 読み込みに失敗したらそのことを状態にする() = runTest {
        val viewModel = shoppingListViewModel(
            observeShoppingList = { flowOf(ObserveShoppingListResult.Unexpected(IllegalStateException())) },
        )
        subscribe(viewModel)

        assertEquals(ShoppingListUiState.LoadFailed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 表示した後に読み込みに失敗しても表示しているリストとチェックを残す() = runTest {
        val results = MutableSharedFlow<ObserveShoppingListResult>()
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)
        results.emit(listed(negi(isPurchased = false)))
        viewModel.togglePurchased(negiId)

        results.emit(ObserveShoppingListResult.Unexpected(IllegalStateException()))

        assertEquals(listOf("長ネギ"), viewModel.uiState.value.itemNames)
        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示した後に読み込みに失敗してもチェックを切り替えられる() = runTest {
        val results = MutableSharedFlow<ObserveShoppingListResult>()
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)
        results.emit(listed(negi(isPurchased = true)))
        results.emit(ObserveShoppingListResult.Unexpected(IllegalStateException()))

        viewModel.togglePurchased(negiId)

        assertEquals(false, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示した後に読み込みに失敗しても次に成功したら新しいリストを出す() = runTest {
        val results = MutableSharedFlow<ObserveShoppingListResult>()
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)
        results.emit(listed(negi(isPurchased = false)))
        results.emit(ObserveShoppingListResult.Unexpected(IllegalStateException()))

        results.emit(listed(shoppingListItem("豆腐", recipeSource("tofu-1", amount = null))))

        assertEquals(listOf("豆腐"), viewModel.uiState.value.itemNames)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 再試行すると買い物リストを読み直して新しい結果を状態にする() = runTest {
        var calls = 0
        val viewModel = shoppingListViewModel(
            observeShoppingList = {
                calls++
                if (calls == 1) {
                    flowOf(ObserveShoppingListResult.Unexpected(IllegalStateException()))
                } else {
                    flowOf(ObserveShoppingListResult.NoActiveSession)
                }
            },
        )
        subscribe(viewModel)
        assertEquals(ShoppingListUiState.LoadFailed, viewModel.uiState.value)

        viewModel.retry()

        assertEquals(ShoppingListUiState.NoActiveSession, viewModel.uiState.value)
        assertEquals(2, calls)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 除外していない内訳がすべて購入済みなら買い物項目を購入済みにする() = runTest {
        val viewModel = shownViewModel(
            shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2), isPurchased = true), recipeSource("2", fraction(1, 3), isExcluded = true)),
            shoppingListItem("豆腐", recipeSource("3", fraction(1, 1), isPurchased = true), recipeSource("4", fraction(1, 1))),
        )

        assertEquals(listOf(true, false), viewModel.shown.items.map { it.isPurchased })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 全内訳が除外されていれば進行中のSessionの買い物リストを空で表示する() = runTest {
        val viewModel = shownViewModel(shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2), isExcluded = true)))

        assertEquals(ShoppingListUiState.Shown(persistentListOf(), ShoppingListOperation.NotRequested), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 全内訳が除外された品目を切り替えようとしても購入の記録を要求しない() = runTest {
        var markCount = 0
        val viewModel = shownViewModel(
            shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2), isExcluded = true)),
            markShoppingListItemPurchased = { _, _ ->
                markCount++
                MarkShoppingListItemPurchasedResult.SourceNoLongerExists
            },
        )

        viewModel.togglePurchased(negiId)

        assertEquals(0, markCount)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 買う内訳が追加されると非表示だった品目を未購入で表示する() = runTest {
        val excluded = recipeSource("1", fraction(1, 2), isExcluded = true)
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(shoppingListItem("長ネギ", excluded)))
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)

        assertEquals(ShoppingListUiState.Shown(persistentListOf(), ShoppingListOperation.NotRequested), viewModel.uiState.value)

        val added = recipeSource("2", fraction(1, 3))
        results.value = listed(shoppingListItem("長ネギ", excluded, added))

        val item = viewModel.shown.items.single()
        assertEquals(negiId, item.sessionItemId)
        assertEquals<ShoppingListItemSourceUiModel>(shownRecipeSource("麻婆豆腐", added), item.sources.single())
        assertEquals(false, item.isPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 切り替えると今の値の反対を買う内訳と一緒に渡す() = runTest {
        val requests = mutableListOf<Pair<Set<ShoppingListItemSourceId>, Boolean>>()
        val viewModel = shownViewModel(
            shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2))),
            shoppingListItem("豆腐", recipeSource("2", fraction(1, 1), isPurchased = true)),
            markShoppingListItemPurchased = { sourceIds, isPurchased ->
                requests += sourceIds to isPurchased
                MarkShoppingListItemPurchasedResult.Marked
            },
        )

        viewModel.togglePurchased(SessionItemId("session-item-長ネギ"))
        viewModel.togglePurchased(SessionItemId("session-item-豆腐"))

        assertEquals(listOf(setOf(ShoppingListItemSourceId("1")) to true, setOf(ShoppingListItemSourceId("2")) to false), requests)
    }

    private class HeldMarkShoppingListItemPurchased : MarkShoppingListItemPurchasedUseCase {
        val requests = mutableListOf<Pair<Set<ShoppingListItemSourceId>, Boolean>>()
        private val pendingResults = mutableListOf<CompletableDeferred<MarkShoppingListItemPurchasedResult>>()

        override suspend fun invoke(sourceIds: Set<ShoppingListItemSourceId>, isPurchased: Boolean): MarkShoppingListItemPurchasedResult {
            requests += sourceIds to isPurchased
            val result = CompletableDeferred<MarkShoppingListItemPurchasedResult>()
            pendingResults += result
            return result.await()
        }

        fun finish(index: Int, result: MarkShoppingListItemPurchasedResult = MarkShoppingListItemPurchasedResult.Marked) {
            pendingResults[index].complete(result)
        }
    }

    private val negiId = SessionItemId("session-item-長ネギ")
    private val negiSources = setOf(ShoppingListItemSourceId("1"))
    private val tofuSources = setOf(ShoppingListItemSourceId("tofu"))
    private val tofuId = SessionItemId("session-item-豆腐")

    private fun negi(isPurchased: Boolean) = shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2), isPurchased = isPurchased))

    private fun listed(vararg items: ShoppingListItem) = ObserveShoppingListResult.Listed(persistentListOf(*items))

    private fun TestScope.observedViewModel(
        results: MutableStateFlow<ObserveShoppingListResult>,
        markShoppingListItemPurchased: MarkShoppingListItemPurchasedUseCase,
    ): ShoppingListViewModel {
        val viewModel = shoppingListViewModel(observeShoppingList = { results }, markShoppingListItemPurchased = markShoppingListItemPurchased)
        subscribe(viewModel)
        return viewModel
    }

    private val ShoppingListViewModel.isNegiPurchased: Boolean
        get() = shown.items.single { it.sessionItemId == negiId }.isPurchased

    @Test
    @TestCase(Situation.NORMAL)
    fun 押すと記録が届く前に押した値を表示する() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = observedViewModel(results, HeldMarkShoppingListItemPurchased())

        viewModel.togglePurchased(negiId)

        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 書き終わる前に続けて押すと押した順にすべて書く() = runTest {
        val tofu = shoppingListItem("豆腐", manualSource("tofu", amount = null))
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false), tofu))
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = observedViewModel(results, mark)

        viewModel.togglePurchased(negiId)
        viewModel.togglePurchased(tofuId)
        viewModel.togglePurchased(negiId)
        assertEquals(false, viewModel.isNegiPurchased)

        assertEquals(listOf(negiSources to true), mark.requests)
        mark.finish(0)
        assertEquals(listOf(negiSources to true, tofuSources to true), mark.requests)
        mark.finish(1)
        assertEquals(listOf(negiSources to true, tofuSources to true, negiSources to false), mark.requests)
        mark.finish(2)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 最初に読んだ記録を内訳ごとに持ち後から届く記録で上書きしない() = runTest {
        val purchased = recipeSource("1", fraction(1, 2), isPurchased = true)
        val manual = manualSource("2", amount = null)
        val excluded = recipeSource("3", amount = null, isExcluded = true)
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(shoppingListItem("長ネギ", purchased, manual, excluded)))
        val viewModel = observedViewModel(results) { _, _ -> MarkShoppingListItemPurchasedResult.Marked }

        results.value = listed(shoppingListItem("長ネギ", purchased.copy(isPurchased = false), manual.copy(isPurchased = true), excluded))
        assertEquals(false, viewModel.isNegiPurchased)
        results.value = listed(shoppingListItem("長ネギ", purchased.copy(isPurchased = false)))
        assertEquals(true, viewModel.isNegiPurchased)
        results.value = listed(shoppingListItem("長ネギ", manual.copy(isPurchased = true)))
        assertEquals(false, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 押した値を内訳ごとに持ち後から届く記録で上書きしない() = runTest {
        val purchased = recipeSource("1", fraction(1, 2), isPurchased = true)
        val manual = manualSource("2", amount = null)
        val excluded = recipeSource("3", amount = null, isExcluded = true)
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(shoppingListItem("長ネギ", purchased, manual, excluded)))
        val viewModel = observedViewModel(results) { _, _ -> MarkShoppingListItemPurchasedResult.Marked }

        viewModel.togglePurchased(negiId)
        results.value = listed(shoppingListItem("長ネギ", purchased, manual.copy(isPurchased = true), excluded))
        results.value = listed(shoppingListItem("長ネギ", purchased.copy(isPurchased = false), manual, excluded))

        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 除外した内訳が増えても品目は購入済みのままにする() = runTest {
        val original = recipeSource("1", fraction(1, 2))
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(shoppingListItem("長ネギ", original)))
        val viewModel = observedViewModel(results) { _, _ -> MarkShoppingListItemPurchasedResult.Marked }
        viewModel.togglePurchased(negiId)

        results.value = listed(shoppingListItem("長ネギ", original, recipeSource("2", fraction(1, 3), isExcluded = true)))

        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 別のRecipeから買う内訳が増えると既存の内訳のチェックを保ったまま品目は未購入に戻る() = runTest {
        val original = recipeSource("1", fraction(1, 2))
        val excluded = recipeSource("2", fraction(1, 3), isExcluded = true)
        val added = recipeSource("3", fraction(1, 4), sourceRecipeId = "miso-soup", recipeName = "味噌汁")
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(shoppingListItem("長ネギ", original)))
        val viewModel = observedViewModel(results) { _, _ -> MarkShoppingListItemPurchasedResult.Marked }
        viewModel.togglePurchased(negiId)

        results.value = listed(shoppingListItem("長ネギ", original, excluded, added))
        assertEquals(false, viewModel.isNegiPurchased)
        results.value = listed(shoppingListItem("長ネギ", original, excluded))
        assertEquals(true, viewModel.isNegiPurchased)
        results.value = listed(shoppingListItem("長ネギ", original, excluded, added))
        assertEquals(false, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買う内訳が増えて未購入に戻った品目をもう一度購入済みにできる() = runTest {
        val original = recipeSource("1", fraction(1, 2))
        val added = recipeSource("3", fraction(1, 4), sourceRecipeId = "miso-soup", recipeName = "味噌汁")
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(shoppingListItem("長ネギ", original)))
        val viewModel = observedViewModel(results) { _, _ -> MarkShoppingListItemPurchasedResult.Marked }
        viewModel.togglePurchased(negiId)
        results.value = listed(shoppingListItem("長ネギ", original, added))

        viewModel.togglePurchased(negiId)

        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 監視を張り直して読み込みに失敗しても押したチェックを保つ() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        val subscription = subscribe(viewModel)
        viewModel.togglePurchased(negiId)

        subscription.cancel()
        advanceTimeBy(5_001)
        results.value = ObserveShoppingListResult.Unexpected(IllegalStateException())
        subscribe(viewModel)
        runCurrent()

        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 張り直した監視が失敗した後に届いた記録でも押したチェックを上書きしない() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        val subscription = subscribe(viewModel)
        viewModel.togglePurchased(negiId)
        subscription.cancel()
        advanceTimeBy(5_001)
        results.value = ObserveShoppingListResult.Unexpected(IllegalStateException())
        subscribe(viewModel)
        runCurrent()

        results.value = listed(negi(isPurchased = false))

        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 新しいViewModelではチェックを記録から復元する() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)
        viewModel.togglePurchased(negiId)

        val newViewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(newViewModel)

        assertEquals(false, newViewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 記録できなくても押した値を表示し続ける() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = observedViewModel(results, mark)

        viewModel.togglePurchased(negiId)
        mark.finish(0, MarkShoppingListItemPurchasedResult.Unexpected(IllegalStateException()))
        results.value = listed(negi(isPurchased = false), shoppingListItem("豆腐", recipeSource("tofu-1", amount = null)))

        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 記録しなかった想定内の結果でもチェックを戻さない() = runTest {
        val results = listOf(
            MarkShoppingListItemPurchasedResult.NoActiveSession,
            MarkShoppingListItemPurchasedResult.SourceNoLongerExists,
        )
        results.forEach { result ->
            val viewModel = observedViewModel(MutableStateFlow(listed(negi(isPurchased = false)))) { _, _ -> result }

            viewModel.togglePurchased(negiId)

            assertEquals(true, viewModel.isNegiPurchased, "$result")
        }
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE, confirmsStepByStep = true)
    fun 保存の知らせを出し切ったらその後の保存失敗は知らせない() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = observedViewModel(results, mark)

        viewModel.togglePurchased(negiId)
        mark.finish(0, MarkShoppingListItemPurchasedResult.Unexpected(IllegalStateException()))
        assertEquals(true, viewModel.showsPurchaseSaveFailure.value)

        viewModel.finishPurchaseSaveFailureNotice()
        assertEquals(false, viewModel.showsPurchaseSaveFailure.value)

        viewModel.togglePurchased(negiId)
        mark.finish(1, MarkShoppingListItemPurchasedResult.Unexpected(IllegalStateException()))
        assertEquals(false, viewModel.showsPurchaseSaveFailure.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 保存の知らせの途中で離れたらチェックを保ったまま知らせるのをやめる() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false)) { _, _ ->
            MarkShoppingListItemPurchasedResult.Unexpected(IllegalStateException())
        }
        viewModel.togglePurchased(negiId)
        assertEquals(true, viewModel.showsPurchaseSaveFailure.value)

        viewModel.interruptPurchaseSaveFailureNotice()

        assertEquals(false, viewModel.showsPurchaseSaveFailure.value)
        assertEquals(true, viewModel.isNegiPurchased)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 保存の知らせの途中で離れた後も次の保存失敗は知らせる() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false)) { _, _ ->
            MarkShoppingListItemPurchasedResult.Unexpected(IllegalStateException())
        }
        viewModel.togglePurchased(negiId)
        viewModel.interruptPurchaseSaveFailureNotice()

        viewModel.togglePurchased(negiId)

        assertEquals(true, viewModel.showsPurchaseSaveFailure.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 記録できたら失敗を知らせない() = runTest {
        val viewModel = observedViewModel(MutableStateFlow(listed(negi(isPurchased = false)))) { _, _ -> MarkShoppingListItemPurchasedResult.Marked }

        viewModel.togglePurchased(negiId)

        assertEquals(false, viewModel.showsPurchaseSaveFailure.value)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 記録しなかった想定内の結果では失敗を知らせない() = runTest {
        val results = listOf(
            MarkShoppingListItemPurchasedResult.NoActiveSession,
            MarkShoppingListItemPurchasedResult.SourceNoLongerExists,
        )
        results.forEach { result ->
            val viewModel = observedViewModel(MutableStateFlow(listed(negi(isPurchased = false)))) { _, _ -> result }

            viewModel.togglePurchased(negiId)

            assertEquals(false, viewModel.showsPurchaseSaveFailure.value, "$result")
        }
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Sessionがなくなった後に読み込みに失敗しても前のリストを出さない() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = observedViewModel(results, HeldMarkShoppingListItemPurchased())

        results.value = ObserveShoppingListResult.NoActiveSession
        results.value = ObserveShoppingListResult.Unexpected(IllegalStateException())

        assertEquals(ShoppingListUiState.NoActiveSession, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存の知らせを出し終えた後に途中で離れたと届いても出し直さない() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false)) { _, _ ->
            MarkShoppingListItemPurchasedResult.Unexpected(IllegalStateException())
        }
        viewModel.togglePurchased(negiId)

        viewModel.finishPurchaseSaveFailureNotice()
        viewModel.interruptPurchaseSaveFailureNotice()
        viewModel.togglePurchased(negiId)

        assertEquals(false, viewModel.showsPurchaseSaveFailure.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 画面を見ていない間も買い物リストの変化を状態に反映し続ける() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        val subscription = subscribe(viewModel)

        subscription.cancel()
        advanceTimeBy(5_001)
        results.value = listed(negi(isPurchased = false), shoppingListItem("豆腐", recipeSource("tofu-1", amount = null)))

        assertEquals(listOf("長ネギ", "豆腐"), viewModel.uiState.value.itemNames)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストから追加したら元に戻す対象にする() = runTest {
        val viewModel = shownViewModel()
        val addition = UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-1"), SessionRecipeId("session-recipe-2")))

        undoableRecipeAdditions.notifyAdded(addition)

        assertEquals(ShoppingListUndoTarget.RecipeAddition(addition.sessionRecipeIds), viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 元に戻すと追加した分をまとめて渡して対象を捨てる() = runTest {
        val viewModel = shownViewModel()
        val addedIds = persistentListOf(SessionRecipeId("session-recipe-1"), SessionRecipeId("session-recipe-2"))
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(addedIds))

        viewModel.undo()

        assertEquals(listOf<List<SessionRecipeId>>(addedIds), undoRequests)
        assertNull(viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun チェックの保存が終わってから元に戻すを実行する() = runTest {
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = shownViewModel(negi(isPurchased = false), markShoppingListItemPurchased = mark)
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-1"))))

        viewModel.togglePurchased(negiId)
        viewModel.undo()

        assertEquals(emptyList(), undoRequests)
        mark.finish(0)
        assertEquals(listOf(listOf(SessionRecipeId("session-recipe-1"))), undoRequests)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 元に戻すのに失敗しても保存失敗の知らせは出さない() = runTest {
        val viewModel = shownViewModel(
            undoAddingRecipes = { UndoAddingRecipesToShoppingSessionResult.Unexpected(IllegalStateException()) },
        )
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-1"))))

        viewModel.undo()

        assertEquals(false, viewModel.showsPurchaseSaveFailure.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeの画面から追加した知らせは受けない() = runTest {
        val viewModel = shownViewModel()

        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromRecipe(RecipeId("recipe-1"), SessionRecipeId("session-recipe-1")))

        assertNull(viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Snackbarを閉じたら元に戻す対象を捨てる() = runTest {
        val viewModel = shownViewModel()
        val addition = UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-1")))
        undoableRecipeAdditions.notifyAdded(addition)

        viewModel.discardUndoTargetIfStill(ShoppingListUndoTarget.RecipeAddition(addition.sessionRecipeIds))

        assertNull(viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 前の追加のSnackbarを閉じても次の追加の対象は残す() = runTest {
        val viewModel = shownViewModel()
        val first = UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-1")))
        val second = UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-2")))
        undoableRecipeAdditions.notifyAdded(first)
        undoableRecipeAdditions.notifyAdded(second)

        viewModel.discardUndoTargetIfStill(ShoppingListUndoTarget.RecipeAddition(first.sessionRecipeIds))

        assertEquals(ShoppingListUndoTarget.RecipeAddition(second.sessionRecipeIds), viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 画面を離れたら元に戻す対象を捨てて元に戻さない() = runTest {
        val viewModel = shownViewModel()
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-1"))))

        viewModel.discardUndoTarget()
        viewModel.undo()

        assertNull(viewModel.undoTarget.value)
        assertEquals(emptyList(), undoRequests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物を終える前に確かめる() = runTest {
        var finishCount = 0
        val viewModel = shownViewModel(negi(isPurchased = false), finishShopping = {
            finishCount++
            FinishShoppingResult.Finished
        })

        viewModel.requestFinish()

        assertEquals(ShoppingListOperation.ConfirmingFinish, viewModel.shown.operation)
        assertEquals(0, finishCount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 終えるのを確かめている途中で買い物を続けると終えない() = runTest {
        var finishCount = 0
        val viewModel = shownViewModel(negi(isPurchased = false), finishShopping = {
            finishCount++
            FinishShoppingResult.Finished
        })
        viewModel.requestFinish()

        viewModel.cancelFinish()
        viewModel.confirmFinish()

        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
        assertEquals(0, finishCount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 未購入の品目が1つでもあればそのことを状態にする() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false), shoppingListItem("豆腐", recipeSource("tofu-1", amount = null, isPurchased = true)))

        assertEquals(true, viewModel.shown.hasUnpurchasedItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 最後の未購入の品目を購入済みにすると未購入の品目がないことを状態にする() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false), shoppingListItem("豆腐", recipeSource("tofu-1", amount = null, isPurchased = true)))

        viewModel.togglePurchased(negiId)

        assertEquals(false, viewModel.shown.hasUnpurchasedItems)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun チェックの保存が終わってから買い物を終える() = runTest {
        val mark = HeldMarkShoppingListItemPurchased()
        var finishCount = 0
        val viewModel = shownViewModel(
            negi(isPurchased = false),
            finishShopping = {
                finishCount++
                FinishShoppingResult.Finished
            },
            markShoppingListItemPurchased = mark,
        )
        viewModel.togglePurchased(negiId)

        viewModel.requestFinish()
        viewModel.confirmFinish()

        assertEquals(ShoppingListOperation.Finishing, viewModel.shown.operation)
        assertEquals(0, finishCount)
        mark.finish(0)
        assertEquals(1, finishCount)
        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
    }

    @Test
    @TestCase(Situation.REJECTED, confirmsStepByStep = true)
    fun 買い物を終えている途中でもう一度終えようとしても重ねて終えない() = runTest {
        val mark = HeldMarkShoppingListItemPurchased()
        var finishCount = 0
        val viewModel = shownViewModel(
            negi(isPurchased = false),
            finishShopping = {
                finishCount++
                FinishShoppingResult.Finished
            },
            markShoppingListItemPurchased = mark,
        )
        viewModel.togglePurchased(negiId)
        viewModel.requestFinish()
        viewModel.confirmFinish()

        viewModel.requestFinish()
        viewModel.confirmFinish()

        assertEquals(ShoppingListOperation.Finishing, viewModel.shown.operation)
        mark.finish(0)
        assertEquals(1, finishCount)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 買い物を終えられなければ知らせてリストを残す() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false), finishShopping = { FinishShoppingResult.Unexpected(IllegalStateException()) })

        viewModel.requestFinish()
        viewModel.confirmFinish()

        assertEquals(true, viewModel.showsFinishFailure.value)
        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
        assertEquals(listOf("長ネギ"), viewModel.uiState.value.itemNames)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 買い物を終えられなかった知らせを閉じたら知らせ終える() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false), finishShopping = { FinishShoppingResult.Unexpected(IllegalStateException()) })
        viewModel.requestFinish()
        viewModel.confirmFinish()
        assertEquals(true, viewModel.showsFinishFailure.value)

        viewModel.discardFinishFailure()

        assertEquals(false, viewModel.showsFinishFailure.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 失敗を知らせている間にもう一度終えようとすると知らせを閉じて確かめ直す() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false), finishShopping = { FinishShoppingResult.Unexpected(IllegalStateException()) })
        viewModel.requestFinish()
        viewModel.confirmFinish()

        viewModel.requestFinish()

        assertEquals(ShoppingListOperation.ConfirmingFinish, viewModel.shown.operation)
        assertEquals(false, viewModel.showsFinishFailure.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE, confirmsStepByStep = true)
    fun もう一度終えようとしてまた失敗したら知らせ直す() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false), finishShopping = { FinishShoppingResult.Unexpected(IllegalStateException()) })
        viewModel.requestFinish()
        viewModel.confirmFinish()
        viewModel.requestFinish()
        assertEquals(ShoppingListOperation.ConfirmingFinish, viewModel.shown.operation)

        viewModel.confirmFinish()

        assertEquals(true, viewModel.showsFinishFailure.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物を終えたら直前の追加を元に戻す対象を捨てる() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = true))
        undoableRecipeAdditions.notifyAdded(UndoableRecipeAddition.FromShoppingList(persistentListOf(SessionRecipeId("session-recipe-1"))))

        viewModel.requestFinish()
        viewModel.confirmFinish()

        assertNull(viewModel.undoTarget.value)
        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 確かめている間にSessionがなくなったら次のSessionでは確かめ直さない() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = observedViewModel(results, HeldMarkShoppingListItemPurchased())
        viewModel.requestFinish()

        results.value = ObserveShoppingListResult.NoActiveSession
        results.value = listed(negi(isPurchased = false))

        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 失敗を知らせている間にSessionがなくなったら次のSessionでは知らせない() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = shoppingListViewModel(
            observeShoppingList = { results },
            finishShopping = { FinishShoppingResult.Unexpected(IllegalStateException()) },
        )
        subscribe(viewModel)
        viewModel.requestFinish()
        viewModel.confirmFinish()
        assertEquals(true, viewModel.showsFinishFailure.value)

        results.value = ObserveShoppingListResult.NoActiveSession
        results.value = listed(negi(isPurchased = false))

        assertEquals(false, viewModel.showsFinishFailure.value)
    }

    private fun negiFromTwoRecipes() = shoppingListItem(
        "長ネギ",
        recipeSource("mapo-1", fraction(1, 2)),
        recipeSource("mapo-2", fraction(1, 2)),
        recipeSource("miso-1", fraction(1, 3), sourceRecipeId = "miso-soup", recipeName = "味噌汁"),
        recipeSource("excluded", fraction(1, 3), isExcluded = true),
    )

    private fun sourceIds(vararg ids: String) = ids.map { ShoppingListItemSourceId(it) }.toSet()

    private val ShoppingListViewModel.choosing: ShoppingListOperation.ChoosingSourcesToRemove
        get() = shown.operation as? ShoppingListOperation.ChoosingSourcesToRemove ?: fail("どのレシピの分を外すかを選んでいない")

    @Test
    @TestCase(Situation.NORMAL)
    fun 一つのRecipeから来た品目は選ばせずに外して元に戻す対象にする() = runTest {
        val viewModel = shownViewModel(shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2)), recipeSource("2", fraction(1, 2))))

        viewModel.requestRemoval(negiId)

        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
        assertEquals(listOf(sourceIds("1", "2") to true), exclusionRequests)
        assertEquals(ShoppingListUndoTarget.ItemRemoval("長ネギ", sourceIds("1", "2"), isWholeItem = true), viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 外した品目を元に戻すと外した内訳を戻して対象を捨てる() = runTest {
        val viewModel = shownViewModel(shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2)), recipeSource("2", fraction(1, 2))))
        viewModel.requestRemoval(negiId)

        viewModel.undo()

        assertEquals(sourceIds("1", "2") to false, exclusionRequests.last())
        assertNull(viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 複数のRecipeから来た品目は買う内訳のRecipeをすべて選んだ状態で選ばせる() = runTest {
        val viewModel = shownViewModel(negiFromTwoRecipes())

        viewModel.requestRemoval(negiId)

        assertEquals(listOf("麻婆豆腐" to true, "味噌汁" to true), viewModel.choosing.choices.map { it.source.recipeName to it.isSelected })
        assertEquals(sourceIds("mapo-1", "mapo-2", "miso-1"), viewModel.choosing.selectedSourceIds)
        assertEquals(emptyList(), exclusionRequests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選んだRecipeの分だけを外して元に戻す対象にする() = runTest {
        val viewModel = shownViewModel(negiFromTwoRecipes())
        viewModel.requestRemoval(negiId)
        viewModel.toggleRemovalChoice(RecipeId("miso-soup"))

        viewModel.confirmRemoval()

        assertEquals(listOf(sourceIds("mapo-1", "mapo-2") to true), exclusionRequests)
        assertEquals(ShoppingListUndoTarget.ItemRemoval("長ネギ", sourceIds("mapo-1", "mapo-2"), isWholeItem = false), viewModel.undoTarget.value)
        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 外すRecipeを1つも選んでいなければ外さずに選ばせ続ける() = runTest {
        val viewModel = shownViewModel(negiFromTwoRecipes())
        viewModel.requestRemoval(negiId)
        viewModel.toggleRemovalChoice(RecipeId("mapo-tofu"))
        viewModel.toggleRemovalChoice(RecipeId("miso-soup"))

        viewModel.confirmRemoval()

        assertEquals(listOf(false, false), viewModel.choosing.choices.map { it.isSelected })
        assertEquals(emptyList(), exclusionRequests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 外すRecipeを選ぶのをやめると何も外さない() = runTest {
        val viewModel = shownViewModel(negiFromTwoRecipes())
        viewModel.requestRemoval(negiId)

        viewModel.cancelRemoval()

        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
        assertEquals(emptyList(), exclusionRequests)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 外せなければ知らせてリストを残し元に戻す対象にしない() = runTest {
        val viewModel = shownViewModel(
            negi(isPurchased = false),
            markSourcesExcluded = { _, _ -> MarkShoppingListItemSourcesExcludedResult.Unexpected(IllegalStateException()) },
        )

        viewModel.requestRemoval(negiId)

        assertEquals(true, viewModel.showsRemovalFailure.value)
        assertEquals(listOf("長ネギ"), viewModel.uiState.value.itemNames)
        assertNull(viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE, confirmsStepByStep = true)
    fun 外せなかったことを知らせ終えた後にまた失敗したら知らせ直す() = runTest {
        val viewModel = shownViewModel(
            negi(isPurchased = false),
            markSourcesExcluded = { _, _ -> MarkShoppingListItemSourcesExcludedResult.Unexpected(IllegalStateException()) },
        )
        viewModel.requestRemoval(negiId)
        viewModel.discardRemovalFailure()
        assertEquals(false, viewModel.showsRemovalFailure.value)

        viewModel.requestRemoval(negiId)

        assertEquals(true, viewModel.showsRemovalFailure.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 外す保存を待つ間に買い物を終える確認を開いても外せなかったことを知らせる() = runTest {
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = shownViewModel(
            negi(isPurchased = false),
            markSourcesExcluded = { _, _ -> MarkShoppingListItemSourcesExcludedResult.Unexpected(IllegalStateException()) },
            markShoppingListItemPurchased = mark,
        )
        viewModel.togglePurchased(negiId)
        viewModel.requestRemoval(negiId)
        viewModel.requestFinish()

        mark.finish(0)

        assertEquals(true, viewModel.showsRemovalFailure.value)
        assertEquals(ShoppingListOperation.ConfirmingFinish, viewModel.shown.operation)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 買い物を終えられなかった知らせは別の品目を外しても消さない() = runTest {
        val viewModel = shownViewModel(negi(isPurchased = false), finishShopping = { FinishShoppingResult.Unexpected(IllegalStateException()) })
        viewModel.requestFinish()
        viewModel.confirmFinish()

        viewModel.requestRemoval(negiId)

        assertEquals(true, viewModel.showsFinishFailure.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 買い物を終えられなかった知らせは外すRecipeを選び始めても消さない() = runTest {
        val viewModel = shownViewModel(negiFromTwoRecipes(), finishShopping = { FinishShoppingResult.Unexpected(IllegalStateException()) })
        viewModel.requestFinish()
        viewModel.confirmFinish()

        viewModel.requestRemoval(negiId)

        assertEquals(true, viewModel.showsFinishFailure.value)
        assertEquals(sourceIds("mapo-1", "mapo-2", "miso-1"), viewModel.choosing.selectedSourceIds)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun チェックは押したときに表示していた内訳だけを保存に渡す() = runTest {
        val remaining = recipeSource("miso-1", fraction(1, 3), sourceRecipeId = "miso-soup", recipeName = "味噌汁")
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = shownViewModel(
            shoppingListItem("長ネギ", recipeSource("mapo-1", fraction(1, 2), isExcluded = true), remaining),
            markShoppingListItemPurchased = mark,
        )

        viewModel.togglePurchased(negiId)

        assertEquals(listOf(sourceIds("miso-1") to true), mark.requests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 元に戻す対象はその操作で変わった内訳だけにする() = runTest {
        val viewModel = shownViewModel(
            negiFromTwoRecipes(),
            markSourcesExcluded = { _, _ -> MarkShoppingListItemSourcesExcludedResult.Marked(sourceIds("miso-1")) },
        )
        viewModel.requestRemoval(negiId)

        viewModel.confirmRemoval()

        assertEquals(ShoppingListUndoTarget.ItemRemoval("長ネギ", sourceIds("miso-1"), isWholeItem = true), viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 外して変わった内訳がなければ前の元に戻す対象を残す() = runTest {
        val changed = ArrayDeque(listOf(sourceIds("1"), emptySet()))
        val viewModel = shownViewModel(
            negi(isPurchased = false),
            markSourcesExcluded = { _, _ -> MarkShoppingListItemSourcesExcludedResult.Marked(changed.removeFirst()) },
        )
        viewModel.requestRemoval(negiId)

        viewModel.requestRemoval(negiId)

        assertEquals(ShoppingListUndoTarget.ItemRemoval("長ネギ", sourceIds("1"), isWholeItem = true), viewModel.undoTarget.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 押した順にチェックの保存が終わってから品目を外す() = runTest {
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = shownViewModel(negi(isPurchased = false), markShoppingListItemPurchased = mark)
        viewModel.togglePurchased(negiId)
        viewModel.requestRemoval(negiId)
        assertEquals(emptyList(), exclusionRequests)

        mark.finish(0)

        assertEquals(listOf(sourceIds("1") to true), exclusionRequests)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 買い物を終えている途中は品目を外さない() = runTest {
        val mark = HeldMarkShoppingListItemPurchased()
        val viewModel = shownViewModel(negi(isPurchased = false), markShoppingListItemPurchased = mark)
        viewModel.togglePurchased(negiId)
        viewModel.requestFinish()
        viewModel.confirmFinish()

        viewModel.requestRemoval(negiId)
        mark.finish(0)

        assertEquals(emptyList(), exclusionRequests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今回は不要になった品目が戻ると前のチェックのまま表示する() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negi(isPurchased = false)))
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)
        viewModel.togglePurchased(negiId)

        results.value = listed(shoppingListItem("長ネギ", recipeSource("1", fraction(1, 2), isExcluded = true)))
        results.value = listed(negi(isPurchased = false))

        assertEquals(true, viewModel.shown.items.single().isPurchased)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 外すRecipeを選んでいる間にSessionがなくなったら次のSessionでは選ばせない() = runTest {
        val results = MutableStateFlow<ObserveShoppingListResult>(listed(negiFromTwoRecipes()))
        val viewModel = shoppingListViewModel(observeShoppingList = { results })
        subscribe(viewModel)
        viewModel.requestRemoval(negiId)

        results.value = ObserveShoppingListResult.NoActiveSession
        results.value = listed(negiFromTwoRecipes())

        assertEquals(ShoppingListOperation.NotRequested, viewModel.shown.operation)
    }
}

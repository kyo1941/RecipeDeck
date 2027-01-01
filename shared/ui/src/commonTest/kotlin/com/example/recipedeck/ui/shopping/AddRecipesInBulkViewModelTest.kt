package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingListItem
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.recipe.ItemCandidateSearcher
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.item.SearchItemsResult
import com.example.recipedeck.usecase.item.SearchItemsUseCase
import com.example.recipedeck.usecase.recipe.GetRecipeListResult
import com.example.recipedeck.usecase.recipe.GetRecipeListUseCase
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.recipe.GetRecipeUseCase
import com.example.recipedeck.usecase.recipe.RecipeIngredientWithItem
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.GetPlannedShoppingListResult
import com.example.recipedeck.usecase.shopping.RecipeAdditionInput
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AddRecipesInBulkViewModelTest {
    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")
    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")
    private fun multiplier(numerator: Long, denominator: Long = 1): Multiplier = Multiplier.of(numerator, denominator) ?: fail("倍率が作れない")

    private val tofu = Item(ItemId("item-tofu"), notBlank("豆腐"))
    private val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    private val onePiece = Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.PIECE)
    private val halfPork = Amount(quantity(1, 2), QuantityNotation.FRACTION, AmountUnit.GRAM)

    private fun recipe(id: String, name: String, status: RecipeStatus = RecipeStatus.READY, vararg ingredients: RecipeIngredientWithItem) =
        GetRecipeResult.Found(
            recipe = Recipe(
                id = RecipeId(id),
                createdAt = Instant.parse("2026-10-04T10:00:00Z"),
                name = notBlank(name),
                status = status,
                photoRef = null,
                memo = null,
                ingredients = ingredients.map { RecipeIngredient(it.item.id, it.amount) }.let { persistentListOf(*it.toTypedArray()) },
            ),
            ingredients = persistentListOf(*ingredients),
        )

    private val mapoTofu = recipe(
        "recipe-mapo-tofu",
        "麻婆豆腐",
        RecipeStatus.READY,
        RecipeIngredientWithItem(tofu, onePiece),
        RecipeIngredientWithItem(pork, halfPork),
    )
    private val misoSoup = recipe("recipe-miso-soup", "味噌汁")
    private val draft = recipe("recipe-draft", "下書きのレシピ", RecipeStatus.DRAFT)
    private val recipesById = listOf(mapoTofu, misoSoup, draft).associateBy { it.recipe.id }

    private val undoableRecipeAdditions = UndoableRecipeAdditions()
    private var addedInputs: List<RecipeAdditionInput>? = null
    private var previewedInputs: List<RecipeAdditionInput>? = null
    private val addedSessionRecipeIds = persistentListOf(SessionRecipeId("session-recipe-1"))
    private val sessionRecipeInCart = SessionRecipeId("session-recipe-in-cart")
    private val sessionRecipeInList = SessionRecipeId("session-recipe-in-list")
    private val tofuInCart = recipeSource("tofu-in-cart", sessionRecipeInCart, pieces = 2)

    private val listed = GetRecipeListResult.Listed(persistentSetOf(draft.recipe, misoSoup.recipe, mapoTofu.recipe))

    private val listedPreview
        get() = GetPlannedShoppingListResult.Listed(
            items = persistentListOf(
                previewItem("豆腐", recipeSource("tofu-in-list", sessionRecipeInList, pieces = 3, isPurchased = true), tofuInCart),
                previewItem("長ネギ", recipeSource("green-onion-in-list", sessionRecipeInList, pieces = 1, isPurchased = true)),
            ),
            sessionRecipeIds = persistentListOf(sessionRecipeInCart),
        )

    private fun TestScope.viewModel(
        getRecipeList: GetRecipeListUseCase = GetRecipeListUseCase { listed },
        getRecipe: GetRecipeUseCase = GetRecipeUseCase { recipesById[it] ?: GetRecipeResult.RecipeNoLongerExists },
        addResult: AddRecipesToShoppingSessionResult = AddRecipesToShoppingSessionResult.Added(addedSessionRecipeIds, persistentListOf()),
        previewResult: () -> GetPlannedShoppingListResult = { listedPreview },
        searchItems: SearchItemsUseCase = SearchItemsUseCase { SearchItemsResult.Found(persistentListOf()) },
    ): AddRecipesInBulkViewModel {
        val viewModel = AddRecipesInBulkViewModel(
            getRecipeList = getRecipeList,
            getRecipe = getRecipe,
            addRecipesToShoppingSession = { inputs ->
                addedInputs = inputs
                addResult
            },
            getPlannedShoppingList = { inputs ->
                previewedInputs = inputs
                previewResult()
            },
            itemCandidateSearcher = ItemCandidateSearcher(searchItems),
            undoableRecipeAdditions = undoableRecipeAdditions,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun TestScope.viewModelEditingChoosableRecipeWithCoroutinesPending(): AddRecipesInBulkViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = viewModel()
        runCurrent()
        viewModel.editChoosableRecipe(mapoTofu.recipe.id)
        runCurrent()
        viewModel.editorActions.addExtraIngredient()
        runCurrent()
        return viewModel
    }

    private fun TestScope.viewModelEditingCartEntryWithCoroutinesPending(): AddRecipesInBulkViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModel = viewModel()
        runCurrent()
        viewModel.place(mapoTofu.recipe.id)
        runCurrent()
        viewModel.openCart()
        viewModel.editCartEntry(mapoTofu.recipe.id)
        viewModel.editorActions.addExtraIngredient()
        runCurrent()
        return viewModel
    }

    private fun recipeSource(id: String, sessionRecipeId: SessionRecipeId, pieces: Long, isPurchased: Boolean = false) = ShoppingListItemSource.FromRecipe(
        id = ShoppingListItemSourceId(id),
        sessionRecipeId = sessionRecipeId,
        sourceRecipeId = RecipeId("mapo-tofu"),
        recipeName = notBlank("麻婆豆腐"),
        amount = Amount(quantity(pieces), QuantityNotation.DECIMAL, AmountUnit.PIECE),
        isExcluded = false,
        isPurchased = isPurchased,
    )

    private fun previewItem(name: String, vararg sources: ShoppingListItemSource) = ShoppingListItem(
        sessionItemId = SessionItemId("session-item-$name"),
        displayName = notBlank(name),
        itemId = null,
        sources = persistentListOf(*sources),
    )

    private val AddRecipesInBulkViewModel.open: AddRecipesInBulkUiState.Open
        get() = assertIs<AddRecipesInBulkUiState.Open>(uiState.value)

    private val AddRecipesInBulkViewModel.state: AddRecipesInBulkState get() = open.state

    private val AddRecipesInBulkViewModel.lastRemoved: RemovedRecipeCartEntry?
        get() = assertIs<AddRecipesInBulkPage.Cart>(state.page).lastRemoved

    private val AddRecipesInBulkViewModel.editor: SessionRecipeEditorUiState
        get() = when (val page = assertIs<AddRecipesInBulkPage.Editing>(state.page)) {
            is AddRecipesInBulkPage.Editing.ChoosableRecipe -> assertIs<AddRecipesInBulkEditorLoad.Loaded>(page.load).editor
            is AddRecipesInBulkPage.Editing.CartEntry -> page.editor
        }

    private val AddRecipesInBulkViewModel.loadedChoosableEditor: AddRecipesInBulkEditorLoad.Loaded
        get() = assertIs<AddRecipesInBulkEditorLoad.Loaded>(assertIs<AddRecipesInBulkPage.Editing.ChoosableRecipe>(state.page).load)

    private fun AddRecipesInBulkViewModel.entryOf(recipe: GetRecipeResult.Found): RecipeCartEntry =
        state.contents.entries.find { it.recipeId == recipe.recipe.id } ?: fail("カートに ${recipe.recipe.name.value} がない")

    private fun RecipeCartEntry.inputs(): List<SessionIngredientInput> = toShoppingListAdditionInput().ingredients

    private fun tofuInput(quantity: Quantity, notation: QuantityNotation = QuantityNotation.DECIMAL, isExcluded: Boolean = false) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(tofu.id), quantity, notation, AmountUnit.PIECE), isExcluded)

    private fun porkInput(quantity: Quantity, isExcluded: Boolean = false) =
        SessionIngredientInput(IngredientInput(ItemInput.Selected(pork.id), quantity, QuantityNotation.FRACTION, AmountUnit.GRAM), isExcluded)

    @Test
    @TestCase(Situation.NORMAL)
    fun 下書きを除いたRecipeを名前の順に倍率1で並べる() = runTest {
        val viewModel = viewModel()

        assertEquals(listOf("味噌汁", "麻婆豆腐"), viewModel.open.choosableRecipes.map { it.name })
        assertEquals(listOf(multiplier(1), multiplier(1)), viewModel.open.choosableRecipes.map { it.multiplierToApply })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Recipeの一覧は開いたときに1回だけ読みカートに入れても読み直さない() = runTest {
        var readCount = 0
        val viewModel = viewModel(
            getRecipeList = {
                readCount++
                listed
            },
        )

        viewModel.place(mapoTofu.recipe.id)

        assertEquals(listOf(mapoTofu.recipe.id), viewModel.state.contents.entries.map { it.recipeId })
        assertEquals(1, readCount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率を上げるとそのRecipeの行だけに上げた倍率を示す() = runTest {
        val viewModel = viewModel()

        viewModel.increaseMultiplier(mapoTofu.recipe.id)

        assertEquals(listOf(multiplier(1), multiplier(2)), viewModel.open.choosableRecipes.map { it.multiplierToApply })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選んだ倍率を掛けた分量でカートに入れる() = runTest {
        val viewModel = viewModel()
        viewModel.increaseMultiplier(mapoTofu.recipe.id)

        viewModel.place(mapoTofu.recipe.id)

        val entry = viewModel.entryOf(mapoTofu)
        assertEquals(multiplier(2), entry.appliedMultiplier)
        assertEquals(listOf(tofuInput(quantity(2)), porkInput(quantity(1))), entry.inputs())
        assertEquals(listOf("豆腐", "豚ひき肉"), entry.ingredientsToBuy.map { it.name })
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Recipeが見つからなければカートに入れずまた入れられる状態に戻す() = runTest {
        val viewModel = viewModel(getRecipe = { GetRecipeResult.RecipeNoLongerExists })

        viewModel.place(mapoTofu.recipe.id)

        assertTrue(viewModel.state.contents.isEmpty)
        assertFalse(viewModel.open.choosableRecipes.single { it.id == mapoTofu.recipe.id }.isPlacing)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選ぶ一覧からの調整は行で選んだ倍率から始める() = runTest {
        val viewModel = viewModel()
        viewModel.increaseMultiplier(mapoTofu.recipe.id)

        viewModel.editChoosableRecipe(mapoTofu.recipe.id)

        assertEquals(multiplier(2), viewModel.loadedChoosableEditor.multiplier.multiplierToApply)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料を調整してカートに入れると今回だけ足す材料には倍率を掛けず選ぶ一覧に戻る() = runTest {
        val viewModel = viewModel()
        viewModel.editChoosableRecipe(mapoTofu.recipe.id)
        viewModel.selectEditorMultiplier(multiplier(3))
        val actions = viewModel.editorActions
        actions.changeExcluded(viewModel.editor.form.recipeIngredients.last().key, isExcluded = true)
        actions.addExtraIngredient()
        val extraKey = viewModel.editor.form.extraIngredients.rows.single().key
        actions.changeExtraIngredientName(extraKey, "長ねぎ")
        actions.changeExtraIngredientQuantity(extraKey, TextFieldValue("1"))
        actions.save()

        assertIs<AddRecipesInBulkPage.Choosing>(viewModel.state.page)
        assertEquals(multiplier(3), viewModel.entryOf(mapoTofu).appliedMultiplier)
        assertEquals(
            listOf(
                tofuInput(quantity(3)),
                porkInput(quantity(3, 2), isExcluded = true),
                SessionIngredientInput(IngredientInput(ItemInput.Typed("長ねぎ"), quantity(1), QuantityNotation.DECIMAL, unit = null), isExcluded = false),
            ),
            viewModel.entryOf(mapoTofu).inputs(),
        )
        assertEquals(listOf("豆腐", "長ねぎ"), viewModel.entryOf(mapoTofu).ingredientsToBuy.map { it.name })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選ぶ一覧からの調整で倍率だけ変えて閉じようとすると破棄を確かめる() = runTest {
        val viewModel = viewModel()
        viewModel.editChoosableRecipe(mapoTofu.recipe.id)
        viewModel.selectEditorMultiplier(multiplier(2))

        viewModel.editorActions.requestClose()

        assertTrue(viewModel.editor.isConfirmingDiscard)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選ぶ一覧からの調整を破棄するとカートに入れずに選ぶ一覧に戻る() = runTest {
        val viewModel = viewModel()
        viewModel.editChoosableRecipe(mapoTofu.recipe.id)
        viewModel.selectEditorMultiplier(multiplier(2))
        viewModel.editorActions.requestClose()

        viewModel.editorActions.discard()

        assertIs<AddRecipesInBulkPage.Choosing>(viewModel.state.page)
        assertTrue(viewModel.state.contents.isEmpty)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 名前がなく分量がある今回だけの材料があればカートに入れずその欄を示す() = runTest {
        val viewModel = viewModel()
        viewModel.editChoosableRecipe(mapoTofu.recipe.id)
        val actions = viewModel.editorActions
        actions.addExtraIngredient()
        val extraKey = viewModel.editor.form.extraIngredients.rows.single().key
        actions.changeExtraIngredientQuantity(extraKey, TextFieldValue("1"))

        actions.save()

        assertEquals(setOf(extraKey), viewModel.editor.extraIngredientKeysRequiringName)
        assertTrue(viewModel.state.contents.entries.isEmpty())
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 材料の候補を探している間に調整をやめると検索を取り消す() = runTest {
        var isSearching = false
        val viewModel = viewModel(searchItems = {
            isSearching = true
            try {
                awaitCancellation()
            } finally {
                isSearching = false
            }
        })
        viewModel.editChoosableRecipe(mapoTofu.recipe.id)
        viewModel.editorActions.addExtraIngredient()
        viewModel.editorActions.changeExtraIngredientName(viewModel.editor.form.extraIngredients.rows.single().key, "長ねぎ")
        assertTrue(isSearching)

        viewModel.editorActions.discard()

        assertIs<AddRecipesInBulkPage.Choosing>(viewModel.state.page)
        assertFalse(isSearching)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun カートの1件の材料の候補を探している間に編集をやめると検索を取り消す() = runTest {
        var isSearching = false
        val viewModel = viewModel(searchItems = {
            isSearching = true
            try {
                awaitCancellation()
            } finally {
                isSearching = false
            }
        })
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()
        viewModel.editCartEntry(mapoTofu.recipe.id)
        viewModel.editorActions.addExtraIngredient()
        viewModel.editorActions.changeExtraIngredientName(viewModel.editor.form.extraIngredients.rows.single().key, "長ねぎ")
        assertTrue(isSearching)

        viewModel.editorActions.discard()

        assertIs<AddRecipesInBulkPage.Cart>(viewModel.state.page)
        assertFalse(isSearching)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選ぶ一覧からの調整で打った材料名はコルーチンを待たずに画面に戻る() = runTest {
        val viewModel = viewModelEditingChoosableRecipeWithCoroutinesPending()
        val key = viewModel.editor.form.extraIngredients.rows.single().key

        viewModel.editorActions.changeExtraIngredientName(key, "長ねぎ")

        assertEquals("長ねぎ", viewModel.editor.form.extraIngredients.rows.single().ingredient.name)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選ぶ一覧からの調整で打ったRecipeの材料の分量はコルーチンを待たずに画面に戻る() = runTest {
        val viewModel = viewModelEditingChoosableRecipeWithCoroutinesPending()
        val key = viewModel.editor.form.recipeIngredients.first().key

        viewModel.editorActions.changeRecipeIngredientQuantity(key, TextFieldValue("12"))

        assertEquals("12", viewModel.editor.form.recipeIngredients.first().quantity.text)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選ぶ一覧からの調整で打った今回だけ足す材料の分量はコルーチンを待たずに画面に戻る() = runTest {
        val viewModel = viewModelEditingChoosableRecipeWithCoroutinesPending()
        val key = viewModel.editor.form.extraIngredients.rows.single().key

        viewModel.editorActions.changeExtraIngredientQuantity(key, TextFieldValue("12"))

        assertEquals("12", viewModel.editor.form.extraIngredients.rows.single().ingredient.quantity.text)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの1件の編集で打った材料名はコルーチンを待たずに画面に戻る() = runTest {
        val viewModel = viewModelEditingCartEntryWithCoroutinesPending()
        val key = viewModel.editor.form.extraIngredients.rows.single().key

        viewModel.editorActions.changeExtraIngredientName(key, "長ねぎ")

        assertEquals("長ねぎ", viewModel.editor.form.extraIngredients.rows.single().ingredient.name)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの1件の編集で打ったRecipeの材料の分量はコルーチンを待たずに画面に戻る() = runTest {
        val viewModel = viewModelEditingCartEntryWithCoroutinesPending()
        val key = viewModel.editor.form.recipeIngredients.first().key

        viewModel.editorActions.changeRecipeIngredientQuantity(key, TextFieldValue("12"))

        assertEquals("12", viewModel.editor.form.recipeIngredients.first().quantity.text)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの1件の編集で打った今回だけ足す材料の分量はコルーチンを待たずに画面に戻る() = runTest {
        val viewModel = viewModelEditingCartEntryWithCoroutinesPending()
        val key = viewModel.editor.form.extraIngredients.rows.single().key

        viewModel.editorActions.changeExtraIngredientQuantity(key, TextFieldValue("12"))

        assertEquals("12", viewModel.editor.form.extraIngredients.rows.single().ingredient.quantity.text)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの1件の編集は足し込んだ分量から始める() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()

        viewModel.editCartEntry(mapoTofu.recipe.id)

        assertIs<AddRecipesInBulkPage.Editing.CartEntry>(viewModel.state.page)
        assertEquals(listOf("1", "1/2"), viewModel.editor.form.recipeIngredients.map { it.quantity.text })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの1件の編集を終えると倍率を変えずにその1件を置き換えてカートに戻る() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()
        viewModel.editCartEntry(mapoTofu.recipe.id)

        viewModel.editorActions.changeRecipeIngredientQuantity(viewModel.editor.form.recipeIngredients.first().key, TextFieldValue("3"))
        viewModel.editorActions.save()

        assertIs<AddRecipesInBulkPage.Cart>(viewModel.state.page)
        assertEquals(listOf(tofuInput(quantity(3)), porkInput(quantity(1, 2))), viewModel.entryOf(mapoTofu).inputs())
        assertEquals(multiplier(1), viewModel.entryOf(mapoTofu).appliedMultiplier)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの1件で打ちかけの分数を確定すると分量なしになる() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()
        viewModel.editCartEntry(mapoTofu.recipe.id)

        viewModel.editorActions.changeRecipeIngredientQuantity(viewModel.editor.form.recipeIngredients.first().key, TextFieldValue("/120"))
        viewModel.editorActions.save()

        val entry = viewModel.entryOf(mapoTofu)
        assertNull(entry.recipeIngredients.first().amount)
        assertEquals(listOf(RecipeCartIngredient("豆腐", amount = null), RecipeCartIngredient("豚ひき肉", halfPork)), entry.ingredientsToBuy)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 打ちかけの分数を確定したカートの1件を開き直すと空欄になる() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()
        viewModel.editCartEntry(mapoTofu.recipe.id)
        viewModel.editorActions.changeRecipeIngredientQuantity(viewModel.editor.form.recipeIngredients.first().key, TextFieldValue("/120"))
        viewModel.editorActions.save()

        viewModel.editCartEntry(mapoTofu.recipe.id)

        assertEquals("", viewModel.editor.form.recipeIngredients.first().quantity.text)
        assertNull(viewModel.editor.form.recipeIngredients.first().unit)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 外したRecipeは直前の1件だけを元の位置に戻せる() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.place(misoSoup.recipe.id)
        viewModel.openCart()

        viewModel.remove(mapoTofu.recipe.id)
        viewModel.remove(misoSoup.recipe.id)
        assertTrue(viewModel.state.contents.entries.isEmpty())
        viewModel.undoRemoval()

        assertEquals(listOf(misoSoup.recipe.id), viewModel.state.contents.entries.map { it.recipeId })
        assertNull(viewModel.lastRemoved)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートが空なら確かめずに閉じる() = runTest {
        val viewModel = viewModel()

        viewModel.requestClose()

        assertEquals(AddRecipesInBulkUiState.Closed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun Recipeの一覧を読み終える前でも閉じられる() = runTest {
        val viewModel = viewModel(getRecipeList = { awaitCancellation() })

        assertEquals(AddRecipesInBulkUiState.Loading, viewModel.uiState.value)
        viewModel.requestClose()

        assertEquals(AddRecipesInBulkUiState.Closed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 閉じた後にRecipeの一覧を読み終えても開き直さない() = runTest {
        val listRead = CompletableDeferred<GetRecipeListResult>()
        val viewModel = viewModel(getRecipeList = { listRead.await() })
        viewModel.requestClose()

        listRead.complete(listed)

        assertEquals(AddRecipesInBulkUiState.Closed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun Recipeの一覧を読むのに失敗したらそのことを示す() = runTest {
        val viewModel = viewModel(getRecipeList = { GetRecipeListResult.Unexpected(IllegalStateException("保存先から読み込めない")) })

        assertEquals(AddRecipesInBulkUiState.LoadFailed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun Recipeの一覧を読むのに失敗しても読み直せる() = runTest {
        var listResult: GetRecipeListResult = GetRecipeListResult.Unexpected(IllegalStateException("保存先から読み込めない"))
        val viewModel = viewModel(getRecipeList = { listResult })
        assertEquals(AddRecipesInBulkUiState.LoadFailed, viewModel.uiState.value)

        listResult = listed
        viewModel.retry()

        assertEquals(listOf("味噌汁", "麻婆豆腐"), viewModel.open.choosableRecipes.map { it.name })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストに追加する前に確かめる() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()

        viewModel.requestShoppingListAddition()

        assertEquals(AddRecipesInBulkPage.Cart(isConfirmingShoppingListAddition = true), viewModel.state.page)
        assertNull(addedInputs)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 追加を確かめている途中で何もしないを選ぶと追加しない() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()
        viewModel.requestShoppingListAddition()

        viewModel.cancelShoppingListAddition()

        assertEquals(AddRecipesInBulkPage.Cart(), viewModel.state.page)
        assertNull(addedInputs)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 追加するを選ぶとカートの中身をまとめて追加する() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.place(misoSoup.recipe.id)
        viewModel.openCart()

        viewModel.requestShoppingListAddition()
        viewModel.confirmShoppingListAddition()

        assertEquals(
            listOf(
                RecipeAdditionInput(mapoTofu.recipe.id, multiplier(1), listOf(tofuInput(quantity(1)), porkInput(quantity(1, 2)))),
                RecipeAdditionInput(misoSoup.recipe.id, multiplier(1), emptyList()),
            ),
            addedInputs,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 追加できたら買い物リストから追加したと知らせて閉じる() = runTest {
        val received = mutableListOf<UndoableRecipeAddition>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { undoableRecipeAdditions.added.collect { received += it } }
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()

        viewModel.requestShoppingListAddition()
        viewModel.confirmShoppingListAddition()

        assertEquals<List<UndoableRecipeAddition>>(listOf(UndoableRecipeAddition.FromShoppingList(addedSessionRecipeIds)), received)
        assertEquals(AddRecipesInBulkUiState.Closed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 確かめる前に追加しようとしても追加しない() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()

        viewModel.confirmShoppingListAddition()

        assertEquals(AddRecipesInBulkPage.Cart(), viewModel.state.page)
        assertNull(addedInputs)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 想定内のどの理由で追加できなくてもカートを残して失敗を示す() = runTest {
        val rejections = listOf(
            AddRecipesToShoppingSessionResult.RecipeIsDraft(additionIndex = 0),
            AddRecipesToShoppingSessionResult.RecipeNoLongerExists(additionIndex = 0),
            AddRecipesToShoppingSessionResult.SelectedItemNoLongerExists(additionIndex = 0, ingredientIndexes = persistentListOf(0)),
            AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired(additionIndex = 0, ingredientIndexes = persistentListOf(0)),
        )
        for (rejection in rejections) {
            val viewModel = viewModel(addResult = rejection)
            viewModel.place(mapoTofu.recipe.id)
            viewModel.openCart()

            viewModel.requestShoppingListAddition()
            viewModel.confirmShoppingListAddition()

            assertEquals(AddRecipesInBulkPage.Cart(saveStatus = SaveStatus.Failed), viewModel.state.page, "$rejection")
            assertEquals(1, viewModel.state.contents.entries.size, "$rejection")
        }
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 追加に失敗したらカートを残して失敗を示す() = runTest {
        val viewModel = viewModel(addResult = AddRecipesToShoppingSessionResult.Unexpected(IllegalStateException("保存先に書き込めない")))
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()

        viewModel.requestShoppingListAddition()
        viewModel.confirmShoppingListAddition()

        assertEquals(AddRecipesInBulkPage.Cart(saveStatus = SaveStatus.Failed), viewModel.state.page)
        assertEquals(1, viewModel.state.contents.entries.size)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの分だけの見え方は足した後の買い物リストからカートのSession内のRecipeの内訳だけを残し内訳のない品目を出さない() = runTest {
        val viewModel = viewModel()

        viewModel.place(mapoTofu.recipe.id)

        val preview = assertIs<RecipeCartPreview.Shown>(viewModel.open.preview)
        assertEquals(listOf("豆腐"), preview.itemsInCart.map { it.displayName })
        assertEquals(CombinedAmount.of(listOf(tofuInCart)), preview.itemsInCart.single().combinedAmount)
        assertEquals(listOf("豆腐", "長ネギ"), preview.itemsAfterShoppingListAddition.map { it.displayName })
        assertEquals(viewModel.state.contents.toShoppingListAdditionInputs(), previewedInputs)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今のリストと合わせた見え方はカートの買う分がある品目を足す前に購入済みでも追加する品目として示す() = runTest {
        val planned = GetPlannedShoppingListResult.Listed(
            items = persistentListOf(
                previewItem("カートだけの品目", tofuInCart),
                previewItem("リストで未購入の品目", recipeSource("unpurchased", sessionRecipeInList, pieces = 1), tofuInCart),
                previewItem("リストで購入済みの品目", recipeSource("purchased", sessionRecipeInList, pieces = 1, isPurchased = true), tofuInCart),
            ),
            sessionRecipeIds = persistentListOf(sessionRecipeInCart),
        )
        val viewModel = viewModel(previewResult = { planned })

        viewModel.place(mapoTofu.recipe.id)

        val preview = assertIs<RecipeCartPreview.Shown>(viewModel.open.preview)
        assertEquals(List(3) { RecipeCartPreview.ItemStatus.ADDED_FROM_CART }, preview.itemsAfterShoppingListAddition.map { it.status })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 今のリストと合わせた見え方はカートの買う分がない品目を今の購入状態のまま示す() = runTest {
        val excludedInCart = tofuInCart.copy(isExcluded = true)
        val planned = GetPlannedShoppingListResult.Listed(
            items = persistentListOf(
                previewItem("未購入の品目", recipeSource("unpurchased", sessionRecipeInList, pieces = 1)),
                previewItem("購入済みの品目", recipeSource("purchased", sessionRecipeInList, pieces = 1, isPurchased = true)),
                previewItem("カートで除外した未購入の品目", recipeSource("unpurchased-2", sessionRecipeInList, pieces = 1), excludedInCart),
                previewItem("カートで除外した購入済みの品目", recipeSource("purchased-2", sessionRecipeInList, pieces = 1, isPurchased = true), excludedInCart),
            ),
            sessionRecipeIds = persistentListOf(sessionRecipeInCart),
        )
        val viewModel = viewModel(previewResult = { planned })

        viewModel.place(mapoTofu.recipe.id)

        val preview = assertIs<RecipeCartPreview.Shown>(viewModel.open.preview)
        assertEquals(
            listOf(
                RecipeCartPreview.ItemStatus.UNPURCHASED,
                RecipeCartPreview.ItemStatus.PURCHASED,
                RecipeCartPreview.ItemStatus.UNPURCHASED,
                RecipeCartPreview.ItemStatus.PURCHASED,
            ),
            preview.itemsAfterShoppingListAddition.map { it.status },
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートに何も入れていなければ足した後の買い物リストを求めない() = runTest {
        val viewModel = viewModel()

        assertEquals(RecipeCartPreview.Empty, viewModel.open.preview)
        assertNull(previewedInputs)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートを空にしたら足した後の買い物リストを求めない() = runTest {
        val viewModel = viewModel()
        viewModel.place(mapoTofu.recipe.id)
        viewModel.openCart()
        previewedInputs = null

        viewModel.remove(mapoTofu.recipe.id)

        assertEquals(RecipeCartPreview.Empty, viewModel.open.preview)
        assertNull(previewedInputs)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Recipeがなくなっていて足した後の買い物リストを求められなければそのことを示す() = runTest {
        val viewModel = viewModel(previewResult = { GetPlannedShoppingListResult.RecipeNoLongerExists(additionIndex = 0) })

        viewModel.place(mapoTofu.recipe.id)

        assertEquals(RecipeCartPreview.Failed, viewModel.open.preview)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 足した後の買い物リストを読むのに失敗したらそのことを示す() = runTest {
        val viewModel = viewModel(previewResult = { GetPlannedShoppingListResult.Unexpected(IllegalStateException("保存先から読み込めない")) })

        viewModel.place(mapoTofu.recipe.id)

        assertEquals(RecipeCartPreview.Failed, viewModel.open.preview)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 足した後の買い物リストを求められなければカートの中身を変えずにやり直せる() = runTest {
        var previewResult: GetPlannedShoppingListResult = GetPlannedShoppingListResult.Unexpected(IllegalStateException("保存先から読み込めない"))
        val viewModel = viewModel(previewResult = { previewResult })
        viewModel.place(mapoTofu.recipe.id)
        assertEquals(RecipeCartPreview.Failed, viewModel.open.preview)

        previewResult = listedPreview
        viewModel.retryPreview()

        assertIs<RecipeCartPreview.Shown>(viewModel.open.preview)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの見せ方は既定で品目ごとのカートの分だけにする() = runTest {
        assertEquals(RecipeCartView.ITEMS_IN_CART, viewModel().state.view)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートの見せ方を選んだものに変える() = runTest {
        val viewModel = viewModel()

        viewModel.selectView(RecipeCartView.RECIPES)

        assertEquals(RecipeCartView.RECIPES, viewModel.state.view)
    }
}

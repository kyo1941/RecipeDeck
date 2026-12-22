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
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.ui.recipe.ItemCandidateSearcher
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.item.SearchItemsResult
import com.example.recipedeck.usecase.item.SearchItemsUseCase
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.recipe.ObserveRecipeUseCase
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionResult
import com.example.recipedeck.usecase.shopping.AddRecipesToShoppingSessionUseCase
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AddRecipeToShoppingSessionViewModelTest {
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
    private val mapoTofu = ObserveRecipeResult.Found(
        recipe = Recipe(
            id = RecipeId("recipe-1"),
            createdAt = Instant.parse("2026-10-04T10:00:00Z"),
            name = notBlank("麻婆豆腐"),
            status = RecipeStatus.READY,
            photoRef = null,
            memo = null,
            ingredients = persistentListOf(RecipeIngredient(tofu.id, onePiece), RecipeIngredient(pork.id, halfPork)),
        ),
        ingredients = persistentListOf(
            ObserveRecipeResult.Found.Ingredient(tofu, onePiece),
            ObserveRecipeResult.Found.Ingredient(pork, halfPork),
        ),
    )
    private val addedSessionRecipeId = SessionRecipeId("session-recipe-1")

    private val undoableRecipeAdditions = UndoableRecipeAdditions()
    private var addCount = 0
    private var addedMultiplier: Multiplier? = null
    private var addedIngredients: List<SessionIngredientInput>? = null

    private fun viewModel(
        recipe: ObserveRecipeResult = mapoTofu,
        observeRecipe: ObserveRecipeUseCase = ObserveRecipeUseCase { flowOf(recipe) },
        result: suspend () -> AddRecipesToShoppingSessionResult = { AddRecipesToShoppingSessionResult.Added(persistentListOf(addedSessionRecipeId), persistentListOf()) },
        searchItems: SearchItemsUseCase = SearchItemsUseCase { SearchItemsResult.Found(persistentListOf()) },
    ) = AddRecipeToShoppingSessionViewModel(
        recipeId = mapoTofu.recipe.id,
        observeRecipe = observeRecipe,
        addRecipesToShoppingSession = AddRecipesToShoppingSessionUseCase { additions ->
            val addition = additions.single()
            assertEquals(mapoTofu.recipe.id, addition.recipeId)
            addCount++
            addedMultiplier = addition.multiplier
            addedIngredients = addition.ingredients
            result()
        },
        itemCandidateSearcher = ItemCandidateSearcher(searchItems),
        undoableRecipeAdditions = undoableRecipeAdditions,
    )

    private val AddRecipeToShoppingSessionViewModel.editing: AddRecipeToShoppingSessionUiState.Editing
        get() = assertIs<AddRecipeToShoppingSessionUiState.Editing>(uiState.value)

    private val AddRecipeToShoppingSessionViewModel.editor: SessionRecipeEditorUiState
        get() = editing.editor

    private val AddRecipeToShoppingSessionViewModel.quantityTexts: List<String>
        get() = editor.form.recipeIngredients.map { it.quantity.text }

    private fun AddRecipeToShoppingSessionViewModel.addExtra(): Long {
        addExtraIngredient()
        return editor.form.extraIngredients.rows.last().key
    }

    @Test
    fun Recipeを読んで倍率1の分量で材料を並べる() = runTest {
        val viewModel = viewModel()

        val form = viewModel.editor.form
        assertEquals("麻婆豆腐", form.recipeName.value)
        assertEquals(multiplier(1), viewModel.editing.multiplier.multiplierToApply)
        assertEquals(listOf("豆腐", "豚ひき肉"), form.recipeIngredients.map { it.item.displayName.value })
        assertEquals(listOf("1", "1/2"), viewModel.quantityTexts)
        assertTrue(form.extraIngredients.rows.isEmpty())
    }

    @Test
    fun 倍率を選んでも欄の分量は変わらない() = runTest {
        val viewModel = viewModel()
        viewModel.changeRecipeIngredientQuantity(viewModel.editor.form.recipeIngredients.first().key, TextFieldValue("5"))

        viewModel.selectMultiplier(multiplier(3))

        assertEquals(listOf("5", "1/2"), viewModel.quantityTexts)
    }

    @Test
    fun 倍率と材料の最終形を渡し今回だけ足す材料には倍率を掛けず追加できたら閉じる() = runTest {
        val viewModel = viewModel()
        viewModel.selectMultiplier(multiplier(2))
        val porkKey = viewModel.editor.form.recipeIngredients.last().key
        viewModel.changeExcluded(porkKey, isExcluded = true)
        val extraKey = viewModel.addExtra()
        viewModel.changeExtraIngredientName(extraKey, "長ねぎ")
        viewModel.changeExtraIngredientQuantity(extraKey, TextFieldValue("1"))

        viewModel.save()

        assertEquals(multiplier(2), addedMultiplier)
        assertEquals(
            listOf(
                SessionIngredientInput(IngredientInput(ItemInput.Selected(tofu.id), quantity(2), QuantityNotation.DECIMAL, AmountUnit.PIECE), isExcluded = false),
                SessionIngredientInput(IngredientInput(ItemInput.Selected(pork.id), quantity(1), QuantityNotation.FRACTION, AmountUnit.GRAM), isExcluded = true),
                SessionIngredientInput(IngredientInput(ItemInput.Typed("長ねぎ"), quantity(1), QuantityNotation.DECIMAL, unit = null), isExcluded = false),
            ),
            addedIngredients,
        )
        assertEquals(AddRecipeToShoppingSessionUiState.Closed, viewModel.uiState.value)
    }

    @Test
    fun 追加できたら追加したRecipeとSession内のRecipeを流す() = runTest {
        val received = mutableListOf<UndoableRecipeAddition>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { undoableRecipeAdditions.added.collect { received += it } }
        val viewModel = viewModel()

        viewModel.save()

        assertEquals<List<UndoableRecipeAddition>>(listOf(UndoableRecipeAddition.FromRecipe(mapoTofu.recipe.id, addedSessionRecipeId)), received)
    }

    @Test
    fun 倍率を掛けた数量は入力形式を引き継ぎ手で打てる桁を超えても正確に渡す() = runTest {
        val eighth = Amount(quantity(1, 8), QuantityNotation.DECIMAL, AmountUnit.GRAM)
        val viewModel = viewModel(
            recipe = mapoTofu.copy(ingredients = persistentListOf(ObserveRecipeResult.Found.Ingredient(tofu, eighth))),
        )

        viewModel.selectMultiplier(multiplier(1, 4))
        viewModel.save()

        val ingredient = addedIngredients?.single()?.ingredient
        assertEquals(quantity(1, 32), ingredient?.quantity)
        assertEquals(QuantityNotation.DECIMAL, ingredient?.notation)
    }

    @Test
    fun 手で直した数量にも倍率を掛けて渡す() = runTest {
        val viewModel = viewModel()
        viewModel.changeRecipeIngredientQuantity(viewModel.editor.form.recipeIngredients.first().key, TextFieldValue("3"))
        viewModel.selectMultiplier(multiplier(2))

        viewModel.save()

        assertEquals(quantity(6), addedIngredients?.first()?.ingredient?.quantity)
    }

    @Test
    fun 名前がなく分量だけある今回だけの材料は保存を断られたらその行に名前が要ると示す() = runTest {
        val viewModel = viewModel(result = { AddRecipesToShoppingSessionResult.IngredientDisplayNameRequired(additionIndex = 0, persistentListOf(2)) })
        val extraKey = viewModel.addExtra()
        viewModel.changeExtraIngredientQuantity(extraKey, TextFieldValue("1"))

        viewModel.save()

        assertEquals(setOf(extraKey), viewModel.editor.extraIngredientKeysRequiringName)
        assertEquals(SaveStatus.Idle, viewModel.editor.saveStatus)
    }

    @Test
    fun 保存中にもう一度保存しても追加は1回だけで保存中は倍率を変えられない() = runTest {
        val pending = CompletableDeferred<AddRecipesToShoppingSessionResult>()
        val viewModel = viewModel(result = { pending.await() })

        viewModel.save()
        viewModel.selectMultiplier(multiplier(2))
        viewModel.save()
        assertEquals(multiplier(1), viewModel.editing.multiplier.multiplierToApply)
        pending.complete(AddRecipesToShoppingSessionResult.Added(persistentListOf(addedSessionRecipeId), persistentListOf()))

        assertEquals(1, addCount)
    }

    @Test
    fun 追加に失敗したら入力を残して失敗を示す() = runTest {
        val viewModel = viewModel(result = { AddRecipesToShoppingSessionResult.Unexpected(IllegalStateException("disk is full")) })
        viewModel.selectMultiplier(multiplier(2))

        viewModel.save()

        assertEquals(SaveStatus.Failed, viewModel.editor.saveStatus)
        assertEquals(multiplier(2), viewModel.editing.multiplier.multiplierToApply)
    }

    @Test
    fun 追加するときにRecipeが無くなっていたら見つからないことを示す() = runTest {
        val viewModel = viewModel(result = { AddRecipesToShoppingSessionResult.RecipeNoLongerExists(additionIndex = 0) })

        viewModel.save()

        assertEquals(AddRecipeToShoppingSessionUiState.NoLongerExists, viewModel.uiState.value)
    }

    @Test
    fun 何も変えていなければ確かめずに閉じる() = runTest {
        val viewModel = viewModel()

        viewModel.requestClose()

        assertEquals(AddRecipeToShoppingSessionUiState.Closed, viewModel.uiState.value)
    }

    @Test
    fun 変えていれば閉じる前に確かめ破棄すると閉じる() = runTest {
        val viewModel = viewModel()
        viewModel.selectMultiplier(multiplier(2))

        viewModel.requestClose()
        assertTrue(viewModel.editor.isConfirmingDiscard)
        viewModel.discard()

        assertEquals(AddRecipeToShoppingSessionUiState.Closed, viewModel.uiState.value)
    }

    @Test
    fun 倍率を戻せば変えていないことになる() = runTest {
        val viewModel = viewModel()
        viewModel.selectMultiplier(multiplier(2))
        viewModel.selectMultiplier(multiplier(1))

        viewModel.requestClose()

        assertEquals(AddRecipeToShoppingSessionUiState.Closed, viewModel.uiState.value)
    }

    @Test
    fun 今回だけの材料の名前を打つと既存のItemを探して候補にする() = runTest {
        val viewModel = viewModel(searchItems = { keyword -> SearchItemsResult.Found(persistentListOf(pork).takeIf { keyword == "豚" } ?: persistentListOf()) })
        val extraKey = viewModel.addExtra()

        viewModel.changeExtraIngredientName(extraKey, "豚")

        assertEquals<List<Item>?>(listOf(pork), viewModel.editor.shownFoundItems?.items)
    }

    @Test
    fun Recipeが無ければ見つからないことを示す() = runTest {
        val viewModel = viewModel(recipe = ObserveRecipeResult.RecipeNoLongerExists)

        assertEquals(AddRecipeToShoppingSessionUiState.NoLongerExists, viewModel.uiState.value)
    }

    @Test
    fun 読み込みに失敗したら再試行で読み直す() = runTest {
        var results = listOf<ObserveRecipeResult>(ObserveRecipeResult.Unexpected(IllegalStateException("broken")), mapoTofu)
        val viewModel = viewModel(observeRecipe = { flowOf(results.first().also { results = results.drop(1) }) })
        assertEquals(AddRecipeToShoppingSessionUiState.LoadFailed, viewModel.uiState.value)

        viewModel.retry()

        assertEquals("麻婆豆腐", viewModel.editor.form.recipeName.value)
    }
}

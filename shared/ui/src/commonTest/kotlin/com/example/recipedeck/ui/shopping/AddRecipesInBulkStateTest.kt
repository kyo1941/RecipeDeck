package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.TextRange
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
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

class AddRecipesInBulkStateTest {
    private val mapoTofu = RecipeId("recipe-mapo-tofu")
    private val misoSoup = RecipeId("recipe-miso-soup")
    private val tofu = Item(ItemId("item-tofu"), NotBlankString.of("豆腐") ?: fail("空白になっている"))

    private fun quantity(numerator: Long, denominator: Long = 1): Quantity = Quantity.of(numerator, denominator) ?: fail("数量が作れない")
    private fun multiplier(numerator: Long, denominator: Long = 1): Multiplier = Multiplier.of(numerator, denominator) ?: fail("倍率が作れない")

    private fun foundOf(recipeId: RecipeId, vararg ingredients: ObserveRecipeResult.Found.Ingredient): ObserveRecipeResult.Found {
        val recipe = Recipe(
            recipeId,
            createdAt = Instant.parse("2026-10-04T10:00:00Z"),
            NotBlankString.of(recipeId.value) ?: fail("空白になっている"),
            RecipeStatus.READY,
            photoRef = null,
            memo = null,
            persistentListOf(*ingredients.map { RecipeIngredient(it.item.id, it.amount) }.toTypedArray()),
        )
        return ObserveRecipeResult.Found(recipe, persistentListOf(*ingredients))
    }

    private val AddRecipesInBulkState.loadedChoosableEditor: AddRecipesInBulkEditorLoad.Loaded
        get() = assertIs<AddRecipesInBulkEditorLoad.Loaded>(assertIs<AddRecipesInBulkPage.Editing.ChoosableRecipe>(page).load)

    private fun AddRecipesInBulkState.withPlaced(recipeIds: List<RecipeId>): AddRecipesInBulkState =
        recipeIds.fold(this) { state, recipeId -> assertNotNull(state.placementStarted(recipeId)).placementFinished(recipeId, foundOf(recipeId)) }

    private val cartPage: AddRecipesInBulkState get() = AddRecipesInBulkState().withPlaced(listOf(mapoTofu, misoSoup)).cartOpened()

    private val AddRecipesInBulkState.lastRemoved: RemovedRecipeCartEntry? get() = assertIs<AddRecipesInBulkPage.Cart>(page).lastRemoved

    @Test
    fun 倍率は選択肢の端より先へは進まない() {
        val highest = (1..5).fold(AddRecipesInBulkState()) { state, _ -> state.withMultiplierIncreased(mapoTofu) }

        assertEquals(MultiplierChoices.ALL.last(), highest.multiplierToApplyOf(mapoTofu))
        assertFalse(highest.canIncreaseMultiplier(mapoTofu))
        assertEquals(highest, highest.withMultiplierIncreased(mapoTofu))
        assertEquals(MultiplierChoices.DEFAULT, highest.multiplierToApplyOf(misoSoup))
    }

    @Test
    fun カートに入れるとその行で選んだ倍率を掛け終えた倍率として持つ() {
        val placed = AddRecipesInBulkState().withMultiplierIncreased(mapoTofu).withPlaced(listOf(mapoTofu))

        assertEquals(placed.multiplierToApplyOf(mapoTofu), placed.contents.entries.single().appliedMultiplier)
        assertEquals(MultiplierChoices.ALL[MultiplierChoices.ALL.indexOf(MultiplierChoices.DEFAULT) + 1], placed.contents.entries.single().appliedMultiplier)
    }

    @Test
    fun 入れている途中のRecipeと選ぶ一覧の外では入れ始めない() {
        val placing = assertNotNull(AddRecipesInBulkState().placementStarted(mapoTofu))

        assertTrue(placing.isPlacing(mapoTofu))
        assertNull(placing.placementStarted(mapoTofu))
        assertNull(cartPage.placementStarted(mapoTofu))
    }

    @Test
    fun 読み終える前にカートのページへ移っていても入れて入れている途中から外す() {
        val placing = assertNotNull(AddRecipesInBulkState().withPlaced(listOf(misoSoup)).placementStarted(mapoTofu)).cartOpened()

        val placed = placing.placementFinished(mapoTofu, foundOf(mapoTofu))

        assertEquals(listOf(misoSoup, mapoTofu), placed.contents.entries.map { it.recipeId })
        assertFalse(placed.isPlacing(mapoTofu))
    }

    @Test
    fun 入れている途中のRecipeがある間は買い物リストへの追加を始めない() {
        val placing = assertNotNull(AddRecipesInBulkState().withPlaced(listOf(misoSoup)).placementStarted(mapoTofu)).cartOpened()

        assertFalse(placing.canAddToShoppingList)
        assertEquals(placing, placing.shoppingListAdditionRequested())
        assertTrue(placing.placementFinished(mapoTofu, foundOf(mapoTofu)).canAddToShoppingList)
        assertTrue(placing.placementFinished(mapoTofu, ObserveRecipeResult.RecipeNoLongerExists).canAddToShoppingList)
    }

    @Test
    fun 入れている途中に外したRecipeを入れ終えた後に元に戻しても1件のままにする() {
        val placing = assertNotNull(AddRecipesInBulkState().withPlaced(listOf(mapoTofu, misoSoup)).placementStarted(mapoTofu)).cartOpened()

        val restored = placing.removed(mapoTofu).placementFinished(mapoTofu, foundOf(mapoTofu)).removalUndone()

        assertEquals(listOf(mapoTofu, misoSoup), restored.contents.entries.map { it.recipeId })
    }

    @Test
    fun Recipeを読めなかったときは入れずに入れている途中から外す() {
        val placing = assertNotNull(AddRecipesInBulkState().placementStarted(mapoTofu))

        assertEquals(AddRecipesInBulkState(), placing.placementFinished(mapoTofu, ObserveRecipeResult.RecipeNoLongerExists))
        assertEquals(AddRecipesInBulkState(), placing.placementFinished(mapoTofu, ObserveRecipeResult.Unexpected(RuntimeException())))
    }

    @Test
    fun カートは選ぶ一覧で中身があるときだけ見られる() {
        assertFalse(AddRecipesInBulkState().canOpenCart)
        assertEquals(AddRecipesInBulkState(), AddRecipesInBulkState().cartOpened())
        assertFalse(cartPage.canOpenCart)
        assertIs<AddRecipesInBulkPage.Cart>(cartPage.page)
    }

    @Test
    fun 外したRecipeは直前の1件だけを元の位置に戻せる() {
        val removed = cartPage.removed(mapoTofu).removed(misoSoup)

        val undone = removed.removalUndone()

        assertEquals(listOf(misoSoup), undone.contents.entries.map { it.recipeId })
        assertNull(undone.lastRemoved)
        assertEquals(undone, undone.removalUndone())
    }

    @Test
    fun Snackbarを閉じたら戻せなくなるが後から外した1件は閉じた知らせで消えない() {
        val first = cartPage.removed(mapoTofu)
        val firstRemoved = assertNotNull(first.lastRemoved)
        val second = first.removed(misoSoup)

        assertNull(first.removalUndoDiscardedIfStill(firstRemoved).lastRemoved)
        assertEquals(second, second.removalUndoDiscardedIfStill(firstRemoved))
    }

    @Test
    fun 外してからカートを離れると戻ったときに元に戻す対象は残らない() {
        val returned = cartPage.removed(mapoTofu).backToChoosingRequested().cartOpened()

        assertNull(returned.lastRemoved)
    }

    @Test
    fun 保存中は外せず選ぶ一覧へも戻れない() {
        val saving = assertNotNull(cartPage.shoppingListAdditionRequested().shoppingListAdditionConfirmed())

        assertEquals(saving, saving.removed(mapoTofu))
        assertEquals(saving, saving.backToChoosingRequested())
        assertEquals(AddRecipesInBulkStatus.InProgress(saving), saving.closeRequested())
    }

    @Test
    fun カートが空なら確かめずに閉じ中身があれば確かめる() {
        assertEquals(AddRecipesInBulkStatus.Finished, AddRecipesInBulkState().closeRequested())

        val confirming = assertIs<AddRecipesInBulkStatus.InProgress>(AddRecipesInBulkState().withPlaced(listOf(mapoTofu)).closeRequested()).state

        assertEquals(AddRecipesInBulkPage.Choosing(isConfirmingDiscard = true), confirming.page)
        assertEquals(AddRecipesInBulkPage.Choosing(), confirming.discardCancelled().page)
        assertEquals(AddRecipesInBulkStatus.Finished, confirming.discardConfirmed())
    }

    @Test
    fun カートのページで閉じる操作は選ぶ一覧に戻る() {
        assertEquals(AddRecipesInBulkStatus.InProgress(cartPage.copy(page = AddRecipesInBulkPage.Choosing())), cartPage.closeRequested())
    }

    @Test
    fun 追加は確かめてからだけ始め外した1件は忘れる() {
        val removed = cartPage.removed(mapoTofu)
        assertNull(removed.shoppingListAdditionConfirmed())

        val saving = assertNotNull(removed.shoppingListAdditionRequested().shoppingListAdditionConfirmed())

        assertEquals(AddRecipesInBulkPage.Cart(saveStatus = SaveStatus.Saving), saving.page)
        assertFalse(saving.canAddToShoppingList)
    }

    @Test
    fun 追加できたら閉じ追加できなければ失敗を示してカートを残す() {
        val saving = assertNotNull(cartPage.shoppingListAdditionRequested().shoppingListAdditionConfirmed())

        assertEquals(AddRecipesInBulkStatus.Finished, saving.addedToShoppingList())
        val failed = saving.shoppingListAdditionFailed()
        assertEquals(AddRecipesInBulkPage.Cart(saveStatus = SaveStatus.Failed), failed.page)
        assertEquals(saving.contents, failed.contents)
        assertTrue(failed.canAddToShoppingList)
    }

    @Test
    fun 材料の調整は選ぶ一覧とカートのページからだけ始め保存中は始めない() {
        assertIs<AddRecipesInBulkPage.Editing.ChoosableRecipe>(assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu)).page)
        assertNull(cartPage.choosableRecipeEditingStarted(mapoTofu))
        assertIs<AddRecipesInBulkPage.Editing.CartEntry>(cartPage.cartEntryEditingStarted(mapoTofu).page)
        val saving = assertNotNull(cartPage.shoppingListAdditionRequested().shoppingListAdditionConfirmed())
        assertEquals(saving, saving.cartEntryEditingStarted(mapoTofu))
    }

    @Test
    fun 入れている途中のRecipeはカートの1件からは調整を始めないが選ぶ一覧の行からは始められる() {
        val choosing = assertNotNull(AddRecipesInBulkState().withPlaced(listOf(mapoTofu, misoSoup)).placementStarted(mapoTofu))
        val cart = choosing.cartOpened()

        assertFalse(cart.canEditCartEntry(mapoTofu))
        assertEquals(cart, cart.cartEntryEditingStarted(mapoTofu))
        assertTrue(cart.canEditCartEntry(misoSoup))
        assertIs<AddRecipesInBulkPage.Editing.CartEntry>(cart.cartEntryEditingStarted(misoSoup).page)
        assertIs<AddRecipesInBulkPage.Editing.CartEntry>(cart.placementFinished(mapoTofu, foundOf(mapoTofu)).cartEntryEditingStarted(mapoTofu).page)

        val editingWhilePlacing = assertNotNull(choosing.choosableRecipeEditingStarted(mapoTofu))
            .editorLoadFinished(mapoTofu, foundOf(mapoTofu))
            .placementFinished(mapoTofu, foundOf(mapoTofu))
        val finished = assertNotNull(editingWhilePlacing.editingFinished())

        assertEquals(multiplier(3), finished.contents.entries.first { it.recipeId == mapoTofu }.appliedMultiplier)
    }

    @Test
    fun 選ぶ一覧から開いた調整は読み終えたRecipeを行で選んだ倍率で編集し読めなければやり直せる() {
        val loading = assertNotNull(AddRecipesInBulkState().withMultiplierIncreased(mapoTofu).choosableRecipeEditingStarted(mapoTofu))

        val loaded = loading.editorLoadFinished(mapoTofu, foundOf(mapoTofu))
        val failed = loading.editorLoadFinished(mapoTofu, ObserveRecipeResult.Unexpected(RuntimeException()))

        assertEquals(loading.multiplierToApplyOf(mapoTofu), loaded.loadedChoosableEditor.multiplier.multiplierToApply)
        assertNull(loaded.editorLoadRetried())
        assertEquals(loading, failed.editorLoadRetried())
    }

    @Test
    fun 選ぶ一覧からの調整を終えると選んだ倍率でカートに入れて選ぶ一覧に戻りやめると中身を変えない() {
        val editing = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
            .editorLoadFinished(mapoTofu, foundOf(mapoTofu))
            .withEditorMultiplierSelected(multiplier(2))

        val placed = assertNotNull(editing.editingFinished())
        val dropped = editing.editingCancelled()

        assertEquals(AddRecipesInBulkPage.Choosing(), placed.page)
        assertEquals(listOf(mapoTofu), placed.contents.entries.map { it.recipeId })
        assertEquals(multiplier(2), placed.contents.entries.single().appliedMultiplier)
        assertEquals(AddRecipesInBulkState(), dropped)
    }

    @Test
    fun 選ぶ一覧からの調整は倍率だけ変えても閉じるときに確かめ元の倍率に戻せば確かめずに戻る() {
        val opened = assertNotNull(AddRecipesInBulkState().withMultiplierIncreased(mapoTofu).choosableRecipeEditingStarted(mapoTofu))
            .editorLoadFinished(mapoTofu, foundOf(mapoTofu))
        val initialMultiplier = opened.loadedChoosableEditor.multiplier.multiplierToApply

        assertEquals(AddRecipesInBulkPage.Choosing(), opened.editingCloseRequested().page)

        val changed = opened.withEditorMultiplierSelected(multiplier(3))
        val confirming = changed.editingCloseRequested()
        assertTrue(confirming.loadedChoosableEditor.editor.isConfirmingDiscard)

        val reverted = changed.withEditorMultiplierSelected(initialMultiplier)
        assertEquals(AddRecipesInBulkPage.Choosing(), reverted.editingCloseRequested().page)
    }

    @Test
    fun 選ぶ一覧からの調整で読み終える前に閉じると確かめずに選ぶ一覧に戻る() {
        val loading = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
        val failed = loading.editorLoadFinished(mapoTofu, ObserveRecipeResult.Unexpected(RuntimeException()))

        assertEquals(AddRecipesInBulkPage.Choosing(), loading.editingCloseRequested().page)
        assertEquals(AddRecipesInBulkPage.Choosing(), failed.editingCloseRequested().page)
    }

    @Test
    fun カートの1件の調整は入れた分量から始め終えるとその1件を差し替えてカートに戻る() {
        val editing = cartPage.cartEntryEditingStarted(mapoTofu)
        val cartEntryPage = assertIs<AddRecipesInBulkPage.Editing.CartEntry>(editing.page)
        val addedForm = cartEntryPage.editor.form.withExtraIngredientAdded()
        val extraKey = addedForm.extraIngredients.rows.single().key
        val editedForm = addedForm.withExtraIngredientChanged(extraKey) { it.withName("長ねぎ").withQuantity(TextFieldValue("1")) }
        val edited = editing.withEditorChanged { it.withFormChanged { editedForm } }

        val finished = assertNotNull(edited.editingFinished())

        assertEquals(SessionRecipeForm.of(cartPage.contents.entries.first()), cartEntryPage.editor.form)
        assertEquals(editing, editing.withEditorMultiplierSelected(multiplier(2)))
        assertEquals(AddRecipesInBulkPage.Cart(), editing.editingCloseRequested().page)
        assertTrue(assertIs<AddRecipesInBulkPage.Editing.CartEntry>(edited.editingCloseRequested().page).editor.isConfirmingDiscard)
        assertEquals(AddRecipesInBulkPage.Cart(), finished.page)
        assertEquals(
            listOf(
                RecipeCartEntry.ExtraIngredient(
                    RecipeCartEntry.ExtraItem.Typed(NotBlankString.of("長ねぎ") ?: fail("空白になっている")),
                    Amount(quantity(1), QuantityNotation.DECIMAL, unit = null),
                ),
            ),
            finished.contents.entries.first().extraIngredients,
        )
        assertEquals(AddRecipesInBulkStatus.InProgress(editing), editing.closeRequested())
    }

    @Test
    fun カートの編集で打ちかけの分数を確定すると分量なしになり開き直すと空欄で再入力できる() {
        val found = foundOf(
            mapoTofu,
            ObserveRecipeResult.Found.Ingredient(tofu, Amount(quantity(1), QuantityNotation.DECIMAL, AmountUnit.PIECE)),
        )
        val cart = assertNotNull(AddRecipesInBulkState().placementStarted(mapoTofu)).placementFinished(mapoTofu, found).cartOpened()

        val editing = cart.cartEntryEditingStarted(mapoTofu)
        val tofuKey = assertIs<AddRecipesInBulkPage.Editing.CartEntry>(editing.page).editor.form.recipeIngredients.single().key
        val finished = assertNotNull(
            editing.withEditorChanged { editor ->
                editor.withFormChanged { form -> form.withRecipeIngredientChanged(tofuKey) { it.withQuantity(TextFieldValue("/120")) } }
            }.editingFinished(),
        )

        val entry = finished.contents.entries.single()
        assertNull(entry.recipeIngredients.single().amount)
        assertEquals(listOf(RecipeCartIngredient("豆腐", amount = null)), entry.ingredientsToBuy)

        val reopened = finished.cartEntryEditingStarted(mapoTofu)
        val reopenedRow = assertIs<AddRecipesInBulkPage.Editing.CartEntry>(reopened.page).editor.form.recipeIngredients.single()
        assertEquals("", reopenedRow.quantity.text)
        assertNull(reopenedRow.unit)

        val reentered = assertNotNull(
            reopened.withEditorChanged { editor ->
                editor.withFormChanged { form ->
                    form.withRecipeIngredientChanged(reopenedRow.key) { it.withQuantity(TextFieldValue("3")).withUnit(AmountUnit.PIECE) }
                }
            }.editingFinished(),
        )
        assertEquals(
            Amount(quantity(3), QuantityNotation.DECIMAL, AmountUnit.PIECE),
            reentered.contents.entries.single().recipeIngredients.single().amount,
        )
    }

    @Test
    fun カートの編集で名前が空の今回だけの材料を確定して開き直すとその行は残らない() {
        val editing = cartPage.cartEntryEditingStarted(mapoTofu)
        val finished = assertNotNull(
            editing.withEditorChanged { editor ->
                editor.withFormChanged { form ->
                    val added = form.withExtraIngredientAdded()
                    val key = added.extraIngredients.rows.single().key
                    added.withExtraIngredientChanged(key) { it.withQuantity(TextFieldValue("/120")).withUnit(AmountUnit.GRAM) }
                }
            }.editingFinished(),
        )

        val reopened = finished.cartEntryEditingStarted(mapoTofu)
        assertTrue(finished.contents.entries.first { it.recipeId == mapoTofu }.extraIngredients.isEmpty())
        assertTrue(assertIs<AddRecipesInBulkPage.Editing.CartEntry>(reopened.page).editor.form.extraIngredients.rows.isEmpty())
    }

    @Test
    fun カートの編集で名前が空の今回だけの材料に末尾がスラッシュの整数を打つと確定せず名前が必要な行として示す() {
        val editing = cartPage.cartEntryEditingStarted(mapoTofu).withEditorChanged { editor ->
            editor.withFormChanged { form ->
                val added = form.withExtraIngredientAdded()
                added.withExtraIngredientChanged(added.extraIngredients.rows.single().key) { it.withQuantity(TextFieldValue("120/")) }
            }
        }

        val rejected = assertNotNull(editing.editingFinished())

        val editor = assertIs<AddRecipesInBulkPage.Editing.CartEntry>(rejected.page).editor
        assertEquals(setOf(editor.form.extraIngredients.rows.single().key), editor.extraIngredientKeysRequiringName)
    }

    @Test
    fun 通常の桁を超えた合計は開いた時点の桁まで編集でき確定して開き直すと更新後の桁が上限になる() {
        val initial = cartEditingWithQuantity(6000, times = 5, multiplierSteps = 3)
        assertEquals("120000", initial.cartQuantityText)

        val reduced = initial.withCartQuantity(TextFieldValue("12000"))
        assertEquals("12000", reduced.cartQuantityText)
        assertEquals("120001", reduced.withCartQuantity(TextFieldValue("120001")).cartQuantityText)
        assertEquals("12000", reduced.withCartQuantity(TextFieldValue("1000000")).cartQuantityText)

        val updated = assertNotNull(reduced.editingFinished())
        assertEquals(quantity(12000), updated.contents.entries.single().recipeIngredients.single().amount?.quantity)

        val reopened = updated.cartEntryEditingStarted(mapoTofu)
        assertEquals("12001", reopened.withCartQuantity(TextFieldValue("12001")).cartQuantityText)
        assertEquals("12000", reopened.withCartQuantity(TextFieldValue("120000")).cartQuantityText)
    }

    @Test
    fun カートの編集で通常の桁を超えた末尾スラッシュの整数を確定すると整数として保存される() {
        val initial = cartEditingWithQuantity(6000, times = 5, multiplierSteps = 3)
        val withTrailingSlash = initial
            .withCartQuantity(TextFieldValue("120000", TextRange(6)))
            .withCartFractionSlash()
        assertEquals("120000/", withTrailingSlash.cartQuantityText)

        val finished = assertNotNull(withTrailingSlash.editingFinished())
        assertEquals(
            Amount(quantity(120000), QuantityNotation.DECIMAL, AmountUnit.GRAM),
            finished.contents.entries.single().recipeIngredients.single().amount,
        )

        val reopened = finished.cartEntryEditingStarted(mapoTofu)
        assertEquals("120000", reopened.cartQuantityText)
    }

    @Test
    fun カートの編集で通常の桁を超えた打ちかけの分数を確定すると分量なしになり開き直すと空欄から再入力できる() {
        val initial = cartEditingWithQuantity(1, denominator = 30000, notation = QuantityNotation.FRACTION, multiplierSteps = -2)
        assertEquals("1/120000", initial.cartQuantityText)

        val draft = initial.withCartQuantity(TextFieldValue("/120000"))
        assertEquals("/120000", draft.cartQuantityText)

        val finished = assertNotNull(draft.editingFinished())
        assertNull(finished.contents.entries.single().recipeIngredients.single().amount)

        val reopened = finished.cartEntryEditingStarted(mapoTofu)
        assertEquals("", reopened.cartQuantityText)
        assertEquals("", reopened.withCartQuantity(TextFieldValue("10000")).cartQuantityText)

        val reentered = assertNotNull(
            reopened.withEditorChanged { editor ->
                editor.withFormChanged { form ->
                    val key = form.recipeIngredients.single().key
                    form.withRecipeIngredientChanged(key) { it.withQuantity(TextFieldValue("3")).withUnit(AmountUnit.GRAM) }
                }
            }.editingFinished(),
        )
        assertEquals(
            Amount(quantity(3), QuantityNotation.DECIMAL, AmountUnit.GRAM),
            reentered.contents.entries.single().recipeIngredients.single().amount,
        )
    }

    @Test
    fun 入れている途中に倍率を変えても入れ始めたときの倍率で入れ変えた倍率は次に入れるときに使う() {
        val placing = assertNotNull(AddRecipesInBulkState().placementStarted(mapoTofu)).withMultiplierIncreased(mapoTofu)

        val placed = placing.placementFinished(mapoTofu, foundOf(mapoTofu, tofuOf(1)))

        assertEquals(multiplier(1), placed.contents.entries.single().appliedMultiplier)
        assertEquals(quantity(1), placed.contents.entries.single().recipeIngredients.single().amount?.quantity)
        assertEquals(multiplier(2), placed.multiplierToApplyOf(mapoTofu))
        assertEquals(multiplier(3), placed.withPlaced(listOf(mapoTofu)).contents.entries.single().appliedMultiplier)
    }

    @Test
    fun 倍率は選択肢の小さい方の端より先へも進まない() {
        val lowest = (1..5).fold(AddRecipesInBulkState()) { state, _ -> state.withMultiplierDecreased(mapoTofu) }

        assertEquals(MultiplierChoices.ALL.first(), lowest.multiplierToApplyOf(mapoTofu))
        assertFalse(lowest.canDecreaseMultiplier(mapoTofu))
        assertTrue(lowest.canIncreaseMultiplier(mapoTofu))
        assertEquals(lowest, lowest.withMultiplierDecreased(mapoTofu))
    }

    @Test
    fun 行の倍率を変えてもカートに入れた分は変わらない() {
        val placed = AddRecipesInBulkState().withPlaced(listOf(mapoTofu, misoSoup))

        val changed = placed.withMultiplierIncreased(mapoTofu)

        assertEquals(placed.contents, changed.contents)
        assertEquals(placed.page, changed.page)
    }

    @Test
    fun 入れ始めていないRecipeを入れ終えた知らせでは何も変えない() {
        assertEquals(AddRecipesInBulkState(), AddRecipesInBulkState().placementFinished(mapoTofu, foundOf(mapoTofu)))
    }

    @Test
    fun 複数のRecipeを入れている途中に1つを入れ終えてもほかは入れている途中のままにする() {
        val placing = assertNotNull(assertNotNull(AddRecipesInBulkState().placementStarted(mapoTofu)).placementStarted(misoSoup))

        val oneFinished = placing.placementFinished(misoSoup, foundOf(misoSoup)).cartOpened()

        assertTrue(oneFinished.isPlacing(mapoTofu))
        assertFalse(oneFinished.isPlacing(misoSoup))
        assertFalse(oneFinished.canAddToShoppingList)
        assertTrue(oneFinished.placementFinished(mapoTofu, foundOf(mapoTofu)).canAddToShoppingList)
    }

    @Test
    fun 掛けた分量があふれるRecipeは入れずに入れている途中から外す() {
        val placing = assertNotNull(AddRecipesInBulkState().withMultiplierIncreased(mapoTofu).placementStarted(mapoTofu))

        val finished = placing.placementFinished(mapoTofu, foundOf(mapoTofu, tofuOf(Long.MAX_VALUE)))

        assertEquals(AddRecipesInBulkState().withMultiplierIncreased(mapoTofu), finished)
    }

    @Test
    fun 破棄を確かめている間に入れ終えても確認を閉じない() {
        val placing = assertNotNull(AddRecipesInBulkState().withPlaced(listOf(misoSoup)).placementStarted(mapoTofu))
        val confirming = assertIs<AddRecipesInBulkStatus.InProgress>(placing.closeRequested()).state

        val placed = confirming.placementFinished(mapoTofu, foundOf(mapoTofu))

        assertEquals(confirming.page, placed.page)
        assertEquals(listOf(misoSoup, mapoTofu), placed.contents.entries.map { it.recipeId })
    }

    @Test
    fun カートの1件を編集している間にほかのRecipeを入れ終えても編集を続けられ確定しても入れた分を消さない() {
        val editing = assertNotNull(AddRecipesInBulkState().withPlaced(listOf(misoSoup)).placementStarted(mapoTofu))
            .cartOpened()
            .cartEntryEditingStarted(misoSoup)

        val placed = editing.placementFinished(mapoTofu, foundOf(mapoTofu))

        assertEquals(editing.page, placed.page)
        assertEquals(placed.contents, assertNotNull(placed.editingFinished()).contents)
        assertEquals(listOf(misoSoup, mapoTofu), placed.contents.entries.map { it.recipeId })
    }

    @Test
    fun ページを移ってもカートの見せ方と行の倍率は変わらない() {
        val cart = cartPage.withMultiplierIncreased(mapoTofu).copy(view = RecipeCartView.RECIPES)

        val moved = cart.cartEntryEditingStarted(mapoTofu).editingCancelled().backToChoosingRequested().cartOpened()

        assertEquals(cart, moved)
    }

    @Test
    fun カートの外では外せずカートにないRecipeを外そうとしても何も変えない() {
        val choosing = AddRecipesInBulkState().withPlaced(listOf(mapoTofu))
        val cart = choosing.cartOpened()

        assertEquals(choosing, choosing.removed(mapoTofu))
        assertEquals(cart, cart.removed(misoSoup))
    }

    @Test
    fun すべて外してもカートに留まり元に戻すまで買い物リストへの追加を始めない() {
        val emptied = AddRecipesInBulkState().withPlaced(listOf(mapoTofu)).cartOpened().removed(mapoTofu)

        assertIs<AddRecipesInBulkPage.Cart>(emptied.page)
        assertFalse(emptied.canAddToShoppingList)
        assertEquals(emptied, emptied.shoppingListAdditionRequested())
        assertTrue(emptied.removalUndone().canAddToShoppingList)
    }

    @Test
    fun 追加の確認をやめるとカートの中身も元に戻す対象も変えない() {
        val removed = cartPage.removed(mapoTofu)

        assertEquals(removed, removed.shoppingListAdditionRequested().shoppingListAdditionCancelled())
    }

    @Test
    fun 追加に失敗した後も外して元に戻せもう一度追加できる() {
        val failed = assertNotNull(cartPage.shoppingListAdditionRequested().shoppingListAdditionConfirmed()).shoppingListAdditionFailed()

        val undone = failed.removed(mapoTofu).removalUndone()
        val retried = assertNotNull(undone.shoppingListAdditionRequested().shoppingListAdditionConfirmed())

        assertEquals(failed, undone)
        assertEquals(AddRecipesInBulkPage.Cart(saveStatus = SaveStatus.Saving), retried.page)
    }

    @Test
    fun 保存していないときに届いた追加の結果では状態を変えない() {
        assertEquals(AddRecipesInBulkStatus.InProgress(cartPage), cartPage.addedToShoppingList())
        assertEquals(cartPage, cartPage.shoppingListAdditionFailed())
    }

    @Test
    fun 破棄を確かめていなければ破棄しても閉じない() {
        val choosing = AddRecipesInBulkState().withPlaced(listOf(mapoTofu))

        assertEquals(AddRecipesInBulkStatus.InProgress(choosing), choosing.discardConfirmed())
        assertEquals(AddRecipesInBulkStatus.InProgress(cartPage), cartPage.discardConfirmed())
    }

    @Test
    fun 材料の調整を閉じた後やほかのRecipeの調整中に届いた読み込みの結果は使わない() {
        val loading = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
        val closed = loading.editingCloseRequested()
        val editingOther = assertNotNull(closed.choosableRecipeEditingStarted(misoSoup))

        assertEquals(closed, closed.editorLoadFinished(mapoTofu, foundOf(mapoTofu)))
        assertEquals(editingOther, editingOther.editorLoadFinished(mapoTofu, foundOf(mapoTofu)))
    }

    @Test
    fun 読み終えた材料の調整にもう一度読み込みの結果が届いても入力を消さない() {
        val edited = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
            .editorLoadFinished(mapoTofu, foundOf(mapoTofu))
            .withEditorMultiplierSelected(multiplier(3))
            .withEditorChanged { editor -> editor.withFormChanged { it.withExtraIngredientAdded() } }

        assertEquals(edited, edited.editorLoadFinished(mapoTofu, foundOf(mapoTofu)))
    }

    @Test
    fun Recipeが見つからない調整は読み直せず確かめずに選ぶ一覧に戻る() {
        val missing = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
            .editorLoadFinished(mapoTofu, ObserveRecipeResult.RecipeNoLongerExists)

        assertNull(missing.editorLoadRetried())
        assertEquals(AddRecipesInBulkState(), missing.editingCloseRequested())
    }

    @Test
    fun 材料の調整で倍率を選んでも選ぶ一覧の行の倍率は変えない() {
        val placed = assertNotNull(
            assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
                .editorLoadFinished(mapoTofu, foundOf(mapoTofu))
                .withEditorMultiplierSelected(multiplier(3))
                .editingFinished(),
        )

        assertEquals(MultiplierChoices.DEFAULT, placed.multiplierToApplyOf(mapoTofu))
    }

    @Test
    fun 選ぶ一覧からの調整で名前がなく分量がある材料があればカートに入れず選んだ倍率と入力を残す() {
        val editing = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
            .editorLoadFinished(mapoTofu, foundOf(mapoTofu))
            .withEditorMultiplierSelected(multiplier(2))
            .withEditorChanged { editor ->
                editor.withFormChanged { form ->
                    val added = form.withExtraIngredientAdded()
                    added.withExtraIngredientChanged(added.extraIngredients.rows.single().key) { it.withQuantity(TextFieldValue("1")) }
                }
            }

        val rejected = assertNotNull(editing.editingFinished())

        assertTrue(rejected.contents.isEmpty)
        assertEquals(editing.loadedChoosableEditor.multiplier, rejected.loadedChoosableEditor.multiplier)
        assertEquals(editing.loadedChoosableEditor.editor.form, rejected.loadedChoosableEditor.editor.form)
        assertEquals(1, rejected.loadedChoosableEditor.editor.extraIngredientKeysRequiringName.size)
    }

    @Test
    fun 選ぶ一覧からの調整で掛けた分量があふれるならカートに入れない() {
        val editing = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu))
            .editorLoadFinished(mapoTofu, foundOf(mapoTofu, tofuOf(Long.MAX_VALUE)))
            .withEditorMultiplierSelected(multiplier(2))

        assertNull(editing.editingFinished())
    }

    @Test
    fun カートの1件の調整をやめるとカートの中身を変えずにカートに戻る() {
        val edited = cartPage.cartEntryEditingStarted(mapoTofu)
            .withEditorChanged { editor -> editor.withFormChanged { it.withExtraIngredientAdded() } }

        assertEquals(cartPage, edited.editingCloseRequested().editingCancelled())
    }

    @Test
    fun 材料を調整していないページでは調整の操作で何も変えない() {
        for (state in listOf(AddRecipesInBulkState().withPlaced(listOf(mapoTofu)), cartPage)) {
            assertEquals(state, state.withEditorChanged { fail("調整していないのに入力を変えようとした") })
            assertEquals(state, state.withEditorMultiplierSelected(multiplier(2)))
            assertEquals(state, state.editingFinished())
            assertEquals(state, state.editingCloseRequested())
            assertEquals(state, state.editingCancelled())
            assertNull(state.editorLoadRetried())
        }
    }

    private fun tofuOf(pieces: Long) =
        ObserveRecipeResult.Found.Ingredient(tofu, Amount(quantity(pieces), QuantityNotation.DECIMAL, AmountUnit.PIECE))

    private fun cartEditingWithQuantity(
        numerator: Long,
        denominator: Long = 1,
        notation: QuantityNotation = QuantityNotation.DECIMAL,
        times: Int = 1,
        multiplierSteps: Int = 0,
    ): AddRecipesInBulkState {
        val amount = Amount(quantity(numerator, denominator), notation, AmountUnit.GRAM)
        val found = foundOf(mapoTofu, ObserveRecipeResult.Found.Ingredient(tofu, amount))
        val choosing = (0 until kotlin.math.abs(multiplierSteps)).fold(AddRecipesInBulkState()) { state, _ ->
            if (multiplierSteps > 0) state.withMultiplierIncreased(mapoTofu) else state.withMultiplierDecreased(mapoTofu)
        }
        val placed = (0 until times).fold(choosing) { state, _ ->
            assertNotNull(state.placementStarted(mapoTofu)).placementFinished(mapoTofu, found)
        }
        return placed.cartOpened().cartEntryEditingStarted(mapoTofu)
    }

    private fun AddRecipesInBulkState.withCartQuantity(quantity: TextFieldValue): AddRecipesInBulkState =
        withEditorChanged { editor ->
            editor.withFormChanged { form ->
                val key = form.recipeIngredients.single().key
                form.withRecipeIngredientChanged(key) { it.withQuantity(quantity) }
            }
        }

    private fun AddRecipesInBulkState.withCartFractionSlash(): AddRecipesInBulkState =
        withEditorChanged { editor ->
            editor.withFormChanged { form ->
                val key = form.recipeIngredients.single().key
                form.withRecipeIngredientChanged(key) { it.withFractionSlash() }
            }
        }

    private val AddRecipesInBulkState.cartQuantityText: String
        get() = assertIs<AddRecipesInBulkPage.Editing.CartEntry>(page).editor.form.recipeIngredients.single().quantity.text
}

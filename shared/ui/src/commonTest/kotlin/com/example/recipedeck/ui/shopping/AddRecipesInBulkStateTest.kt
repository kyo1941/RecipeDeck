package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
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

class AddRecipesInBulkStateTest {
    private val mapoTofu = RecipeId("recipe-mapo-tofu")
    private val misoSoup = RecipeId("recipe-miso-soup")

    private fun foundOf(recipeId: RecipeId): ObserveRecipeResult.Found {
        val recipe = Recipe(recipeId, NotBlankString.of(recipeId.value) ?: fail("空白になっている"), RecipeStatus.READY, photoRef = null, memo = null, persistentListOf())
        return ObserveRecipeResult.Found(recipe, persistentListOf())
    }

    private fun formOf(recipeId: RecipeId): SessionRecipeForm = SessionRecipeForm.of(foundOf(recipeId))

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
    fun 入れている途中のRecipeは入れ終えるまで調整を始めない() {
        val choosing = assertNotNull(AddRecipesInBulkState().withPlaced(listOf(mapoTofu, misoSoup)).placementStarted(mapoTofu))
        val cart = choosing.cartOpened()

        assertNull(choosing.choosableRecipeEditingStarted(mapoTofu))
        assertFalse(cart.canEditCartEntry(mapoTofu))
        assertEquals(cart, cart.cartEntryEditingStarted(mapoTofu))
        assertTrue(cart.canEditCartEntry(misoSoup))
        assertNotNull(choosing.choosableRecipeEditingStarted(misoSoup))
        assertIs<AddRecipesInBulkPage.Editing.CartEntry>(cart.cartEntryEditingStarted(misoSoup).page)
        assertIs<AddRecipesInBulkPage.Editing.CartEntry>(cart.placementFinished(mapoTofu, foundOf(mapoTofu)).cartEntryEditingStarted(mapoTofu).page)
    }

    @Test
    fun 選ぶ一覧から開いた調整は読み終えたRecipeを行で選んだ倍率で編集し読めなければやり直せる() {
        val loading = assertNotNull(AddRecipesInBulkState().withMultiplierIncreased(mapoTofu).choosableRecipeEditingStarted(mapoTofu))

        val loaded = loading.editorLoadFinished(mapoTofu, foundOf(mapoTofu))
        val failed = loading.editorLoadFinished(mapoTofu, ObserveRecipeResult.Unexpected(RuntimeException()))

        assertEquals(loading.multiplierToApplyOf(mapoTofu), assertIs<AddRecipesInBulkPage.Editing>(loaded.page).editor?.multiplierToApply)
        assertNull(loaded.editorLoadRetried())
        assertEquals(loading, failed.editorLoadRetried())
    }

    @Test
    fun 選ぶ一覧からの調整を終えるとカートに入れて選ぶ一覧に戻りやめると中身を変えない() {
        val editing = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(mapoTofu)).editorLoadFinished(mapoTofu, foundOf(mapoTofu))

        val placed = assertNotNull(editing.editingFinished(SessionRecipeEditorUiState.startingWith(formOf(mapoTofu))))
        val dropped = editing.editingCancelled()

        assertEquals(AddRecipesInBulkPage.Choosing(), placed.page)
        assertEquals(listOf(mapoTofu), placed.contents.entries.map { it.recipeId })
        assertEquals(AddRecipesInBulkState(), dropped)
    }

    @Test
    fun カートの1件の調整は倍率を選ばずに入れた分量から始め終えるとその1件を差し替えてカートに戻る() {
        val editing = cartPage.cartEntryEditingStarted(mapoTofu)
        val editor = assertNotNull(assertIs<AddRecipesInBulkPage.Editing>(editing.page).editor)
        val edited = editor.form.withExtraIngredientAdded()

        val finished = assertNotNull(editing.editingFinished(editor.withFormChanged { edited }))

        assertNull(editor.multiplierToApply)
        assertEquals(cartPage.contents.entries.first().form, editor.form)
        assertEquals(AddRecipesInBulkPage.Cart(), finished.page)
        assertEquals(edited, finished.contents.entries.first().form)
        assertEquals(AddRecipesInBulkStatus.InProgress(editing), editing.closeRequested())
    }
}

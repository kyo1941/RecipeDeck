package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.recipe.FoundItems
import com.example.recipedeck.ui.recipe.IngredientForm
import com.example.recipedeck.ui.recipe.IngredientListForm
import com.example.recipedeck.ui.recipe.ItemQuery
import com.example.recipedeck.ui.recipe.SaveStatus
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class SessionRecipeEditorUiStateTest {
    private fun notBlank(raw: String): NotBlankString = NotBlankString.of(raw) ?: fail("空白になっている")

    private val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    private val greenOnion = Item(ItemId("item-green-onion"), notBlank("長ねぎ"))

    private val opened = SessionRecipeEditorUiState.startingWith(
        SessionRecipeForm(
            recipeName = notBlank("麻婆豆腐"),
            recipeIngredients = persistentListOf(RecipeIngredientForm.of(key = 0, pork, amount = null, isExcluded = false)),
            extraIngredients = IngredientListForm.of(listOf(IngredientForm.empty())),
        ),
    )

    private val extraKey = opened.form.extraIngredients.rows.single().key

    private fun SessionRecipeEditorUiState.saving(): SessionRecipeEditorUiState = saveRequested() ?: fail("保存を始められない")

    private fun SessionRecipeEditorUiState.found(keyword: String): SessionRecipeEditorUiState =
        copy(foundItems = FoundItems(ItemQuery(extraKey, keyword), persistentListOf(greenOnion)))

    private fun SessionRecipeEditorUiState.withExtraQuantity(text: String): SessionRecipeEditorUiState =
        withFormChanged { form -> form.withExtraIngredientChanged(extraKey) { it.withQuantity(TextFieldValue(text)) } }

    @Test
    @TestCase(Situation.NORMAL)
    fun 開いたときと同じ中身に戻せば行を足して消していても変更なしとする() {
        val added = opened.withFormChanged { it.withExtraIngredientAdded() }

        assertFalse(opened.hasUnsavedChanges)
        assertTrue(added.hasUnsavedChanges)
        assertFalse(added.withFormChanged { it.withExtraIngredientRemoved(extraKey) }.hasUnsavedChanges)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 保存している間は入力の変更と材料の名前の変更とItemの選択と閉じる確認ともう一度の保存を受け付けない() {
        val saving = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").saving()

        assertEquals(saving, saving.withFormChanged { it.withExtraIngredientAdded() })
        assertEquals(saving, saving.withExtraIngredientNameChanged(extraKey, "長ねぎ"))
        assertEquals(saving, saving.withExtraItemSelected(extraKey, greenOnion))
        assertEquals(saving, saving.discardConfirmationRequested())
        assertEquals(SessionRecipeEditorStatus.InProgress(saving), saving.completed())
        assertNull(saving.saveRequested())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存していないときに届いた保存の結果では状態を変えない() {
        assertEquals(opened, opened.saveRejected())
        assertEquals(opened, opened.saveFailed())
        assertEquals(SessionRecipeEditorStatus.InProgress(opened), opened.saved())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存できたら終える() {
        assertEquals(SessionRecipeEditorStatus.Finished, opened.saving().saved())
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 保存を拒まれたら入力を残して不足を示す() {
        val saving = opened.withExtraQuantity("1").saving()

        val rejected = saving.saveRejected()

        assertEquals(SaveStatus.Idle, rejected.saveStatus)
        assertEquals(saving.form, rejected.form)
        assertEquals(setOf(extraKey), rejected.extraIngredientKeysRequiringName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存を拒まれた後ももう一度保存できる() {
        assertNotNull(opened.withExtraQuantity("1").saving().saveRejected().saveRequested())
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 保存に失敗したら入力を残して失敗を示す() {
        val edited = opened.withExtraIngredientNameChanged(extraKey, "ねぎ")

        val failed = edited.saving().saveFailed()

        assertEquals(SaveStatus.Failed, failed.saveStatus)
        assertEquals(edited.form, failed.form)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存に失敗した後も続けて編集できる() {
        val failed = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").saving().saveFailed()

        assertTrue(failed.withExtraQuantity("1").form != failed.form)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存に失敗した後ももう一度保存できる() {
        val failed = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").saving().saveFailed()

        assertEquals(SaveStatus.Saving, failed.saving().saveStatus)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前の不足は確定を試すまで示さず名前を打つと示さなくなる() {
        val editor = opened.withExtraQuantity("1")

        val rejected = assertIs<SessionRecipeEditorStatus.InProgress>(editor.completed()).editor
        val named = rejected.withExtraIngredientNameChanged(extraKey, "長ねぎ")

        assertTrue(editor.extraIngredientKeysRequiringName.isEmpty())
        assertEquals(setOf(extraKey), rejected.extraIngredientKeysRequiringName)
        assertEquals(editor.form, rejected.form)
        assertEquals(SaveStatus.Idle, rejected.saveStatus)
        assertTrue(named.extraIngredientKeysRequiringName.isEmpty())
        assertEquals(SessionRecipeEditorStatus.Finished, named.completed())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前も分量もない行があっても確定できる() {
        assertEquals(SessionRecipeEditorStatus.Finished, opened.completed())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 候補を探した行を選ぶか消すかすると候補を出さない() {
        val editor = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").found("ねぎ")

        val selected = editor.withExtraItemSelected(extraKey, greenOnion)

        assertNotNull(editor.shownFoundItems)
        assertNull(selected.shownFoundItems)
        assertNull(selected.itemQuery)
        assertEquals(greenOnion.id, selected.form.extraIngredients.rows.single().ingredient.selectedItemId)
        assertNull(editor.withFormChanged { it.withExtraIngredientRemoved(extraKey) }.shownFoundItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前を打ち直すと前の名前で探した候補を出さず元の名前に戻すとまた出す() {
        val editor = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").found("ねぎ")

        val retyped = editor.withExtraIngredientNameChanged(extraKey, "ねぎま")

        assertNull(retyped.shownFoundItems)
        assertEquals(persistentListOf(greenOnion), retyped.withExtraIngredientNameChanged(extraKey, "ねぎ").shownFoundItems?.items)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量を変えても探した候補を出し続ける() {
        val editor = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").found("ねぎ")

        assertEquals(editor.shownFoundItems, editor.withExtraQuantity("1").shownFoundItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存している間は候補を出さない() {
        val saving = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").found("ねぎ").saving()

        assertNull(saving.shownFoundItems)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 保存に失敗したら保存の前に探した候補をまた出す() {
        val saving = opened.withExtraIngredientNameChanged(extraKey, "ねぎ").found("ねぎ").saving()

        assertNotNull(saving.saveFailed().shownFoundItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 閉じる確認を出しても入力は変えない() {
        val editor = opened.withExtraQuantity("1")

        assertEquals(editor.copy(isConfirmingDiscard = true), editor.discardConfirmationRequested())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率は開いたときと違えば変更ありとし戻せば変更なしとする() {
        val initial = MultiplierSelectionState.startingWith(MultiplierChoices.DEFAULT)
        val changed = initial.withSelected(Multiplier.of(1, 4) ?: fail("倍率が作れない"))

        assertFalse(initial.hasUnsavedChanges)
        assertTrue(changed.hasUnsavedChanges)
        assertEquals(initial, changed.withSelected(MultiplierChoices.DEFAULT))
    }
}

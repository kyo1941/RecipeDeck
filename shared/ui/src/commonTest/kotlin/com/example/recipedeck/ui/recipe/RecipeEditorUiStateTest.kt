package com.example.recipedeck.ui.recipe

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class RecipeEditorUiStateTest {
    private val pork = Item(ItemId("item-pork"), NotBlankString.of("豚肉") ?: fail("空白になっている"))

    private val leftover = RecipeForm.empty().copy(name = "途中の生姜焼き")

    private val opened = RecipeEditorUiState.startingWith(RecipeForm.empty())

    private val RecipeEditorUiState.firstKey: Long
        get() = form.ingredients.rows.first().key

    private fun RecipeEditorUiState.saving(): RecipeEditorUiState = saveRequested() ?: fail("保存を始められない")

    private fun RecipeEditorUiState.found(keyword: String): RecipeEditorUiState =
        copy(foundItems = FoundItems(ItemQuery(firstKey, keyword), persistentListOf(pork)))

    @Test
    @TestCase(Situation.REJECTED)
    fun 名前が空白だけなら保存を試した後に名前の不足を示す() {
        val editor = opened.withFormChanged { it.copy(name = " 　\n") }.saving()

        assertTrue(editor.isNameRequired)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 開いたときと同じ中身に戻せば行を足して消していても変更なしとする() {
        val editor = opened
            .withFormChanged { it.withIngredientAdded() }
            .let { it.withFormChanged { form -> form.withIngredientRemoved(it.firstKey) } }

        assertFalse(editor.hasUnsavedChanges)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 保存している間は入力の変更と材料の名前の変更とItemの選択と残った編集の反映を受け付けない() {
        val editor = opened.copy(offeredLeftover = leftover).saving()

        assertEquals(editor, editor.withFormChanged { it.copy(name = "生姜焼き") })
        assertEquals(editor, editor.withIngredientNameChanged(editor.firstKey, "豚"))
        assertEquals(editor, editor.withItemSelected(editor.firstKey, pork))
        assertEquals(editor, editor.withLeftoverReflected())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存していないときに届いた保存の結果では状態を変えない() {
        assertEquals(opened, opened.saveRejected())
        assertEquals(opened, opened.saveFailed())
        assertEquals(RecipeEditorStatus.InProgress(opened), opened.saved())
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 保存を拒まれたら入力を残して不足を示す() {
        val editor = opened.withFormChanged { it.copy(memo = "強火で") }.saving().saveRejected()

        assertEquals(SaveStatus.Idle, editor.saveStatus)
        assertEquals("強火で", editor.form.memo)
        assertTrue(editor.isNameRequired)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存を拒まれた後ももう一度保存できる() {
        assertNotNull(opened.saving().saveRejected().saveRequested())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存に失敗した後も入力を受け付ける() {
        val edited = opened.saving().saveFailed().withFormChanged { it.copy(name = "生姜焼き") }

        assertEquals("生姜焼き", edited.form.name)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存に失敗した後ももう一度保存できる() {
        assertEquals(SaveStatus.Saving, opened.saving().saveFailed().saving().saveStatus)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存に失敗した後に閉じようとすると変更があれば確かめる() {
        val failed = opened.withFormChanged { it.copy(name = "生姜焼き") }.saving().saveFailed()

        val status = assertIs<RecipeEditorStatus.InProgress>(failed.closeRequested())

        assertTrue(status.editor.isConfirmingDiscard)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 残った編集を反映すると反映前の候補の問い合わせを消し開いたときと違えば変更ありにする() {
        val editor = opened.copy(offeredLeftover = leftover).withIngredientNameChanged(opened.firstKey, "豚")

        val reflected = editor.withLeftoverReflected()

        assertEquals(leftover, reflected.form)
        assertNull(reflected.offeredLeftover)
        assertNull(reflected.itemQuery)
        assertTrue(reflected.hasUnsavedChanges)
        assertEquals(leftover, reflected.leftoverToKeep)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 残った編集がなければ反映しても何も変えない() {
        val editor = opened.withIngredientNameChanged(opened.firstKey, "豚")

        assertEquals(editor, editor.withLeftoverReflected())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前を変えていない材料の名前の変更を受けても選んだItemを外さず候補を探し直す() {
        val selected = opened.withItemSelected(opened.firstKey, pork)

        val editor = selected.withIngredientNameChanged(selected.firstKey, "豚肉")

        assertEquals(pork.id, editor.form.ingredients.rows.single().ingredient.selectedItemId)
        assertEquals(ItemQuery(editor.firstKey, "豚肉"), editor.itemQuery)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 候補を探した材料の行を消すと候補を出さない() {
        val editor = opened.withFormChanged { it.withIngredientAdded() }
            .withIngredientNameChanged(opened.firstKey, "豚")
            .found("豚")

        val removed = editor.withFormChanged { it.withIngredientRemoved(editor.firstKey) }

        assertNotNull(editor.shownFoundItems)
        assertNull(removed.shownFoundItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 打ち直した名前の候補が届く前に元の名前に戻すと元の名前で探した候補を出す() {
        val editor = opened.withIngredientNameChanged(opened.firstKey, "豚").found("豚")
            .withIngredientNameChanged(opened.firstKey, "豚バ")
            .withIngredientNameChanged(opened.firstKey, "豚")

        assertEquals(persistentListOf(pork), editor.shownFoundItems?.items)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 保存に失敗したら保存の前に探した候補をまた出す() {
        val editor = opened.withIngredientNameChanged(opened.firstKey, "豚").found("豚").saving()

        assertNull(editor.shownFoundItems)
        assertNotNull(editor.saveFailed().shownFoundItems)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 破棄すると残った編集を示していても残さずに閉じる() {
        val editor = opened.copy(offeredLeftover = leftover).withFormChanged { it.copy(name = "生姜焼き") }

        assertEquals(RecipeEditorStatus.Finished(leftoverToKeep = null), editor.discarded())
    }
}

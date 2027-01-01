package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AddedIngredientFocusTest {
    private fun editing(vararg names: String) = EditedRecipe(
        RecipeEditorUiState.startingWith(formOf(*names)),
    )

    private fun ComposeUiTest.nameFields() = onAllNodes(hasSetTextAction() and hasContentDescription("材料名"))

    private fun ComposeUiTest.addButton() = onNodeWithText("＋ 材料を足す")

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料を足すと足した行の材料名に続けて打てる() = runComposeUiTest {
        val recipe = editing("豚")
        setContent { EditorScreen(recipe) }

        addButton().performClick()
        onNode(isFocused()).performTextInput("生姜")

        assertEquals(listOf("豚", "生姜"), recipe.names)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 別の材料名を編集中に材料を足すと足した行の材料名へフォーカスが移る() = runComposeUiTest {
        val recipe = editing("豚", "玉ねぎ")
        setContent { EditorScreen(recipe) }
        nameFields().onFirst().performClick()

        addButton().performClick()

        nameFields().onLast().assertIsFocused()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 続けて押して足した行が画面の外にできても最後に足した行の材料名へフォーカスが移る() = runComposeUiTest {
        val recipe = editing("豚")
        setContent { EditorScreen(recipe, height = 400.dp) }

        addButton().performSemanticsAction(SemanticsActions.OnClick) { press -> repeat(4) { press() } }
        onNode(isFocused()).performTextInput("生姜")

        assertEquals(listOf("豚", "", "", "", "生姜"), recipe.names)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 足した行が画面に収まるときは画面を送らない() = runComposeUiTest {
        val recipe = editing("豚")
        setContent { EditorScreen(recipe, height = 600.dp) }
        val before = nameFields().onFirst().getUnclippedBoundsInRoot()

        addButton().performClick()
        waitForIdle()

        assertEquals(before, nameFields().onFirst().getUnclippedBoundsInRoot())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料を足した後にキーボードで画面が縮んでも足した行の分量の欄まで見える() = runComposeUiTest {
        var height by mutableStateOf(700.dp)
        val recipe = editing("豚", "玉ねぎ")
        setContent { EditorScreen(recipe, height) }
        addButton().performClick()
        waitForIdle()

        height = 300.dp
        waitForIdle()

        assertTrue(onAllNodes(hasSetTextAction() and hasContentDescription("分量")).onLast().getUnclippedBoundsInRoot().bottom <= 300.dp)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 続けて足した後に前に足した行の材料名を押して画面が縮んでも最後に足した行へは送られない() = runComposeUiTest {
        var height by mutableStateOf(700.dp)
        val recipe = editing("豚")
        setContent { EditorScreen(recipe, height) }
        mainClock.autoAdvance = false
        addButton().performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeByFrame()
        addButton().performSemanticsAction(SemanticsActions.OnClick)
        mainClock.autoAdvance = true
        nameFields()[1].performClick()
        val before = nameFields()[1].getUnclippedBoundsInRoot()

        height = 560.dp
        waitForIdle()

        assertEquals(before, nameFields()[1].getUnclippedBoundsInRoot())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 画面を開いただけではどの欄にもフォーカスが移らない() = runComposeUiTest {
        val recipe = editing("豚")
        setContent { EditorScreen(recipe) }

        onAllNodes(isFocused() and hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 残った編集を反映して材料の行が増えてもフォーカスが移らない() = runComposeUiTest {
        val recipe = EditedRecipe(RecipeEditorUiState.startingWith(formOf("豚")).copy(offeredLeftover = formOf("豚", "生姜")))
        setContent { EditorScreen(recipe) }

        onNodeWithText("反映する").performClick()

        onAllNodes(isFocused() and hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料の行を外してもほかの行へフォーカスが移らない() = runComposeUiTest {
        val recipe = editing("豚", "玉ねぎ")
        setContent { EditorScreen(recipe) }

        onAllNodesWithText("削除").onLast().performClick()

        onAllNodes(isFocused() and hasSetTextAction()).assertCountEquals(0)
    }

    @Composable
    private fun EditorScreen(recipe: EditedRecipe, height: Dp = 700.dp) {
        ScreenPreview {
            Box(Modifier.requiredSize(360.dp, height)) {
                CreateRecipeScreen(CreateRecipeUiState.Editing(recipe.editor), recipe)
            }
        }
    }

    private class EditedRecipe(editor: RecipeEditorUiState) : RecipeEditorActions {
        var editor by mutableStateOf(editor)
            private set

        val names: List<String> get() = editor.form.ingredients.rows.map { it.ingredient.name }

        override fun changeIngredientName(key: Long, name: String) {
            editor = editor.withIngredientNameChanged(key, name)
        }

        override fun addIngredient() {
            editor = editor.withFormChanged { it.withIngredientAdded() }
        }

        override fun removeIngredient(key: Long) {
            editor = editor.withFormChanged { it.withIngredientRemoved(key) }
        }

        override fun reflectLeftover() {
            editor = editor.withLeftoverReflected()
        }

        override fun changeName(name: String) = Unit
        override fun changeDraft(isDraft: Boolean) = Unit
        override fun changeMemo(memo: String) = Unit
        override fun selectItem(key: Long, item: Item) = Unit
        override fun changeQuantity(key: Long, quantity: TextFieldValue) = Unit
        override fun insertFractionSlash(key: Long) = Unit
        override fun changeUnit(key: Long, unit: AmountUnit?) = Unit
        override fun discardLeftover() = Unit
        override fun save() = Unit
        override fun requestClose() = Unit
        override fun discard() = Unit
        override fun keepEditing() = Unit
    }

    private companion object {
        fun formOf(vararg names: String) =
            RecipeForm.empty().copy(ingredients = IngredientListForm.of(names.map { IngredientForm.empty().withName(it) }))
    }
}

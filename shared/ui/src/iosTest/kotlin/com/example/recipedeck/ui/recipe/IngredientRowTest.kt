package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

@OptIn(ExperimentalTestApi::class)
class IngredientRowTest {
    private val pork = Item(ItemId("item-pork"), NotBlankString.of("豚こま肉") ?: fail("空白になっている"))
    private val names = listOf("玉ねぎ", "豚", "生姜", "にんにく", "酒", "みりん")

    private fun ComposeUiTest.nameField(name: String) = onNode(hasSetTextAction() and hasText(name))

    @Test
    @TestCase(Situation.NORMAL)
    fun 候補が出ても材料名と下の行は動かない() = runComposeUiTest {
        var isFound by mutableStateOf(false)
        setContent { IngredientRows(showsFoundItems = { it == "豚" && isFound }) }
        val before = names.take(3).map { nameField(it).getUnclippedBoundsInRoot() }

        isFound = true
        onNodeWithText("豚こま肉").assertExists()

        assertEquals(before, names.take(3).map { nameField(it).getUnclippedBoundsInRoot() })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 上の端にある別の材料名へ移ると候補が出る前から候補の場所まで見える() = runComposeUiTest {
        var isFound by mutableStateOf(false)
        setContent { IngredientRows(firstVisibleRow = 1, scrolledPast = 28, showsFoundItems = { it == "豚" && isFound }) }
        nameField("生姜").performClick()

        nameField("豚").performClick()
        waitForIdle()
        isFound = true

        assertTrue(onNodeWithText("豚こま肉").getUnclippedBoundsInRoot().top >= 0.dp)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 端末の文字を2倍にしても候補の文字が切れない() = runComposeUiTest {
        setContent { IngredientRows(fontScale = 2f, showsFoundItems = { it == "豚" }) }

        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText("豚こま肉", useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        assertTrue(layouts.single().getLineBottom(0) <= onNodeWithText("豚こま肉").fetchSemanticsNode().size.height)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 候補を選ぶと材料名のカーソルが末尾へ移る() = runComposeUiTest {
        var name by mutableStateOf("")
        setContent {
            SingleIngredientRow(
                name = name,
                foundItems = if (name == "豚") persistentListOf(pork) else persistentListOf(),
                onNameChange = { name = it },
                onItemSelect = { name = it.displayName.value },
            )
        }
        onAllNodes(hasSetTextAction())[0].performClick()
        onAllNodes(hasSetTextAction())[0].performTextInput("豚")

        onNodeWithText("豚こま肉").performClick()

        assertEquals(
            TextRange("豚こま肉".length),
            nameField("豚こま肉").fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange],
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 材料名の途中で文字を打ってもカーソルが末尾へ飛ばない() = runComposeUiTest {
        var name by mutableStateOf("豚肉")
        setContent { SingleIngredientRow(name = name, onNameChange = { name = it }) }
        nameField("豚肉").performClick()
        nameField("豚肉").performTextInputSelection(TextRange(1))

        nameField("豚肉").performTextInput("こま")

        assertEquals(
            TextRange(3),
            nameField("豚こま肉").fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange],
        )
    }

    @Composable
    private fun SingleIngredientRow(
        name: String,
        foundItems: ImmutableList<Item> = persistentListOf(),
        onNameChange: (String) -> Unit = {},
        onItemSelect: (Item) -> Unit = {},
    ) {
        ScreenPreview {
            IngredientRow(
                ingredient = IngredientForm.empty().withName(name),
                isNameRequired = false,
                isQuantityFocused = false,
                isEditable = true,
                onNameFocusChange = {},
                onQuantityFocusChange = {},
                onNameChange = onNameChange,
                onQuantityChange = {},
                onFractionSlash = {},
                onUnitChange = {},
                onRemove = {},
                foundItems = foundItems,
                onItemSelect = onItemSelect,
            )
        }
    }

    @Composable
    private fun IngredientRows(
        showsFoundItems: (String) -> Boolean,
        firstVisibleRow: Int = 0,
        scrolledPast: Int = 0,
        fontScale: Float = 1f,
    ) {
        val density = LocalDensity.current.density
        val listState = rememberLazyListState(firstVisibleRow, (scrolledPast * density).toInt())
        val scaled = remember(density, fontScale) { Density(density, fontScale) }

        CompositionLocalProvider(LocalDensity provides scaled) {
            ScreenPreview {
                LazyColumn(Modifier.requiredSize(360.dp, 440.dp), state = listState) {
                    items(names.size) { index ->
                        IngredientRow(
                            ingredient = IngredientForm.empty().withName(names[index]),
                            isNameRequired = false,
                            isQuantityFocused = false,
                            isEditable = true,
                            onNameFocusChange = {},
                            onQuantityFocusChange = {},
                            onNameChange = {},
                            onQuantityChange = {},
                            onFractionSlash = {},
                            onUnitChange = {},
                            onRemove = {},
                            foundItems = if (showsFoundItems(names[index])) persistentListOf(pork) else persistentListOf(),
                        )
                    }
                }
            }
        }
    }
}

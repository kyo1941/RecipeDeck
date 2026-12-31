package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MemoFieldTest {
    private val longMemo = (1..80).joinToString("\n") { "$it 行目" }

    private fun ComposeUiTest.cursorLineBottom(): Float {
        val field = onNode(hasSetTextAction())
        val layouts = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val node = field.fetchSemanticsNode()
        val cursor = node.config[SemanticsProperties.TextSelectionRange].end
        return node.positionInRoot.y + layouts.single().getCursorRect(cursor).bottom
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 画面より長いメモを打っている間に画面が縮んでも打っている行が見える() = runComposeUiTest {
        var height by mutableStateOf(600.dp)
        setContent {
            ScreenPreview {
                LazyColumn(Modifier.requiredSize(360.dp, height)) {
                    item { MemoField(memo = longMemo, onMemoChange = {}, label = "メモ", enabled = true) }
                }
            }
        }
        onNode(hasSetTextAction()).performTouchInput { click(Offset(40f, 550f * density)) }
        waitForIdle()

        height = 300.dp
        waitForIdle()

        assertTrue(cursorLineBottom() <= 300 * density.density)
    }
}

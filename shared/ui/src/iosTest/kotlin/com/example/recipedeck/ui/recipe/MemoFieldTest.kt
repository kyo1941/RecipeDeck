package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onRoot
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

    private fun ComposeUiTest.cursorLineRect(): Rect {
        val field = onNode(hasSetTextAction())
        val layouts = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val node = field.fetchSemanticsNode()
        val cursor = node.config[SemanticsProperties.TextSelectionRange].end
        return layouts.single().getCursorRect(cursor).translate(0f, node.positionInRoot.y)
    }

    private fun ComposeUiTest.isVisibleIn(heightDp: Int, bottomMarginLines: Int = 0, expectScrolled: Boolean = false): Boolean {
        val field = onNode(hasSetTextAction())
        val node = field.fetchSemanticsNode()
        val rect = cursorLineRect()
        val heightPx = heightDp * density.density
        val stayedScrolled = !expectScrolled || (node.positionInRoot.y < 0f && node.config[SemanticsProperties.TextSelectionRange].end > 0)
        return stayedScrolled && rect.top >= 0f && rect.bottom + rect.height * bottomMarginLines <= heightPx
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
        onRoot().performTouchInput { click(Offset(40f, 550f * density)) }
        waitForIdle()

        height = 300.dp
        waitForIdle()

        assertTrue(isVisibleIn(heightDp = 300, bottomMarginLines = 2))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 下へ送った長いメモの途中を押しても先頭へ戻らず押した行が見える() = runComposeUiTest {
        setContent {
            val listState = rememberLazyListState(initialFirstVisibleItemScrollOffset = (600 * density.density).toInt())
            ScreenPreview {
                LazyColumn(Modifier.requiredSize(360.dp, 600.dp), state = listState) {
                    item { MemoField(memo = longMemo, onMemoChange = {}, label = "メモ", enabled = true) }
                }
            }
        }
        waitForIdle()

        onRoot().performTouchInput { click(Offset(40f, 500f * density)) }
        waitForIdle()

        assertTrue(isVisibleIn(heightDp = 600, bottomMarginLines = 2, expectScrolled = true))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 下へ送った長いメモの途中を押した後に画面が縮んでも下に2行分の余白を残して見える() = runComposeUiTest {
        var height by mutableStateOf(600.dp)
        setContent {
            val listState = rememberLazyListState(initialFirstVisibleItemScrollOffset = (600 * density.density).toInt())
            ScreenPreview {
                LazyColumn(Modifier.requiredSize(360.dp, height), state = listState) {
                    item { MemoField(memo = longMemo, onMemoChange = {}, label = "メモ", enabled = true) }
                }
            }
        }
        waitForIdle()
        onRoot().performTouchInput { click(Offset(40f, 500f * density)) }
        waitForIdle()

        height = 300.dp
        waitForIdle()

        assertTrue(isVisibleIn(heightDp = 300, bottomMarginLines = 2, expectScrolled = true))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 長いメモの末尾の行を押した後に画面が縮んでも末尾の行が見える() = runComposeUiTest {
        var height by mutableStateOf(600.dp)
        setContent {
            val listState = rememberLazyListState(initialFirstVisibleItemScrollOffset = (3000 * density.density).toInt())
            ScreenPreview {
                LazyColumn(Modifier.requiredSize(360.dp, height), state = listState) {
                    item { MemoField(memo = longMemo, onMemoChange = {}, label = "メモ", enabled = true) }
                }
            }
        }
        waitForIdle()
        onRoot().performTouchInput { click(Offset(40f, 560f * density)) }
        waitForIdle()

        height = 300.dp
        waitForIdle()

        assertTrue(isVisibleIn(heightDp = 300))
    }
}

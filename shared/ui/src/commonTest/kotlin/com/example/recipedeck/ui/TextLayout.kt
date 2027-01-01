package com.example.recipedeck.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.toSize

internal fun DpRect.isInSameRowAs(other: DpRect): Boolean = top < other.bottom && other.top < bottom

internal fun overlappingPairs(bounds: List<DpRect>): List<Pair<DpRect, DpRect>> = bounds.flatMapIndexed { index, one ->
    bounds.drop(index + 1)
        .filter { other -> one.left < other.right && other.left < one.right && one.isInSameRowAs(other) }
        .map { one to it }
}

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.isInOneLineWithoutCutOff(text: String): Boolean {
    val node = onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    val layout = layouts.single()
    return layout.lineCount == 1 && !layout.multiParagraph.didExceedMaxLines && node.boundsInRoot.size == node.size.toSize()
}

package com.example.recipedeck.ui.navigation

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CloseButtonTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun iOSではキャンセルと読み上げる操作を押すと閉じる() = runComposeUiTest {
        var closeRequestCount = 0
        setContent { ScreenPreview { CloseButton(onCloseRequest = { closeRequestCount++ }, enabled = true) } }

        onNodeWithContentDescription("キャンセル").performClick()

        assertEquals(1, closeRequestCount)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 閉じられない間は押せない() = runComposeUiTest {
        setContent { ScreenPreview { CloseButton(onCloseRequest = {}, enabled = false) } }

        onNodeWithContentDescription("キャンセル").assertIsNotEnabled()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 標準の文字の大きさでは48dpの範囲で押せる() = runComposeUiTest {
        setContent { ScreenPreview { CloseButton(onCloseRequest = {}, enabled = true) } }

        onNodeWithContentDescription("キャンセル").assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にするとアイコンは1_5倍になる() = runComposeUiTest {
        setContent {
            ScreenPreview {
                Row {
                    listOf(1f, 2f).forEach { fontScale ->
                        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                            CloseButton(onCloseRequest = {}, enabled = true)
                        }
                    }
                }
            }
        }

        val (standard, large) = onAllNodesWithContentDescription("キャンセル", useUnmergedTree = true).fetchSemanticsNodes().map { it.size.width }
        assertEquals(1.5f, large.toFloat() / standard)
    }
}

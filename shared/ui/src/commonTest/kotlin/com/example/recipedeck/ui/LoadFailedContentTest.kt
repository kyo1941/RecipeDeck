package com.example.recipedeck.ui

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LoadFailedContentTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 大きな文字で低い画面に収まらなくても再試行のボタンまで送って押せる() = runComposeUiTest {
        var retryCount = 0
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                LoadFailedContent("レシピを読み込めませんでした", onRetry = { retryCount++ }, modifier = Modifier.requiredSize(360.dp, 320.dp))
            }
        }

        onNode(hasClickAction()).performScrollTo().performClick()

        assertEquals(1, retryCount)
    }
}

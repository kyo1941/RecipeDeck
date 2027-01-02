package com.example.recipedeck.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RecipesAndItemsScreenTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 品目のタブからも設定を開ける() = runComposeUiTest {
        var settingsClickCount = 0
        setContent {
            ScreenPreview {
                RecipesAndItemsScreen(
                    selectedTab = RecipesAndItemsTab.ITEMS,
                    onTabSelect = {},
                    onCreateRecipeClick = {},
                    onCreateItemClick = {},
                    onSettingsClick = { settingsClickCount++ },
                ) { _, _ -> }
            }
        }

        onNodeWithContentDescription("設定").performClick()

        assertEquals(1, settingsClickCount)
    }
}

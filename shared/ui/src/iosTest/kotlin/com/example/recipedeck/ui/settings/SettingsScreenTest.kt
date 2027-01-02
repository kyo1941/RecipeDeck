package com.example.recipedeck.ui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsScreenTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun オープンソースライセンスを開ける() = runComposeUiTest {
        var openSourceLicensesClickCount = 0
        setContent {
            ScreenPreview {
                SettingsScreen(
                    appearanceState = AppearanceUiState.Shown(Appearance.FOLLOW_DEVICE),
                    showsAppearanceSaveFailure = false,
                    appVersion = AppVersion("0.1.0"),
                    onBack = {},
                    onAppearanceSelect = {},
                    onAppearanceSaveFailureNoticeFinished = {},
                    onOpenSourceLicensesClick = { openSourceLicensesClickCount++ },
                )
            }
        }

        onNodeWithText("オープンソースライセンス").performClick()

        assertEquals(1, openSourceLicensesClickCount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun メニューで外観を選べる() = runComposeUiTest {
        var selected: Appearance? = null
        setContent {
            ScreenPreview {
                SettingsScreen(
                    appearanceState = AppearanceUiState.Shown(Appearance.FOLLOW_DEVICE),
                    showsAppearanceSaveFailure = false,
                    appVersion = AppVersion("0.1.0"),
                    onBack = {},
                    onAppearanceSelect = { selected = it },
                    onAppearanceSaveFailureNoticeFinished = {},
                    onOpenSourceLicensesClick = {},
                )
            }
        }

        onNodeWithContentDescription("外観").performClick()
        onNodeWithText("ダーク").performClick()

        assertEquals(Appearance.DARK, selected)
    }
}

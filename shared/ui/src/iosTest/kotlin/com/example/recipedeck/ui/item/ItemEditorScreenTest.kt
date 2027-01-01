package com.example.recipedeck.ui.item

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlin.test.Test
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class ItemEditorScreenTest {
    private val saving = assertNotNull(ItemEditorUiState.startingWith("玉ねぎ").saveRequested())

    @Test
    @TestCase(Situation.REJECTED)
    fun 保存している間は閉じる操作を押せない() = runComposeUiTest {
        setContent { ScreenPreview { CreateItemScreen(CreateItemUiState.Editing(saving), NoOpItemEditorActions) } }

        onNodeWithContentDescription("キャンセル").assertIsNotEnabled()
    }

    private object NoOpItemEditorActions : ItemEditorActions {
        override fun changeDisplayName(displayName: String) = Unit
        override fun save() = Unit
        override fun requestClose() = Unit
        override fun discard() = Unit
        override fun keepEditing() = Unit
    }
}

package com.example.recipedeck.ui.shopping

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RemovalMenuTest {
    private val inMenu = hasAnyAncestor(isPopup())

    private fun ComposeUiTest.choice(recipeName: String) = onNode(isToggleable() and hasText(recipeName) and inMenu)

    private fun ComposeUiTest.confirmButton() = onNodeWithText("選んだ分を外す")

    private fun ComposeUiTest.openMenuKeeping(recipeName: String) {
        onNodeWithText("外す").performClick()
        choice(recipeName).performClick()
        waitForIdle()
        mainClock.autoAdvance = false
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 一部のレシピの分を外した後も消えるまでメニューの選択は変わらない() = runComposeUiTest {
        val list = EditedShoppingList()
        setContent { ShoppingList(list) }
        openMenuKeeping("トマト煮")

        confirmButton().performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeByFrame()

        val shownChoices = onAllNodes(isToggleable() and inMenu).fetchSemanticsNodes().associate {
            it.config[SemanticsProperties.Text].single().text to it.config.getOrNull(SemanticsProperties.ToggleableState)
        }
        assertEquals(mapOf<String, ToggleableState?>("麻婆豆腐" to ToggleableState.On, "トマト煮" to ToggleableState.Off), shownChoices)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 続けて2回確定しても1回だけ外す() = runComposeUiTest {
        val list = EditedShoppingList()
        setContent { ShoppingList(list) }
        openMenuKeeping("トマト煮")

        confirmButton().performSemanticsAction(SemanticsActions.OnClick) { press -> repeat(2) { press() } }

        assertEquals(listOf(setOf(RecipeId("麻婆豆腐"))), list.removals)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 消える途中のメニューで押しても選択は変わらない() = runComposeUiTest {
        val list = EditedShoppingList()
        setContent { ShoppingList(list) }
        openMenuKeeping("トマト煮")

        confirmButton().performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeByFrame()
        choice("トマト煮").performSemanticsAction(SemanticsActions.OnClick)
        mainClock.advanceTimeByFrame()

        assertEquals(ToggleableState.Off, choice("トマト煮").fetchSemanticsNode().config.getOrNull(SemanticsProperties.ToggleableState))
    }

    @Composable
    private fun ShoppingList(list: EditedShoppingList) {
        ScreenPreview {
            ShoppingListScreen(
                uiState = ShoppingListUiState.Shown(list.items, FinishShoppingStatus.NOT_REQUESTED),
                showsPurchaseSaveFailure = false,
                showsRemovalFailure = false,
                undoTarget = null,
                onRetry = {},
                onAddRecipeClick = {},
                onPurchasedToggle = {},
                onPurchaseSaveFailureNoticeFinished = {},
                onUndo = {},
                onUndoTargetDiscardIfStill = {},
                onFinishRequest = {},
                onFinishCancel = {},
                onFinishConfirm = {},
                onRemove = { _, recipeIds -> list.remove(recipeIds) },
                onFinishFailureNoticeFinished = {},
                onRemovalFailureNoticeFinished = {},
            )
        }
    }

    private class EditedShoppingList {
        private var recipeNames by mutableStateOf(listOf("麻婆豆腐", "トマト煮"))

        val removals = mutableListOf<Set<RecipeId>>()

        val items
            get() = listOf(
                ShoppingListItemUiModel(
                    sessionItemId = SessionItemId("tomato"),
                    displayName = "カットトマト缶",
                    combinedAmount = CombinedAmount.of(emptyList()),
                    sources = recipeNames.map { name ->
                        ShoppingListItemSourceUiModel.FromRecipe(RecipeId(name), name, CombinedAmount.of(emptyList()), sourceIds = emptySet())
                    }.toImmutableList(),
                    isPurchased = false,
                ),
            ).toImmutableList()

        fun remove(recipeIds: Set<RecipeId>) {
            removals += recipeIds
            recipeNames = recipeNames.filterNot { RecipeId(it) in recipeIds }
        }
    }
}

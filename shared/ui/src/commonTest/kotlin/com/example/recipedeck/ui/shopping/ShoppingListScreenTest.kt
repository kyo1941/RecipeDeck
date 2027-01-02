package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.isInOneLineWithoutCutOff
import com.example.recipedeck.ui.isInSameRowAs
import com.example.recipedeck.ui.navigation.LocalNavigationBarOverlap
import com.example.recipedeck.ui.overlappingPairs
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ShoppingListScreenTest {
    private val topBarTexts = listOf(TITLE, UNPURCHASED_ITEM_COUNT, ADD_RECIPE)

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも題名と残りの品数とレシピを追加は互いに重ならない() = runComposeUiTest {
        setContent { ShoppingList(fontScale = 2f) }

        assertEquals(emptyList(), overlappingPairs(topBarTexts.map { textBounds(it) }))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも題名と残りの品数とレシピを追加は画面の幅に収まる() = runComposeUiTest {
        setContent { ShoppingList(fontScale = 2f) }

        val bounds = topBarTexts.map { textBounds(it) }
        assertEquals(emptyList(), bounds.filter { it.left < 0.dp || it.right > NARROW_WIDTH })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも題名と残りの品数とレシピを追加は折り返さず欠けない() = runComposeUiTest {
        setContent { ShoppingList(fontScale = 2f) }

        assertEquals(emptyList(), topBarTexts.filterNot { isInOneLineWithoutCutOff(it) })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面では残りの品数とレシピを追加を題名の下の1行に並べる() = runComposeUiTest {
        setContent { ShoppingList(fontScale = 2f) }

        val (title, count, addRecipe) = topBarTexts.map { textBounds(it) }
        assertTrue(
            count.top >= title.bottom && addRecipe.top >= title.bottom && count.isInSameRowAs(addRecipe),
            "題名 $title、残りの品数 $count、レシピを追加 $addRecipe",
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面では残りの品数の左端を題名とそろえる() = runComposeUiTest {
        setContent { ShoppingList(fontScale = 2f) }

        assertEquals(textBounds(TITLE).left, textBounds(UNPURCHASED_ITEM_COUNT).left)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でもレシピを追加を押せる() = runComposeUiTest {
        var addRecipeClickCount = 0
        setContent { ShoppingList(fontScale = 2f, onAddRecipeClick = { addRecipeClickCount++ }) }

        onNodeWithText(ADD_RECIPE).performClick()

        assertEquals(1, addRecipeClickCount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 幅の狭い画面でも標準の文字なら題名とレシピを追加が1行に並ぶ() = runComposeUiTest {
        setContent { ShoppingList(fontScale = 1f) }

        assertTrue(textBounds(ADD_RECIPE).isInSameRowAs(textBounds(TITLE)), "レシピを追加が題名と別の行にある")
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 画面の下がナビゲーションバーに隠れていても買い物を終えるボタンは送りきるとバーの上に出る() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalNavigationBarOverlap provides NAVIGATION_BAR_HEIGHT) { ShoppingList(fontScale = 1f) }
        }

        onNode(hasScrollToIndexAction()).performScrollToIndex(ITEM_COUNT)

        assertTrue(textBounds(FINISH).bottom <= SCREEN_HEIGHT - NAVIGATION_BAR_HEIGHT, "買い物を終える ${textBounds(FINISH)}")
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 品目がなくなっても買い物を終えられる() = runComposeUiTest {
        var finishRequestCount = 0
        setContent { ShoppingList(fontScale = 1f, itemCount = 0, onFinishRequest = { finishRequestCount++ }) }

        onNodeWithText(FINISH).performClick()

        assertEquals(1, finishRequestCount)
    }

    private fun ComposeUiTest.textBounds(text: String) = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Composable
    private fun ShoppingList(fontScale: Float, itemCount: Int = ITEM_COUNT, onAddRecipeClick: () -> Unit = {}, onFinishRequest: () -> Unit = {}) {
        val items = List(itemCount) {
            ShoppingListItemUiModel(
                sessionItemId = SessionItemId("item-$it"),
                displayName = ITEM_NAME,
                combinedAmount = CombinedAmount.of(emptyList()),
                sources = persistentListOf(),
                isPurchased = false,
            )
        }.toImmutableList()
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale)) {
            ScreenPreview {
                ShoppingListScreen(
                    uiState = ShoppingListUiState.Shown(items, FinishShoppingStatus.NOT_REQUESTED),
                    showsPurchaseSaveFailure = false,
                    showsRemovalFailure = false,
                    undoTarget = null,
                    onRetry = {},
                    onAddRecipeClick = onAddRecipeClick,
                    onPurchasedToggle = {},
                    onPurchaseSaveFailureNoticeFinished = {},
                    onUndo = {},
                    onUndoTargetDiscardIfStill = {},
                    onFinishRequest = onFinishRequest,
                    onFinishCancel = {},
                    onFinishConfirm = {},
                    onRemove = { _, _ -> },
                    onFinishFailureNoticeFinished = {},
                    onRemovalFailureNoticeFinished = {},
                    modifier = Modifier.requiredSize(NARROW_WIDTH, SCREEN_HEIGHT),
                )
            }
        }
    }

    private companion object {
        val NARROW_WIDTH = 360.dp
        val SCREEN_HEIGHT = 700.dp
        val NAVIGATION_BAR_HEIGHT = 83.dp
        const val ITEM_COUNT = 12
        const val ITEM_NAME = "長ネギ"
        const val FINISH = "買い物を終える"
        const val TITLE = "買い物リスト"
        const val UNPURCHASED_ITEM_COUNT = "あと12品"
        const val ADD_RECIPE = "レシピを追加"
    }
}

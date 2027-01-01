package com.example.recipedeck.ui

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.recipe.RecipeDeletionStatus
import com.example.recipedeck.ui.recipe.RecipeScreen
import com.example.recipedeck.ui.recipe.RecipeUiState
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.recipe_cart_removed
import com.example.recipedeck.ui.resources.recipe_cart_removed_undo
import com.example.recipedeck.ui.shopping.FinishShoppingStatus
import com.example.recipedeck.ui.shopping.ShoppingListScreen
import com.example.recipedeck.ui.shopping.ShoppingListUiState
import com.example.recipedeck.ui.shopping.ShoppingListUndoTarget
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalTextApi::class)
class SnackbarTest {
    private val isMessage = hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)) and
        (SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)) and
        !hasClickAction()

    private fun ComposeUiTest.assertMessageFitsInTwoLines() {
        val message = onNode(isMessage).fetchSemanticsNode()
        val lineDistance = message.getAlignmentLinePosition(LastBaseline) - message.getAlignmentLinePosition(FirstBaseline)
        assertTrue(lineDistance < LINE_HEIGHT * 2, "最初の行と最後の行が ${lineDistance}dp 離れていて、3行以上になっている")
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun チェックを保存できなかった知らせは2行に収まる() = runComposeUiTest {
        setContent { ShoppingList(showsPurchaseSaveFailure = true) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 品目を外せなかった知らせは2行に収まる() = runComposeUiTest {
        setContent { ShoppingList(showsRemovalFailure = true) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 買い物を終えられなかった知らせは2行に収まる() = runComposeUiTest {
        setContent { ShoppingList(finishStatus = FinishShoppingStatus.FAILED) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun レシピを削除できなかった知らせは2行に収まる() = runComposeUiTest {
        setContent { Recipe(deletionStatus = RecipeDeletionStatus.FAILED) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun レシピの画面から追加した知らせは2行に収まる() = runComposeUiTest {
        setContent { Recipe(undoTarget = SessionRecipeId("session-recipe")) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 買い物リストの画面から追加した知らせは2行に収まる() = runComposeUiTest {
        setContent { ShoppingList(undoTarget = ShoppingListUndoTarget.RecipeAddition(persistentListOf(SessionRecipeId("session-recipe")))) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートから外した知らせは2行に収まる() = runComposeUiTest {
        setContent { RemovalFromCart() }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 長い名前の品目をまるごと外した知らせは2行に収まる() = runComposeUiTest {
        setContent { ShoppingList(undoTarget = itemRemoval(LONG_ITEM_NAME, isWholeItem = true)) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 長い名前の品目を一部のレシピの分だけ外した知らせは2行に収まる() = runComposeUiTest {
        setContent { ShoppingList(undoTarget = itemRemoval(LONG_ITEM_NAME, isWholeItem = false)) }

        assertMessageFitsInTwoLines()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 省略した品目名も読み上げでは全体を1つの文で読む() = runComposeUiTest {
        setContent { ShoppingList(undoTarget = itemRemoval(LONG_ITEM_NAME, isWholeItem = true)) }

        onNodeWithContentDescription("${LONG_ITEM_NAME}をリストから外しました").assertExists()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 続けて外して知らせが入れ替わる間も前の知らせの品目名は変わらない() = runComposeUiTest {
        var undoTarget by mutableStateOf<ShoppingListUndoTarget?>(itemRemoval("長ネギ", isWholeItem = true))
        setContent { ShoppingList(undoTarget = undoTarget) }
        waitForIdle()
        mainClock.autoAdvance = false

        undoTarget = itemRemoval("豆腐", isWholeItem = true)
        repeat(3) { mainClock.advanceTimeByFrame() }

        val shownItemNames = listOf("長ネギ", "豆腐").filter { onAllNodesWithContentDescription("${it}をリストから外しました").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf("長ネギ", "豆腐"), shownItemNames)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 外した品目の知らせから元に戻せる() = runComposeUiTest {
        var undoCount = 0
        setContent { ShoppingList(undoTarget = itemRemoval("長ネギ", isWholeItem = true), onUndo = { undoCount++ }) }

        onNodeWithText("元に戻す").performClick()
        waitForIdle()

        assertEquals(1, undoCount)
    }

    private fun itemRemoval(displayName: String, isWholeItem: Boolean) =
        ShoppingListUndoTarget.ItemRemoval(displayName, sourceIds = emptySet(), isWholeItem = isWholeItem)

    /**
     * iOS の既定の書体は、仮名の幅が Android より狭く、しかも実行するたびに変わりうる。
     * 既定のままだと、Android では3行になる文言も2行と数えるので、どの字も Android と同じ幅（文字の大きさと同じ）になる書体で描く。
     */
    @Composable
    private fun NarrowScreen(content: @Composable (Modifier) -> Unit) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1f)) {
            ScreenPreview {
                val fullWidthFont = FontFamily(SystemFont("Hiragino Sans"))
                val typography = MaterialTheme.typography
                val fullWidthTypography = typography.copy(
                    bodyMedium = typography.bodyMedium.copy(fontFamily = fullWidthFont),
                    labelLarge = typography.labelLarge.copy(fontFamily = fullWidthFont),
                )
                val textWidth = rememberTextMeasurer().measure("アプリを閉じる", fullWidthTypography.bodyMedium).size.width
                check(textWidth == 7 * 15) { "字の幅が Android と違う（7文字で ${textWidth}dp）" }
                MaterialTheme(typography = fullWidthTypography) { content(Modifier.requiredSize(360.dp, 640.dp)) }
            }
        }
    }

    @Composable
    private fun ShoppingList(
        showsPurchaseSaveFailure: Boolean = false,
        showsRemovalFailure: Boolean = false,
        finishStatus: FinishShoppingStatus = FinishShoppingStatus.NOT_REQUESTED,
        undoTarget: ShoppingListUndoTarget? = null,
        onUndo: () -> Unit = {},
    ) {
        NarrowScreen { modifier ->
            ShoppingListScreen(
                uiState = ShoppingListUiState.Shown(persistentListOf(), finishStatus),
                showsPurchaseSaveFailure = showsPurchaseSaveFailure,
                showsRemovalFailure = showsRemovalFailure,
                undoTarget = undoTarget,
                onRetry = {},
                onAddRecipeClick = {},
                onPurchasedToggle = {},
                onPurchaseSaveFailureNoticeFinished = {},
                onUndo = onUndo,
                onUndoTargetDiscardIfStill = {},
                onFinishRequest = {},
                onFinishCancel = {},
                onFinishConfirm = {},
                onRemove = { _, _ -> },
                onFinishFailureNoticeFinished = {},
                onRemovalFailureNoticeFinished = {},
                modifier = modifier,
            )
        }
    }

    @Composable
    private fun Recipe(undoTarget: SessionRecipeId? = null, deletionStatus: RecipeDeletionStatus = RecipeDeletionStatus.NOT_REQUESTED) {
        NarrowScreen { modifier ->
            RecipeScreen(
                uiState = RecipeUiState.Shown("生姜焼き", isDraft = false, persistentListOf(), memo = null, undoTarget, deletionStatus),
                onBack = {},
                onEditClick = {},
                onAddToShoppingListClick = {},
                onRetry = {},
                onUndoAddition = {},
                onUndoTargetDiscardIfStill = {},
                onDeletionRequest = {},
                onDeletionCancel = {},
                onDeletionConfirm = {},
                onDeletionFailureNoticeFinished = {},
                modifier = modifier,
            )
        }
    }

    @Composable
    private fun RemovalFromCart() {
        val snackbarHostState = remember { SnackbarHostState() }
        val message = stringResource(Res.string.recipe_cart_removed)
        val undoLabel = stringResource(Res.string.recipe_cart_removed_undo)
        LaunchedEffect(Unit) { snackbarHostState.showSnackbar(message, actionLabel = undoLabel) }
        NarrowScreen { modifier -> SnackbarHost(snackbarHostState, modifier) }
    }

    private companion object {
        const val LINE_HEIGHT = 22
        const val LONG_ITEM_NAME = "有機栽培のカットトマト缶（食塩不使用・4個パック）"
    }
}

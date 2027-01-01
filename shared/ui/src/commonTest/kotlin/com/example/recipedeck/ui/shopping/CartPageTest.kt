package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class CartPageTest {
    private val recipeId = RecipeId("recipe-mapo-tofu")

    private val recipeFound = GetRecipeResult.Found(
        recipe = Recipe(
            id = recipeId,
            createdAt = Instant.parse("2026-10-04T10:00:00Z"),
            name = assertNotNull(NotBlankString.of("麻婆豆腐")),
            status = RecipeStatus.READY,
            photoRef = null,
            memo = null,
            ingredients = persistentListOf(),
        ),
        ingredients = persistentListOf(),
    )

    private val saveFailed: AddRecipesInBulkState = assertNotNull(
        assertNotNull(AddRecipesInBulkState().placementStarted(recipeId))
            .placementFinished(recipeId, recipeFound)
            .cartOpened()
            .shoppingListAdditionRequested()
            .shoppingListAdditionConfirmed(),
    ).shoppingListAdditionFailed()

    @Test
    @TestCase(Situation.NORMAL)
    fun 見え方の失敗は保存の失敗の知らせと切り替えを除いた残りの中央に出す() = runComposeUiTest {
        setContent { CartPageWithFailedPreview(onPreviewRetry = {}, modifier = Modifier.requiredSize(360.dp, 800.dp).testTag(CART_PAGE)) }

        val spaceAbove = onNodeWithText(FAILURE).getUnclippedBoundsInRoot().top - onNode(isToggleable()).getUnclippedBoundsInRoot().bottom
        val spaceBelow = onNodeWithTag(CART_PAGE).getUnclippedBoundsInRoot().bottom - onNodeWithText(RETRY).getUnclippedBoundsInRoot().bottom
        val expectedDifference = ITEM_SPACING - RETRY_TOUCH_MARGIN
        assertTrue(spaceAbove - spaceBelow - expectedDifference in (-2).dp..2.dp, "上の空きは $spaceAbove、下の空きは $spaceBelow")
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 見え方の失敗が大きな文字で低い画面に収まらなくても再試行のボタンまで送って押せる() = runComposeUiTest {
        var retryCount = 0
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                CartPageWithFailedPreview(onPreviewRetry = { retryCount++ }, modifier = Modifier.requiredSize(360.dp, 320.dp))
            }
        }

        onNode(hasScrollToNodeAction()).performScrollToNode(hasText(RETRY))
        onNodeWithText(RETRY).performScrollTo().performClick()

        assertEquals(1, retryCount)
    }

    @Composable
    private fun CartPageWithFailedPreview(onPreviewRetry: () -> Unit, modifier: Modifier) {
        ScreenPreview {
            CartPage(
                open = AddRecipesInBulkUiState.Open(persistentListOf(), saveFailed, RecipeCartPreview.Failed),
                cartPage = assertIs<AddRecipesInBulkPage.Cart>(saveFailed.page),
                onBackToChoosing = {},
                onCartViewSelect = {},
                onPreviewRetry = onPreviewRetry,
                onCartEntryEdit = {},
                onCartEntryRemove = {},
                onRemovalUndo = {},
                onRemovalUndoDiscardIfStill = {},
                onCloseRequest = {},
                onShoppingListAdditionRequest = {},
                onShoppingListAdditionCancel = {},
                onShoppingListAdditionConfirm = {},
                modifier = modifier,
            )
        }
    }

    private companion object {
        val ITEM_SPACING = 8.dp
        val RETRY_TOUCH_MARGIN = 4.dp
        const val CART_PAGE = "カートの画面"
        const val FAILURE = "買い物リストでの見え方を出せませんでした"
        const val RETRY = "もう一度読み込む"
    }
}

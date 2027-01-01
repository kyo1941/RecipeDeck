package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.width
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class ChoosingPageTest {
    private val recipe = Recipe(
        id = RecipeId("recipe-chicken"),
        createdAt = Instant.parse("2026-10-04T10:00:00Z"),
        name = assertNotNull(NotBlankString.of(RECIPE_NAME)),
        status = RecipeStatus.READY,
        photoRef = null,
        memo = null,
        ingredients = persistentListOf(),
    )

    private fun ComposeUiTest.buttonBounds() = onAllNodes(hasClickAction()).let { buttons ->
        List(buttons.fetchSemanticsNodes().size) { buttons[it].getUnclippedBoundsInRoot() }
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも題名とレシピ名と操作が互いに重ならず画面に収まる() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 2f) }

        val bounds = buttonBounds() + listOf(TITLE, RECIPE_NAME).map { onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot() }
        val outside = bounds.filter { it.left < 0.dp || it.right > NARROW_WIDTH }
        val overlapping = bounds.flatMapIndexed { index, one ->
            bounds.drop(index + 1)
                .filter { other -> one.left < other.right && other.left < one.right && one.top < other.bottom && other.top < one.bottom }
                .map { one to it }
        }
        assertEquals(emptyList<Any>(), outside + overlapping)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でもボタンの文言は折り返さず欠けない() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 2f) }

        val lineHeight = onNodeWithText("−", useUnmergedTree = true).fetchSemanticsNode().size.height
        val wrappedOrCutOff = listOf("材料を調整", "カートに入れる", "カートを見る（0件）").filter { label ->
            val text = onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
            text.size.height > lineHeight || text.boundsInRoot.size != text.size.toSize()
        }
        assertEquals(emptyList(), wrappedOrCutOff)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 長いレシピ名は倍率とボタンに幅を奪われない() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f) }

        val nameWidth = onNodeWithText(RECIPE_NAME, useUnmergedTree = true).getUnclippedBoundsInRoot().width
        assertTrue(nameWidth > NARROW_WIDTH * 0.8f, "レシピ名の幅が $nameWidth しかない")
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率を変えてもボタンの位置は動かない() = runComposeUiTest {
        var state by mutableStateOf(AddRecipesInBulkState())
        setContent { Choosing(width = WIDTH_BARELY_FITTING_BUTTONS, fontScale = 1f, state = state) }
        val before = buttonBounds()

        state = state.withMultiplierDecreased(recipe.id).withMultiplierDecreased(recipe.id)
        onNodeWithText("× 1/4", useUnmergedTree = true).assertExists()

        assertEquals(before, buttonBounds())
    }

    @Composable
    private fun Choosing(width: Dp, fontScale: Float, state: AddRecipesInBulkState = AddRecipesInBulkState()) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale)) {
            ScreenPreview {
                ChoosingPage(
                    open = AddRecipesInBulkUiState.Open(persistentListOf(recipe), state, RecipeCartPreview.Empty),
                    choosingPage = AddRecipesInBulkPage.Choosing(),
                    onMultiplierIncrease = {},
                    onMultiplierDecrease = {},
                    onRecipePlace = {},
                    onChoosableRecipeEdit = {},
                    onCartOpen = {},
                    onCloseRequest = {},
                    onDiscard = {},
                    onDiscardCancel = {},
                    modifier = Modifier.requiredSize(width, 700.dp),
                )
            }
        }
    }

    private companion object {
        val NARROW_WIDTH = 360.dp
        val WIDTH_BARELY_FITTING_BUTTONS = 393.dp
        const val TITLE = "レシピを追加"
        const val RECIPE_NAME = "鶏むね肉とブロッコリーの塩麹レモン炒め（作り置き用）"
    }
}

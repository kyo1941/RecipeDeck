package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.example.recipedeck.usecase.recipe.GetRecipeResult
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
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 2f, state = cartHolding(12)) }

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

        val lineHeight = onNodeWithContentDescription("倍率を下げる", useUnmergedTree = true).fetchSemanticsNode().size.height
        val wrappedOrCutOff = listOf(hasContentDescription("材料を調整"), hasText("カートに入れる")).filter { label ->
            val text = onNode(label, useUnmergedTree = true).fetchSemanticsNode()
            text.size.height > lineHeight || text.boundsInRoot.size != text.size.toSize()
        }
        assertEquals(emptyList(), wrappedOrCutOff.map { it.description })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 長いレシピ名は倍率とカートに入れるボタンに幅を奪われない() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f) }

        val nameWidth = onNodeWithText(RECIPE_NAME, useUnmergedTree = true).getUnclippedBoundsInRoot().width
        assertTrue(nameWidth > NARROW_WIDTH * 0.75f, "レシピ名の幅が $nameWidth しかない")
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率を変えてもボタンの位置は動かない() = runComposeUiTest {
        var state by mutableStateOf(AddRecipesInBulkState())
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f, state = state) }
        val before = buttonBounds()

        state = state.withMultiplierDecreased(recipe.id).withMultiplierDecreased(recipe.id)
        onNodeWithText("× 1/4", useUnmergedTree = true).assertExists()

        assertEquals(before, buttonBounds())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 幅の狭い画面でも標準の文字なら倍率とカートに入れるが1行に並ぶ() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f) }

        assertEquals(spokenTextBounds("倍率を下げる").top, textBounds("カートに入れる").top)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 行の文字の左端と右端は上の段と下の段でそろう() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f) }

        assertEquals(
            textBounds(RECIPE_NAME).left to spokenTextBounds("材料を調整").right,
            spokenTextBounds("倍率を下げる").left to textBounds("カートに入れる").right,
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 押せる所の読み上げの文言はどれも1つだけになる() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f) }

        val spokenTexts = onAllNodes(hasClickAction()).fetchSemanticsNodes().map { button ->
            button.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() } +
                button.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text }
        }
        assertEquals(emptyList(), spokenTexts.filter { it.size != 1 })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率を上げると読み上げる操作を押すと倍率を上げる() = runComposeUiTest {
        var increaseCount = 0
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f, onMultiplierIncrease = { increaseCount++ }) }

        onNodeWithContentDescription("倍率を上げる").performClick()

        assertEquals(1, increaseCount)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 倍率をこれ以上下げられない間は倍率を下げる操作を押せない() = runComposeUiTest {
        val lowestMultiplier = AddRecipesInBulkState().withMultiplierDecreased(recipe.id).withMultiplierDecreased(recipe.id)
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f, state = lowestMultiplier) }

        onNodeWithContentDescription("倍率を下げる").assertIsNotEnabled()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun カートを見ると件数を読み上げる操作を押すとカートを開く() = runComposeUiTest {
        var cartOpenCount = 0
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f, state = cartHolding(1), onCartOpen = { cartOpenCount++ }) }

        onNodeWithContentDescription("カートを見る（1件）").performClick()

        assertEquals(1, cartOpenCount)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun カートが空の間はカートを開く操作を押せない() = runComposeUiTest {
        setContent { Choosing(width = NARROW_WIDTH, fontScale = 1f) }

        onNodeWithContentDescription("カートを見る（0件）").assertIsNotEnabled()
    }

    private fun ComposeUiTest.textBounds(text: String) = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun ComposeUiTest.spokenTextBounds(spokenText: String) =
        onNodeWithContentDescription(spokenText, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun cartHolding(recipeCount: Int): AddRecipesInBulkState = (1..recipeCount).fold(AddRecipesInBulkState()) { state, number ->
        val placed = recipe.copy(id = RecipeId("recipe-in-cart-$number"))
        assertNotNull(state.placementStarted(placed.id)).placementFinished(placed.id, GetRecipeResult.Found(placed, persistentListOf()))
    }

    @Composable
    private fun Choosing(
        width: Dp,
        fontScale: Float,
        state: AddRecipesInBulkState = AddRecipesInBulkState(),
        onMultiplierIncrease: () -> Unit = {},
        onCartOpen: () -> Unit = {},
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale)) {
            ScreenPreview {
                ChoosingPage(
                    open = AddRecipesInBulkUiState.Open(persistentListOf(recipe), state, RecipeCartPreview.Empty),
                    choosingPage = AddRecipesInBulkPage.Choosing(),
                    onMultiplierIncrease = { onMultiplierIncrease() },
                    onMultiplierDecrease = {},
                    onRecipePlace = {},
                    onChoosableRecipeEdit = {},
                    onCartOpen = onCartOpen,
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
        const val TITLE = "レシピを追加"
        const val RECIPE_NAME = "鶏むね肉とブロッコリーの塩麹レモン炒め（作り置き用）"
    }
}

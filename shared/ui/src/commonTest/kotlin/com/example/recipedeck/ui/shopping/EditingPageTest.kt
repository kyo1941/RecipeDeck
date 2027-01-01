package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.isInOneLineWithoutCutOff
import com.example.recipedeck.ui.isInSameRowAs
import com.example.recipedeck.ui.overlappingPairs
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class EditingPageTest {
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

    private val choosableRecipeEditing = assertNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(recipeId))
        .editorLoadFinished(recipeId, recipeFound)

    private val cartEntryEditing = assertNotNull(AddRecipesInBulkState().placementStarted(recipeId))
        .placementFinished(recipeId, recipeFound)
        .cartOpened()
        .cartEntryEditingStarted(recipeId)

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも閉じる操作と題名とカートに入れるは互いに重ならない() = runComposeUiTest {
        setContent { Editing(choosableRecipeEditing, fontScale = 2f) }

        assertEquals(emptyList(), overlappingPairs(listOf(closeBounds(), textBounds(TITLE), textBounds(PLACE))))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも閉じる操作と題名とカートに入れるは画面の幅に収まる() = runComposeUiTest {
        setContent { Editing(choosableRecipeEditing, fontScale = 2f) }

        val bounds = listOf(closeBounds(), textBounds(TITLE), textBounds(PLACE))
        assertEquals(emptyList(), bounds.filter { it.left < 0.dp || it.right > NARROW_WIDTH })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも題名とカートに入れるは折り返さず欠けない() = runComposeUiTest {
        setContent { Editing(choosableRecipeEditing, fontScale = 2f) }

        assertEquals(emptyList(), listOf(TITLE, PLACE).filterNot { isInOneLineWithoutCutOff(it) })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも題名とカートを更新は折り返さず欠けない() = runComposeUiTest {
        setContent { Editing(cartEntryEditing, fontScale = 2f) }

        assertEquals(emptyList(), listOf(TITLE, UPDATE).filterNot { isInOneLineWithoutCutOff(it) })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面では題名を閉じる操作とカートに入れるの下の段に置く() = runComposeUiTest {
        setContent { Editing(choosableRecipeEditing, fontScale = 2f) }

        val (title, close, place) = listOf(textBounds(TITLE), closeBounds(), textBounds(PLACE))
        assertTrue(title.top >= close.bottom && title.top >= place.bottom, "題名 $title、閉じる操作 $close、カートに入れる $place")
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面では題名の左端を中身とそろえる() = runComposeUiTest {
        setContent { Editing(choosableRecipeEditing, fontScale = 2f) }

        assertEquals(textBounds("麻婆豆腐").left, textBounds(TITLE).left)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でもカートに入れるを押せる() = runComposeUiTest {
        val actions = CountedEditorActions()
        setContent { Editing(choosableRecipeEditing, fontScale = 2f, actions) }

        onNodeWithText(PLACE).performClick()

        assertEquals(1, actions.saveCount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 文字を2倍にした狭い画面でも閉じる操作を押せる() = runComposeUiTest {
        val actions = CountedEditorActions()
        setContent { Editing(choosableRecipeEditing, fontScale = 2f, actions) }

        onNodeWithContentDescription(CLOSE).performClick()

        assertEquals(1, actions.closeRequestCount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 幅の狭い画面でも標準の文字なら題名とカートに入れるが1行に並ぶ() = runComposeUiTest {
        setContent { Editing(choosableRecipeEditing, fontScale = 1f) }

        assertTrue(textBounds(PLACE).isInSameRowAs(textBounds(TITLE)), "カートに入れるが題名と別の行にある")
    }

    private fun ComposeUiTest.closeBounds() = onNodeWithContentDescription(CLOSE).getUnclippedBoundsInRoot()

    private fun ComposeUiTest.textBounds(text: String) = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Composable
    private fun Editing(state: AddRecipesInBulkState, fontScale: Float, actions: SessionRecipeEditorActions = CountedEditorActions()) {
        CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale)) {
            ScreenPreview {
                EditingPage(
                    editingPage = assertIs<AddRecipesInBulkPage.Editing>(state.page),
                    editorActions = actions,
                    onEditorRetry = {},
                    onEditorMultiplierSelect = {},
                    modifier = Modifier.requiredSize(NARROW_WIDTH, 700.dp),
                )
            }
        }
    }

    private class CountedEditorActions : SessionRecipeEditorActions {
        var saveCount = 0
            private set
        var closeRequestCount = 0
            private set

        override fun changeRecipeIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
        override fun insertRecipeIngredientFractionSlash(key: Long) = Unit
        override fun changeRecipeIngredientUnit(key: Long, unit: AmountUnit?) = Unit
        override fun changeExcluded(key: Long, isExcluded: Boolean) = Unit
        override fun changeExtraIngredientName(key: Long, name: String) = Unit
        override fun selectExtraItem(key: Long, item: Item) = Unit
        override fun changeExtraIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
        override fun insertExtraIngredientFractionSlash(key: Long) = Unit
        override fun changeExtraIngredientUnit(key: Long, unit: AmountUnit?) = Unit
        override fun addExtraIngredient() = Unit
        override fun removeExtraIngredient(key: Long) = Unit
        override fun save() {
            saveCount++
        }
        override fun requestClose() {
            closeRequestCount++
        }
        override fun discard() = Unit
        override fun keepEditing() = Unit
    }

    private companion object {
        val NARROW_WIDTH = 360.dp
        const val CLOSE = "キャンセル"
        const val TITLE = "材料を調整"
        const val PLACE = "カートに入れる"
        const val UPDATE = "カートを更新"
    }
}

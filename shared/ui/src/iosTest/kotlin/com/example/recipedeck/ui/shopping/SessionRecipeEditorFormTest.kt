package com.example.recipedeck.ui.shopping

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.recipe.IngredientForm
import com.example.recipedeck.ui.recipe.IngredientListForm
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SessionRecipeEditorFormTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 今回だけ足す材料を足すと足した行の材料名に続けて打てる() = runComposeUiTest {
        val recipe = EditedSessionRecipe("長ねぎ")
        setContent {
            ScreenPreview { SessionRecipeEditorForm(recipe.editor, multiplierSelection = null, actions = recipe, modifier = Modifier) }
        }

        onNodeWithText("＋ 材料を足す").performClick()
        onNode(isFocused()).performTextInput("生姜")

        assertEquals(listOf("長ねぎ", "生姜"), recipe.extraNames)
    }

    private class EditedSessionRecipe(extraName: String) : SessionRecipeEditorActions {
        var editor by mutableStateOf(
            SessionRecipeEditorUiState.startingWith(
                SessionRecipeForm(
                    recipeName = checkNotNull(NotBlankString.of("麻婆豆腐")) { "空白でない名前を渡している" },
                    recipeIngredients = persistentListOf(),
                    extraIngredients = IngredientListForm.of(listOf(IngredientForm.empty().withName(extraName))),
                ),
            ),
        )
            private set

        val extraNames: List<String> get() = editor.form.extraIngredients.rows.map { it.ingredient.name }

        override fun changeExtraIngredientName(key: Long, name: String) {
            editor = editor.withExtraIngredientNameChanged(key, name)
        }

        override fun addExtraIngredient() {
            editor = editor.withFormChanged { it.withExtraIngredientAdded() }
        }

        override fun changeRecipeIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
        override fun insertRecipeIngredientFractionSlash(key: Long) = Unit
        override fun changeRecipeIngredientUnit(key: Long, unit: AmountUnit?) = Unit
        override fun changeExcluded(key: Long, isExcluded: Boolean) = Unit
        override fun selectExtraItem(key: Long, item: Item) = Unit
        override fun changeExtraIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
        override fun insertExtraIngredientFractionSlash(key: Long) = Unit
        override fun changeExtraIngredientUnit(key: Long, unit: AmountUnit?) = Unit
        override fun removeExtraIngredient(key: Long) = Unit
        override fun save() = Unit
        override fun requestClose() = Unit
        override fun discard() = Unit
        override fun keepEditing() = Unit
    }
}

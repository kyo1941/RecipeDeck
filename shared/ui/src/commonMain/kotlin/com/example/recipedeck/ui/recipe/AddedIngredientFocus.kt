package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.recipe_editor_add_ingredient
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberAddedIngredientFocus(ingredients: IngredientListForm, focusedNameKey: () -> Long?): AddedIngredientFocus {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val currentRows by rememberUpdatedState(ingredients.rows)
    val currentFocusedNameKey by rememberUpdatedState(focusedNameKey)

    return remember(listState, scope) {
        AddedIngredientFocus(listState, scope, ingredientRows = { currentRows }, focusedNameKey = { currentFocusedNameKey() })
    }
}

internal fun LazyListScope.ingredientRowsWithAddButton(
    addedIngredientFocus: AddedIngredientFocus,
    onAddIngredient: () -> Unit,
    isAddEnabled: Boolean,
    addButtonModifier: Modifier,
    row: @Composable (row: IngredientListForm.Row, modifier: Modifier, nameModifier: Modifier) -> Unit,
) {
    items(addedIngredientFocus.ingredientRows(), key = { it.key }) {
        row(it, addedIngredientFocus.rowModifier(it.key), addedIngredientFocus.nameModifier(it.key))
    }
    item(key = ADD_INGREDIENT_BUTTON_KEY) {
        TextButton(
            onClick = { addedIngredientFocus.focusNameAddedBy(onAddIngredient) },
            enabled = isAddEnabled,
            modifier = addButtonModifier,
        ) {
            Text(stringResource(Res.string.recipe_editor_add_ingredient))
        }
    }
}

internal class AddedIngredientFocus(
    val listState: LazyListState,
    private val scope: CoroutineScope,
    val ingredientRows: () -> ImmutableList<IngredientListForm.Row>,
    private val focusedNameKey: () -> Long?,
) {
    private val lastNameFocusRequester = FocusRequester()
    private val lastRowBringIntoViewRequester = BringIntoViewRequester()
    private var focusingJob: Job? = null

    fun rowModifier(key: Long): Modifier =
        if (key == ingredientRows().lastOrNull()?.key) Modifier.bringIntoViewRequester(lastRowBringIntoViewRequester) else Modifier

    fun nameModifier(key: Long): Modifier =
        if (key == ingredientRows().lastOrNull()?.key) Modifier.focusRequester(lastNameFocusRequester) else Modifier

    fun focusNameAddedBy(addIngredient: () -> Unit) {
        val rowsBefore = ingredientRows()
        val layoutBefore = listState.layoutInfo
        val buttonIndexBefore = layoutBefore.visibleItemsInfo.firstOrNull { it.key == ADD_INGREDIENT_BUTTON_KEY }?.index

        focusingJob?.cancel()
        addIngredient()
        if (buttonIndexBefore == null) return
        focusingJob = scope.launch {
            val layout = snapshotFlow { listState.layoutInfo }.first { it.totalItemsCount != layoutBefore.totalItemsCount }
            val addedKey = ingredientRows().lastOrNull()?.key?.takeUnless { key -> rowsBefore.any { it.key == key } } ?: return@launch
            val addedRowIndex = buttonIndexBefore + layout.totalItemsCount - layoutBefore.totalItemsCount - 1

            if (layout.visibleItemsInfo.none { it.index == addedRowIndex }) listState.scrollToItem(addedRowIndex)
            if (lastNameFocusRequester.requestFocus()) keepRowVisibleWhileNameFocused(addedKey)
        }
    }

    private suspend fun keepRowVisibleWhileNameFocused(key: Long) {
        snapshotFlow { focusedNameKey() to listState.layoutInfo.viewportSize }
            .dropWhile { (focusedKey, _) -> focusedKey != key }
            .takeWhile { (focusedKey, _) -> focusedKey == key }
            .collectLatest { lastRowBringIntoViewRequester.bringIntoView() }
    }
}

private const val ADD_INGREDIENT_BUTTON_KEY = "add-ingredient"

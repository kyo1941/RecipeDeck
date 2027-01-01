package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

@Composable
internal fun rememberAddedIngredientFocus(ingredients: IngredientListForm, focusedNameKey: () -> Long?): AddedIngredientFocus {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val currentKeys by rememberUpdatedState(ingredients.rows.map { it.key })
    val currentFocusedNameKey by rememberUpdatedState(focusedNameKey)

    return remember(listState, scope) {
        AddedIngredientFocus(listState, scope, ingredientKeys = { currentKeys }, focusedNameKey = { currentFocusedNameKey() })
    }
}

internal class AddedIngredientFocus(
    val listState: LazyListState,
    private val scope: CoroutineScope,
    private val ingredientKeys: () -> List<Long>,
    private val focusedNameKey: () -> Long?,
) {
    private val lastNameFocusRequester = FocusRequester()
    private val lastRowBringIntoViewRequester = BringIntoViewRequester()
    private var focusingJob: Job? = null

    fun rowModifier(key: Long): Modifier =
        if (key == ingredientKeys().lastOrNull()) Modifier.bringIntoViewRequester(lastRowBringIntoViewRequester) else Modifier

    fun nameModifier(key: Long): Modifier =
        if (key == ingredientKeys().lastOrNull()) Modifier.focusRequester(lastNameFocusRequester) else Modifier

    /** 一覧には、[ADD_INGREDIENT_BUTTON_KEY] を key にしたボタンを、材料の行のすぐ後に置く。 */
    fun focusNameAddedBy(addIngredient: () -> Unit) {
        val keysBefore = ingredientKeys()
        val buttonIndexBefore = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == ADD_INGREDIENT_BUTTON_KEY }?.index

        focusingJob?.cancel()
        addIngredient()
        if (buttonIndexBefore == null) return
        focusingJob = scope.launch {
            val keysAfter = snapshotFlow(ingredientKeys).first { it != keysBefore }
            val addedKey = keysAfter.lastOrNull()?.takeUnless { it in keysBefore } ?: return@launch
            focusLastName(addedKey, rowIndex = buttonIndexBefore + keysAfter.size - keysBefore.size - 1)
        }
    }

    private suspend fun focusLastName(key: Long, rowIndex: Int) {
        // 足した直後は、一覧がまだ並べ直されていないことがある。
        // そのまま調べると、見える位置に入る行まで画面の外とみなして送ってしまうので、次のフレームまで待つ。
        withFrameNanos {}
        // 画面の外の行はまだ作られておらず、フォーカスを移せないので、先にその行まで送る。
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == rowIndex }) listState.scrollToItem(rowIndex)
        if (lastNameFocusRequester.requestFocus()) keepRowVisibleWhileNameFocused(key)
    }

    /** キーボードで画面が縮むと、フォーカスのある材料名までしか自動では見える位置に残らないので、分量の欄まで残す。 */
    private suspend fun keepRowVisibleWhileNameFocused(key: Long) {
        snapshotFlow { focusedNameKey() to listState.layoutInfo.viewportSize }
            .dropWhile { (focusedKey, _) -> focusedKey != key }
            .takeWhile { (focusedKey, _) -> focusedKey == key }
            .collectLatest { lastRowBringIntoViewRequester.bringIntoView() }
    }
}

internal const val ADD_INGREDIENT_BUTTON_KEY = "add-ingredient"

package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 追加を始めた画面ごとに分ける。知らせを受けて Snackbar を出すのは、追加の画面を閉じた後に見えている、追加を始めた画面だけにするため。 */
sealed interface UndoableRecipeAddition {
    data class FromRecipe(val recipeId: RecipeId, val sessionRecipeId: SessionRecipeId) : UndoableRecipeAddition

    data class FromShoppingList(val sessionRecipeIds: ImmutableList<SessionRecipeId>) : UndoableRecipeAddition
}

class UndoableRecipeAdditions {
    private val _added = MutableSharedFlow<UndoableRecipeAddition>(extraBufferCapacity = 1)
    val added: SharedFlow<UndoableRecipeAddition> = _added.asSharedFlow()

    fun notifyAdded(addition: UndoableRecipeAddition) {
        _added.tryEmit(addition)
    }
}

package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class ShoppingSessionAddition(val recipeId: RecipeId, val sessionRecipeId: SessionRecipeId)

/**
 * 追加の画面の ViewModel は保存した直後に消えるので、追加したことを、戻った先の画面の ViewModel へここで流す。
 * 流したときに受けている ViewModel がなければ落ちる。追加そのものは保存済みで、失うのは元に戻す機会だけなので、それでよい。
 */
class ShoppingSessionAdditions {
    private val _added = MutableSharedFlow<ShoppingSessionAddition>(extraBufferCapacity = 1)
    val added: SharedFlow<ShoppingSessionAddition> = _added.asSharedFlow()

    fun notifyAdded(addition: ShoppingSessionAddition) {
        _added.tryEmit(addition)
    }
}

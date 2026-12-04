package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class UndoableRecipeAddition(val recipeId: RecipeId, val sessionRecipeId: SessionRecipeId)

class UndoableRecipeAdditions {
    private val _added = MutableSharedFlow<UndoableRecipeAddition>(extraBufferCapacity = 1)
    val added: SharedFlow<UndoableRecipeAddition> = _added.asSharedFlow()

    fun notifyAdded(addition: UndoableRecipeAddition) {
        _added.tryEmit(addition)
    }
}

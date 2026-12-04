package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.shopping.SessionRecipeId

fun interface UndoAddingRecipeToShoppingSessionUseCase {
    suspend operator fun invoke(sessionRecipeId: SessionRecipeId)
}

/**
 * TODO: Session 内の Recipe を外す操作と、追加で作った Session を消す操作を作るまでは、何もしない。
 *  元に戻すは、追加する前の Session に戻す（追加で Session ができていたら、Session ごと消す）と決めている。
 */
fun UndoAddingRecipeToShoppingSessionUseCase(): UndoAddingRecipeToShoppingSessionUseCase =
    UndoAddingRecipeToShoppingSessionUseCase { }

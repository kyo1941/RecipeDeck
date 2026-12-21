package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.TransactionRunner
import com.example.recipedeck.domain.TransactionRunnerFailure
import com.example.recipedeck.domain.shopping.PurchaseRecordRepository
import com.example.recipedeck.domain.shopping.PurchaseRecordRepositoryFailure
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingSession
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure

fun interface UndoAddingRecipesToShoppingSessionUseCase {
    suspend operator fun invoke(sessionRecipeIds: List<SessionRecipeId>): UndoAddingRecipesToShoppingSessionResult
}

fun UndoAddingRecipesToShoppingSessionUseCase(
    shoppingSessionRepository: ShoppingSessionRepository,
    purchaseRecordRepository: PurchaseRecordRepository,
    transactionRunner: TransactionRunner,
): UndoAddingRecipesToShoppingSessionUseCase = object : UndoAddingRecipesToShoppingSessionUseCase {
    override suspend fun invoke(sessionRecipeIds: List<SessionRecipeId>): UndoAddingRecipesToShoppingSessionResult {
        if (sessionRecipeIds.isEmpty()) return UndoAddingRecipesToShoppingSessionResult.Undone

        val outcome = transactionRunner.run {
            val session = when (val found = shoppingSessionRepository.findActive()) {
                is Outcome.Success -> found.value ?: return@run UndoAddingRecipesToShoppingSessionResult.NoActiveSession
                is Outcome.Failure -> rollback(found.error.toUndoResult())
            }
            val removed = session.withoutRecipes(sessionRecipeIds.toSet())
            val removedSourceIds = when (removed) {
                ShoppingSession.RecipesRemoved.NotFound -> return@run UndoAddingRecipesToShoppingSessionResult.SessionRecipeNoLongerExists
                is ShoppingSession.RecipesRemoved.Remaining -> removed.removedSourceIds
                is ShoppingSession.RecipesRemoved.BecameEmpty -> removed.removedSourceIds
            }
            if (removedSourceIds.isNotEmpty()) {
                when (val recorded = purchaseRecordRepository.record(session.id, removedSourceIds, isPurchased = false)) {
                    is Outcome.Success -> Unit
                    is Outcome.Failure -> rollback(recorded.error.toUndoResult())
                }
            }
            val updated = when (removed) {
                is ShoppingSession.RecipesRemoved.Remaining -> shoppingSessionRepository.save(removed.session)
                is ShoppingSession.RecipesRemoved.BecameEmpty -> shoppingSessionRepository.delete(session.id)
            }
            when (updated) {
                is Outcome.Success -> UndoAddingRecipesToShoppingSessionResult.Undone
                is Outcome.Failure -> rollback(updated.error.toUndoResult())
            }
        }
        return when (outcome) {
            is Outcome.Success -> outcome.value
            is Outcome.Failure -> outcome.error.toUndoResult()
        }
    }

    private fun ShoppingSessionRepositoryFailure.toUndoResult(): UndoAddingRecipesToShoppingSessionResult = when (this) {
        is ShoppingSessionRepositoryFailure.Unexpected -> UndoAddingRecipesToShoppingSessionResult.Unexpected(cause)
    }

    private fun PurchaseRecordRepositoryFailure.toUndoResult(): UndoAddingRecipesToShoppingSessionResult = when (this) {
        is PurchaseRecordRepositoryFailure.Unexpected -> UndoAddingRecipesToShoppingSessionResult.Unexpected(cause)
    }

    private fun TransactionRunnerFailure.toUndoResult(): UndoAddingRecipesToShoppingSessionResult = when (this) {
        is TransactionRunnerFailure.Unexpected -> UndoAddingRecipesToShoppingSessionResult.Unexpected(cause)
    }
}

sealed interface UndoAddingRecipesToShoppingSessionResult {
    data object Undone : UndoAddingRecipesToShoppingSessionResult
    data object NoActiveSession : UndoAddingRecipesToShoppingSessionResult
    data object SessionRecipeNoLongerExists : UndoAddingRecipesToShoppingSessionResult
    data class Unexpected(val cause: Throwable) : UndoAddingRecipesToShoppingSessionResult
}

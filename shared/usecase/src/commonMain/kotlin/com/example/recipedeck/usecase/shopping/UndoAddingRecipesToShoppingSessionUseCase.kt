package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.TransactionRunner
import com.example.recipedeck.domain.TransactionRunnerFailure
import com.example.recipedeck.domain.TransactionScope
import com.example.recipedeck.domain.shopping.PurchaseRecordRepository
import com.example.recipedeck.domain.shopping.PurchaseRecordRepositoryFailure
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.domain.shopping.ShoppingSession
import com.example.recipedeck.domain.shopping.ShoppingSessionId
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
            when (val removed = session.withoutRecipes(sessionRecipeIds.toSet())) {
                ShoppingSession.RecipesRemoved.NotFound -> UndoAddingRecipesToShoppingSessionResult.SessionRecipeNoLongerExists
                is ShoppingSession.RecipesRemoved.Remaining -> {
                    clearPurchaseRecords(session.id, removed.removedSourceIds)
                    updateSession { shoppingSessionRepository.save(removed.session) }
                }
                is ShoppingSession.RecipesRemoved.BecameEmpty -> {
                    clearPurchaseRecords(session.id, removed.removedSourceIds)
                    updateSession { shoppingSessionRepository.delete(session.id) }
                }
            }
        }
        return when (outcome) {
            is Outcome.Success -> outcome.value
            is Outcome.Failure -> outcome.error.toUndoResult()
        }
    }

    private suspend fun TransactionScope<UndoAddingRecipesToShoppingSessionResult>.clearPurchaseRecords(
        sessionId: ShoppingSessionId,
        sourceIds: Set<ShoppingListItemSourceId>,
    ) {
        if (sourceIds.isEmpty()) return
        when (val recorded = purchaseRecordRepository.record(sessionId, sourceIds, isPurchased = false)) {
            is Outcome.Success -> Unit
            is Outcome.Failure -> rollback(recorded.error.toUndoResult())
        }
    }

    private suspend fun TransactionScope<UndoAddingRecipesToShoppingSessionResult>.updateSession(
        write: suspend () -> Outcome<Unit, ShoppingSessionRepositoryFailure>,
    ): UndoAddingRecipesToShoppingSessionResult = when (val updated = write()) {
        is Outcome.Success -> UndoAddingRecipesToShoppingSessionResult.Undone
        is Outcome.Failure -> rollback(updated.error.toUndoResult())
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

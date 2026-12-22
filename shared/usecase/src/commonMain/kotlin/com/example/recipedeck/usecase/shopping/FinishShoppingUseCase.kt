package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure

fun interface FinishShoppingUseCase {
    suspend operator fun invoke(): FinishShoppingResult
}

fun FinishShoppingUseCase(shoppingSessionRepository: ShoppingSessionRepository): FinishShoppingUseCase = object : FinishShoppingUseCase {
    override suspend fun invoke(): FinishShoppingResult {
        val session = when (val found = shoppingSessionRepository.findActive()) {
            is Outcome.Success -> found.value ?: return FinishShoppingResult.NoActiveSession
            is Outcome.Failure -> return found.error.toFinishShoppingResult()
        }
        return when (val deleted = shoppingSessionRepository.delete(session.id)) {
            is Outcome.Success -> FinishShoppingResult.Finished
            is Outcome.Failure -> deleted.error.toFinishShoppingResult()
        }
    }

    private fun ShoppingSessionRepositoryFailure.toFinishShoppingResult(): FinishShoppingResult = when (this) {
        is ShoppingSessionRepositoryFailure.Unexpected -> FinishShoppingResult.Unexpected(cause)
    }
}

sealed interface FinishShoppingResult {
    data object Finished : FinishShoppingResult
    data object NoActiveSession : FinishShoppingResult
    data class Unexpected(val cause: Throwable) : FinishShoppingResult
}

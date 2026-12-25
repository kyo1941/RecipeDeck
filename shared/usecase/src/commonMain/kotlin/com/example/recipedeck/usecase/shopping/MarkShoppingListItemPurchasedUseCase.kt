package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.shopping.PurchaseRecordRepository
import com.example.recipedeck.domain.shopping.PurchaseRecordRepositoryFailure
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure

fun interface MarkShoppingListItemPurchasedUseCase {
    suspend operator fun invoke(sourceIds: Set<ShoppingListItemSourceId>, isPurchased: Boolean): MarkShoppingListItemPurchasedResult
}

fun MarkShoppingListItemPurchasedUseCase(
    shoppingSessionRepository: ShoppingSessionRepository,
    purchaseRecordRepository: PurchaseRecordRepository,
): MarkShoppingListItemPurchasedUseCase = object : MarkShoppingListItemPurchasedUseCase {
    override suspend fun invoke(sourceIds: Set<ShoppingListItemSourceId>, isPurchased: Boolean): MarkShoppingListItemPurchasedResult {
        val session = when (val found = shoppingSessionRepository.findActive()) {
            is Outcome.Success -> found.value ?: return MarkShoppingListItemPurchasedResult.NoActiveSession
            is Outcome.Failure -> return found.error.toMarkShoppingListItemPurchasedResult()
        }
        val sourceIdsInSession = session.toShoppingList(purchasedSourceIds = emptySet()).flatMap { it.sources }.map { it.id }.toSet()
        val existingSourceIds = sourceIds.intersect(sourceIdsInSession)
            .ifEmpty { return MarkShoppingListItemPurchasedResult.SourceNoLongerExists }

        return when (val recorded = purchaseRecordRepository.record(session.id, existingSourceIds, isPurchased)) {
            is Outcome.Success -> MarkShoppingListItemPurchasedResult.Marked
            is Outcome.Failure -> recorded.error.toMarkShoppingListItemPurchasedResult()
        }
    }

    private fun ShoppingSessionRepositoryFailure.toMarkShoppingListItemPurchasedResult(): MarkShoppingListItemPurchasedResult =
        when (this) {
            is ShoppingSessionRepositoryFailure.Unexpected -> MarkShoppingListItemPurchasedResult.Unexpected(cause)
        }

    private fun PurchaseRecordRepositoryFailure.toMarkShoppingListItemPurchasedResult(): MarkShoppingListItemPurchasedResult =
        when (this) {
            is PurchaseRecordRepositoryFailure.Unexpected -> MarkShoppingListItemPurchasedResult.Unexpected(cause)
        }
}

sealed interface MarkShoppingListItemPurchasedResult {
    data object Marked : MarkShoppingListItemPurchasedResult
    data object NoActiveSession : MarkShoppingListItemPurchasedResult
    data object SourceNoLongerExists : MarkShoppingListItemPurchasedResult
    data class Unexpected(val cause: Throwable) : MarkShoppingListItemPurchasedResult
}

package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure

fun interface MarkShoppingListItemSourcesExcludedUseCase {
    suspend operator fun invoke(sourceIds: Set<ShoppingListItemSourceId>, isExcluded: Boolean): MarkShoppingListItemSourcesExcludedResult
}

fun MarkShoppingListItemSourcesExcludedUseCase(
    shoppingSessionRepository: ShoppingSessionRepository,
): MarkShoppingListItemSourcesExcludedUseCase = object : MarkShoppingListItemSourcesExcludedUseCase {
    override suspend fun invoke(sourceIds: Set<ShoppingListItemSourceId>, isExcluded: Boolean): MarkShoppingListItemSourcesExcludedResult {
        val session = when (val found = shoppingSessionRepository.findActive()) {
            is Outcome.Success -> found.value ?: return MarkShoppingListItemSourcesExcludedResult.NoActiveSession
            is Outcome.Failure -> return found.error.toMarkShoppingListItemSourcesExcludedResult()
        }
        val marked = session.withRecipeSourcesMarkedExcluded(sourceIds, isExcluded)
            ?: return MarkShoppingListItemSourcesExcludedResult.SourceNoLongerExists
        return when (val saved = shoppingSessionRepository.save(marked.session)) {
            is Outcome.Success -> MarkShoppingListItemSourcesExcludedResult.Marked(marked.changedSourceIds)
            is Outcome.Failure -> saved.error.toMarkShoppingListItemSourcesExcludedResult()
        }
    }

    private fun ShoppingSessionRepositoryFailure.toMarkShoppingListItemSourcesExcludedResult(): MarkShoppingListItemSourcesExcludedResult =
        when (this) {
            is ShoppingSessionRepositoryFailure.Unexpected -> MarkShoppingListItemSourcesExcludedResult.Unexpected(cause)
        }
}

sealed interface MarkShoppingListItemSourcesExcludedResult {
    data class Marked(val changedSourceIds: Set<ShoppingListItemSourceId>) : MarkShoppingListItemSourcesExcludedResult
    data object NoActiveSession : MarkShoppingListItemSourcesExcludedResult
    data object SourceNoLongerExists : MarkShoppingListItemSourcesExcludedResult
    data class Unexpected(val cause: Throwable) : MarkShoppingListItemSourcesExcludedResult
}

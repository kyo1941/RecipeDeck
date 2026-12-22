package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.TransactionRunner
import com.example.recipedeck.domain.TransactionRunnerFailure
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.shopping.ShoppingSessionRepository
import com.example.recipedeck.domain.shopping.ShoppingSessionRepositoryFailure

fun interface MergeItemsUseCase {
    suspend operator fun invoke(mergedItemId: ItemId, remainingItemId: ItemId): MergeItemsResult
}

fun MergeItemsUseCase(
    itemRepository: ItemRepository,
    recipeRepository: RecipeRepository,
    shoppingSessionRepository: ShoppingSessionRepository,
    transactionRunner: TransactionRunner,
): MergeItemsUseCase = object : MergeItemsUseCase {
    override suspend fun invoke(mergedItemId: ItemId, remainingItemId: ItemId): MergeItemsResult {
        if (mergedItemId == remainingItemId) return MergeItemsResult.SameItem

        val outcome = transactionRunner.run {
            when (val found = itemRepository.findByIds(setOf(mergedItemId, remainingItemId))) {
                is Outcome.Success -> if (found.value.size < 2) rollback(MergeItemsResult.ItemNoLongerExists)
                is Outcome.Failure -> rollback(found.error.toMergeItemsResult())
            }

            val recipes = when (val found = recipeRepository.findUsingItem(mergedItemId)) {
                is Outcome.Success -> found.value
                is Outcome.Failure -> rollback(found.error.toMergeItemsResult())
            }
            recipes.forEach { recipe ->
                when (val saved = recipeRepository.save(recipe.withItemReplaced(mergedItemId, remainingItemId))) {
                    is Outcome.Success -> Unit
                    is Outcome.Failure -> rollback(saved.error.toMergeItemsResult())
                }
            }

            val session = when (val found = shoppingSessionRepository.findActive()) {
                is Outcome.Success -> found.value
                is Outcome.Failure -> rollback(found.error.toMergeItemsResult())
            }
            val relinkedSession = session?.withItemLinkReplaced(mergedItemId, remainingItemId)
            if (relinkedSession != null && relinkedSession != session) {
                when (val saved = shoppingSessionRepository.save(relinkedSession)) {
                    is Outcome.Success -> Unit
                    is Outcome.Failure -> rollback(saved.error.toMergeItemsResult())
                }
            }

            when (val deleted = itemRepository.delete(mergedItemId)) {
                is Outcome.Success -> MergeItemsResult.Merged
                is Outcome.Failure -> rollback(deleted.error.toMergeItemsResult())
            }
        }
        return when (outcome) {
            is Outcome.Success -> outcome.value
            is Outcome.Failure -> outcome.error.toMergeItemsResult()
        }
    }

    private fun ItemRepositoryFailure.toMergeItemsResult(): MergeItemsResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> MergeItemsResult.Unexpected(cause)
    }

    private fun RecipeRepositoryFailure.toMergeItemsResult(): MergeItemsResult = when (this) {
        is RecipeRepositoryFailure.Unexpected -> MergeItemsResult.Unexpected(cause)
    }

    private fun ShoppingSessionRepositoryFailure.toMergeItemsResult(): MergeItemsResult = when (this) {
        is ShoppingSessionRepositoryFailure.Unexpected -> MergeItemsResult.Unexpected(cause)
    }

    private fun TransactionRunnerFailure.toMergeItemsResult(): MergeItemsResult = when (this) {
        is TransactionRunnerFailure.Unexpected -> MergeItemsResult.Unexpected(cause)
    }
}

sealed interface MergeItemsResult {
    data object Merged : MergeItemsResult
    data object SameItem : MergeItemsResult
    data object ItemNoLongerExists : MergeItemsResult
    data class Unexpected(val cause: Throwable) : MergeItemsResult
}

package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure

fun interface GetItemUseCase {
    suspend operator fun invoke(itemId: ItemId): GetItemResult
}

fun GetItemUseCase(
    itemRepository: ItemRepository,
): GetItemUseCase = object : GetItemUseCase {
    override suspend fun invoke(itemId: ItemId): GetItemResult =
        when (val found = itemRepository.findById(itemId)) {
            is Outcome.Success -> found.value?.let(GetItemResult::Found) ?: GetItemResult.ItemNoLongerExists
            is Outcome.Failure -> found.error.toGetItemResult()
        }

    private fun ItemRepositoryFailure.toGetItemResult(): GetItemResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> GetItemResult.Unexpected(cause)
    }
}

sealed interface GetItemResult {
    data class Found(val item: Item) : GetItemResult
    data object ItemNoLongerExists : GetItemResult
    data class Unexpected(val cause: Throwable) : GetItemResult
}

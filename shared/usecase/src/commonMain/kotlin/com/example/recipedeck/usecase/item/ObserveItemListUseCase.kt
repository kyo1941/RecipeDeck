package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun interface ObserveItemListUseCase {
    operator fun invoke(): Flow<ObserveItemListResult>
}

fun ObserveItemListUseCase(
    itemRepository: ItemRepository,
): ObserveItemListUseCase = object : ObserveItemListUseCase {
    override fun invoke(): Flow<ObserveItemListResult> =
        itemRepository.observeAll().map { found ->
            when (found) {
                is Outcome.Success -> ObserveItemListResult.Listed(found.value)
                is Outcome.Failure -> found.error.toObserveItemListResult()
            }
        }

    private fun ItemRepositoryFailure.toObserveItemListResult(): ObserveItemListResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> ObserveItemListResult.Unexpected(cause)
    }
}

sealed interface ObserveItemListResult {
    data class Listed(val items: ImmutableSet<Item>) : ObserveItemListResult
    data class Unexpected(val cause: Throwable) : ObserveItemListResult
}

package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure

fun interface FindRegisteredItemUseCase {
    suspend operator fun invoke(displayName: String, renamingItemId: ItemId?): FindRegisteredItemResult
}

fun FindRegisteredItemUseCase(
    itemRepository: ItemRepository,
): FindRegisteredItemUseCase = object : FindRegisteredItemUseCase {
    override suspend fun invoke(displayName: String, renamingItemId: ItemId?): FindRegisteredItemResult {
        val typedDisplayName = NotBlankString.of(displayName) ?: return FindRegisteredItemResult.NotRegistered

        return when (val found = itemRepository.findByDisplayName(typedDisplayName)) {
            is Outcome.Success ->
                found.value
                    ?.takeIf { it.id != renamingItemId }
                    ?.let(FindRegisteredItemResult::Registered)
                    ?: FindRegisteredItemResult.NotRegistered
            is Outcome.Failure -> found.error.toFindRegisteredItemResult()
        }
    }

    private fun ItemRepositoryFailure.toFindRegisteredItemResult(): FindRegisteredItemResult = when (this) {
        is ItemRepositoryFailure.Unexpected -> FindRegisteredItemResult.Unexpected(cause)
    }
}

sealed interface FindRegisteredItemResult {
    data class Registered(val item: Item) : FindRegisteredItemResult
    data object NotRegistered : FindRegisteredItemResult
    data class Unexpected(val cause: Throwable) : FindRegisteredItemResult
}

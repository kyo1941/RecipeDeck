package com.example.recipedeck.ui.item

import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.usecase.item.FindRegisteredItemResult
import com.example.recipedeck.usecase.item.FindRegisteredItemUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration.Companion.milliseconds

class RegisteredItemFinder(private val findRegisteredItem: FindRegisteredItemUseCase) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun registeredItemMatches(displayNames: Flow<String>, renamingItemId: ItemId?): Flow<RegisteredItemMatch> =
        displayNames.distinctUntilChanged().transformLatest { displayName ->
            delay(TYPING_PAUSE)
            when (val result = findRegisteredItem(displayName, renamingItemId)) {
                is FindRegisteredItemResult.Registered -> emit(RegisteredItemMatch(displayName, result.item))
                FindRegisteredItemResult.NotRegistered -> Unit
                is FindRegisteredItemResult.Unexpected -> logger.e(result.cause) { "登録済みの Item かを確かめられなかった" }
            }
        }

    private companion object {
        val TYPING_PAUSE = 300.milliseconds
        val logger = Logger.withTag("RegisteredItemFinder")
    }
}

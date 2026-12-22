package com.example.recipedeck.ui.recipe

import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.usecase.item.SearchItemsResult
import com.example.recipedeck.usecase.item.SearchItemsUseCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

class ItemCandidateSearcher(private val searchItems: SearchItemsUseCase) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun foundItems(queries: Flow<ItemQuery?>): Flow<FoundItems> =
        // 探す名前がなくなったとき（候補を選んだときなど）も前の検索を取り消すため、null を先に取り除かない。
        queries.distinctUntilChanged().transformLatest { query ->
            if (query == null) return@transformLatest
            val items = when (val result = searchItems(query.keyword)) {
                is SearchItemsResult.Found -> result.items
                is SearchItemsResult.Unexpected -> persistentListOf<Item>().also { logger.e(result.cause) { "材料の名前で Item を探せなかった" } }
            }
            emit(FoundItems(query, items))
        }

    private companion object {
        val logger = Logger.withTag("ItemCandidateSearcher")
    }
}

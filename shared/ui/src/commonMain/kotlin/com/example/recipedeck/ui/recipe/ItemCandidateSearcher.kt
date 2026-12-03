package com.example.recipedeck.ui.recipe

import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.usecase.item.SearchItemsResult
import com.example.recipedeck.usecase.item.SearchItemsUseCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

class ItemCandidateSearcher(private val searchItems: SearchItemsUseCase) {
    suspend fun searchWhenQueried(queries: Flow<ItemQuery?>, onFound: (FoundItems) -> Unit) {
        // 探す名前がなくなったとき（候補を選んだときなど）も前の検索を取り消すため、null も collectLatest に流す。
        queries.distinctUntilChanged().collectLatest { query ->
            if (query == null) return@collectLatest
            val items = when (val result = searchItems(query.keyword)) {
                is SearchItemsResult.Found -> result.items
                is SearchItemsResult.Unexpected -> persistentListOf<Item>().also { logger.e(result.cause) { "材料の名前で Item を探せなかった" } }
            }
            onFound(FoundItems(query, items))
        }
    }

    private companion object {
        val logger = Logger.withTag("ItemCandidateSearcher")
    }
}

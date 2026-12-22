package com.example.recipedeck.domain.item

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.Outcome
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.coroutines.flow.Flow

interface ItemRepository {
    suspend fun save(item: Item): Outcome<Unit, ItemRepositoryFailure>
    suspend fun delete(id: ItemId): Outcome<Unit, ItemRepositoryFailure>
    suspend fun findById(id: ItemId): Outcome<Item?, ItemRepositoryFailure>
    suspend fun findByIds(ids: Set<ItemId>): Outcome<ImmutableList<Item>, ItemRepositoryFailure>
    fun observeAll(): Flow<Outcome<ImmutableSet<Item>, ItemRepositoryFailure>>
    fun observeByIds(ids: Set<ItemId>): Flow<Outcome<ImmutableList<Item>, ItemRepositoryFailure>>
    suspend fun findByDisplayName(displayName: NotBlankString): Outcome<Item?, ItemRepositoryFailure>
    suspend fun findByDisplayNames(displayNames: Set<NotBlankString>): Outcome<ImmutableList<Item>, ItemRepositoryFailure>
    suspend fun search(keyword: NotBlankString): Outcome<ImmutableList<Item>, ItemRepositoryFailure>
}

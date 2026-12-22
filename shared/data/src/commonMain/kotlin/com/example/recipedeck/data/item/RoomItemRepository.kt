package com.example.recipedeck.data.item

import com.example.recipedeck.data.RecipeDeckDatabase
import com.example.recipedeck.data.observeOutcomeOf
import com.example.recipedeck.data.outcomeOf
import com.example.recipedeck.data.storedNotBlankStringOf
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepository
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.Flow

class RoomItemRepository(private val database: RecipeDeckDatabase) : ItemRepository {
    private val dao = database.itemDao()

    override suspend fun save(item: Item): Outcome<Unit, ItemRepositoryFailure> =
        outcomeOf(ItemRepositoryFailure::Unexpected) { dao.save(item.id.value, item.displayName.value) }

    override suspend fun delete(id: ItemId): Outcome<Unit, ItemRepositoryFailure> =
        outcomeOf(ItemRepositoryFailure::Unexpected) { dao.delete(id.value) }

    override suspend fun findById(id: ItemId): Outcome<Item?, ItemRepositoryFailure> =
        outcomeOf(ItemRepositoryFailure::Unexpected) { dao.findById(id.value)?.toItem() }

    override suspend fun findByIds(ids: Set<ItemId>): Outcome<ImmutableList<Item>, ItemRepositoryFailure> =
        outcomeOf(ItemRepositoryFailure::Unexpected) { dao.findByIds(ids.map { it.value }).toItems() }

    override fun observeAll(): Flow<Outcome<ImmutableSet<Item>, ItemRepositoryFailure>> =
        database.observeOutcomeOf(ItemEntity.TABLE_NAME, toFailure = ItemRepositoryFailure::Unexpected) {
            dao.findAll().map { it.toItem() }.toImmutableSet()
        }

    override fun observeByIds(ids: Set<ItemId>): Flow<Outcome<ImmutableList<Item>, ItemRepositoryFailure>> =
        database.observeOutcomeOf(ItemEntity.TABLE_NAME, toFailure = ItemRepositoryFailure::Unexpected) {
            dao.findByIds(ids.map { it.value }).toItems()
        }

    override suspend fun findByDisplayName(displayName: NotBlankString): Outcome<Item?, ItemRepositoryFailure> =
        outcomeOf(ItemRepositoryFailure::Unexpected) { dao.findByDisplayName(displayName.value)?.toItem() }

    override suspend fun findByDisplayNames(
        displayNames: Set<NotBlankString>,
    ): Outcome<ImmutableList<Item>, ItemRepositoryFailure> =
        outcomeOf(ItemRepositoryFailure::Unexpected) { dao.findByDisplayNames(displayNames.map { it.value }).toItems() }

    override suspend fun search(keyword: NotBlankString): Outcome<ImmutableList<Item>, ItemRepositoryFailure> =
        outcomeOf(ItemRepositoryFailure::Unexpected) { dao.search(keyword.value).toItems() }
}

private fun List<ItemEntity>.toItems(): ImmutableList<Item> = map { it.toItem() }.toImmutableList()

private fun ItemEntity.toItem(): Item = Item(
    id = ItemId(id),
    displayName = storedNotBlankStringOf(displayName) { "Item $id の表示名" },
)

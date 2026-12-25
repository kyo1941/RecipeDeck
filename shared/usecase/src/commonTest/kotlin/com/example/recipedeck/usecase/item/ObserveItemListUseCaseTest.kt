package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ObserveItemListUseCaseTest {
    private val itemRepository = FakeItemRepository()
    private val observeItemList = ObserveItemListUseCase(itemRepository)

    @Test
    @TestCase(Situation.NORMAL)
    fun 登録されているItemを返す() = runTest {
        val onion = Item(ItemId("item-onion"), notBlankStringOrFail("玉ねぎ"))
        itemRepository.savedItems += onion

        assertEquals(ObserveItemListResult.Listed(persistentSetOf(onion)), observeItemList().first())
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        itemRepository.findFailure = ItemRepositoryFailure.Unexpected(cause)

        assertEquals(ObserveItemListResult.Unexpected(cause), observeItemList().first())
    }
}

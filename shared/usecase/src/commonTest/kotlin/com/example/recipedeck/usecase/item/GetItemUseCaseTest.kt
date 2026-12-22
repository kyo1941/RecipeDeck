package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class GetItemUseCaseTest {
    private val itemRepository = FakeItemRepository()
    private val getItem = GetItemUseCase(itemRepository)

    @Test
    fun 指定されたItemを返し無ければそのことを返す() = runTest {
        val onion = Item(ItemId("item-onion"), notBlankStringOrFail("玉ねぎ"))
        itemRepository.savedItems += onion

        assertEquals(GetItemResult.Found(onion), getItem(onion.id))
        assertEquals(GetItemResult.ItemNoLongerExists, getItem(ItemId("item-tofu")))
    }

    @Test
    fun 読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        itemRepository.findFailure = ItemRepositoryFailure.Unexpected(cause)

        assertEquals(GetItemResult.Unexpected(cause), getItem(ItemId("item-onion")))
    }
}

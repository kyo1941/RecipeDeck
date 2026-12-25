package com.example.recipedeck.usecase.item

import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.item.ItemRepositoryFailure
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.usecase.notBlankStringOrFail
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FindRegisteredItemUseCaseTest {
    private val onion = Item(ItemId("item-onion"), notBlankStringOrFail("玉ねぎ"))
    private val itemRepository = FakeItemRepository().apply { savedItems += onion }
    private val findRegisteredItem = FindRegisteredItemUseCase(itemRepository)

    @Test
    @TestCase(Situation.NORMAL)
    fun 前後の空白を除いた表示名が完全に一致するItemだけを返す() = runTest {
        assertEquals(FindRegisteredItemResult.Registered(onion), findRegisteredItem(" 玉ねぎ　", renamingItemId = null))
        assertEquals(FindRegisteredItemResult.NotRegistered, findRegisteredItem("玉ね", renamingItemId = null))
        assertEquals(FindRegisteredItemResult.NotRegistered, findRegisteredItem(" 　", renamingItemId = null))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 名前を変えるItem自身は登録済みとして返さない() = runTest {
        assertEquals(FindRegisteredItemResult.NotRegistered, findRegisteredItem("玉ねぎ", renamingItemId = onion.id))
        assertEquals(FindRegisteredItemResult.Registered(onion), findRegisteredItem("玉ねぎ", renamingItemId = ItemId("item-tofu")))
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 読み込みに失敗したら原因を持った予期しない失敗を返す() = runTest {
        val cause = IllegalStateException("保存先から読み込めない")
        itemRepository.findFailure = ItemRepositoryFailure.Unexpected(cause)

        assertEquals(FindRegisteredItemResult.Unexpected(cause), findRegisteredItem("玉ねぎ", renamingItemId = null))
    }
}

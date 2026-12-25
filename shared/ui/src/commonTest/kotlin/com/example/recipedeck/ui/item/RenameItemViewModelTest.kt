package com.example.recipedeck.ui.item

import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.recipe.FakeLeftoverRecipeEditStore
import com.example.recipedeck.ui.recipe.LeftoverRecipeEdit
import com.example.recipedeck.ui.recipe.LeftoverRecipeEditKey
import com.example.recipedeck.usecase.item.FindRegisteredItemResult
import com.example.recipedeck.usecase.item.FindRegisteredItemUseCase
import com.example.recipedeck.usecase.item.GetItemResult
import com.example.recipedeck.usecase.item.GetItemUseCase
import com.example.recipedeck.usecase.item.MergeItemsResult
import com.example.recipedeck.usecase.item.MergeItemsUseCase
import com.example.recipedeck.usecase.item.RenameItemResult
import com.example.recipedeck.usecase.item.RenameItemUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class RenameItemViewModelTest {
    private val misspelledOnion = item("item-misspelled-onion", "玉ねき")
    private val onion = item("item-onion", "玉ねぎ")

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun leftoverEdit(selected: String, name: String) = LeftoverRecipeEdit(
        name = "味噌汁",
        isDraft = false,
        memo = "",
        ingredients = listOf(LeftoverRecipeEdit.Ingredient(name = name, selectedItemId = selected, quantity = "1", unit = null)),
    )

    private val leftoverEdits = FakeLeftoverRecipeEditStore(
        LeftoverRecipeEditKey.NewRecipe to leftoverEdit(misspelledOnion.id.value, "玉ねき"),
    )
    private val mergeRequests = mutableListOf<Pair<ItemId, ItemId>>()

    private fun viewModel(
        getItem: GetItemUseCase = GetItemUseCase { GetItemResult.Found(misspelledOnion) },
        renameItem: RenameItemUseCase = RenameItemUseCase { _, _ -> RenameItemResult.AlreadyExists(onion) },
        mergeResult: MergeItemsResult = MergeItemsResult.Merged,
        findRegisteredItem: FindRegisteredItemUseCase = FindRegisteredItemUseCase { _, _ -> FindRegisteredItemResult.NotRegistered },
    ) = RenameItemViewModel(
        itemId = misspelledOnion.id,
        getItem = getItem,
        renameItem = renameItem,
        mergeItems = MergeItemsUseCase { itemIdToRemove, itemIdToKeep ->
            mergeRequests += itemIdToRemove to itemIdToKeep
            mergeResult
        },
        leftoverEdits = leftoverEdits,
        registeredItemFinder = RegisteredItemFinder(findRegisteredItem),
    )

    private val RenameItemViewModel.editor: ItemEditorUiState get() = assertIs<RenameItemUiState.Editing>(uiState.value).editor

    @Test
    @TestCase(Situation.NORMAL)
    fun 今の表示名を読んで入力欄に入れる() = runTest {
        assertEquals("玉ねき", viewModel().editor.displayName)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun Itemがなければそのことを状態にする() = runTest {
        assertEquals(RenameItemUiState.NoLongerExists, viewModel(getItem = { GetItemResult.ItemNoLongerExists }).uiState.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 読み込みに失敗したらそのことを状態にする() = runTest {
        assertEquals(RenameItemUiState.LoadFailed, viewModel(getItem = { GetItemResult.Unexpected(IllegalStateException()) }).uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL, confirmsStepByStep = true)
    fun 再試行するとItemを読み直す() = runTest {
        val results = ArrayDeque(listOf(GetItemResult.Unexpected(IllegalStateException()), GetItemResult.Found(misspelledOnion)))
        val viewModel = viewModel(getItem = { results.removeFirst() })
        assertEquals(RenameItemUiState.LoadFailed, viewModel.uiState.value)

        viewModel.retry()

        assertEquals("玉ねき", viewModel.editor.displayName)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 表示名を変えられたら残った編集の材料の表示名もそろえて閉じる() = runTest {
        val renamed = mutableListOf<Pair<ItemId, String>>()
        val viewModel = viewModel(renameItem = { itemId, displayName ->
            renamed += itemId to displayName
            RenameItemResult.Renamed(item(itemId.value, "たまねぎ"))
        })
        viewModel.changeDisplayName("たまねぎ ")

        viewModel.save()

        assertEquals(listOf(misspelledOnion.id to "たまねぎ "), renamed)
        assertEquals(leftoverEdit(misspelledOnion.id.value, "たまねぎ"), leftoverEdits.edits.value[LeftoverRecipeEditKey.NewRecipe])
        assertEquals(RenameItemUiState.Closed, viewModel.uiState.value)
        assertEquals(emptyList(), mergeRequests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 登録済みのItemと一致したらまとめる前に確かめる() = runTest {
        val viewModel = viewModel()
        viewModel.changeDisplayName("玉ねぎ")

        viewModel.save()

        assertEquals(onion, assertIs<RenameItemUiState.ConfirmingMerge>(viewModel.uiState.value).itemToKeep)
        assertEquals(emptyList(), mergeRequests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun まとめないなら何も変えずに入力へ戻る() = runTest {
        val viewModel = viewModel()
        viewModel.changeDisplayName("玉ねぎ")
        viewModel.save()

        viewModel.cancelMerge()

        assertEquals("玉ねぎ", viewModel.editor.displayName)
        assertEquals(ItemEditorPhase.Editing, viewModel.editor.phase)
        assertEquals(onion, viewModel.editor.registeredItem)
        assertEquals(emptyList(), mergeRequests)
        assertEquals(0, leftoverEdits.writes)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun まとめると登録済みのItemを残し残った編集の材料も付け替えて閉じる() = runTest {
        val viewModel = viewModel()
        viewModel.save()

        viewModel.merge()

        assertEquals(listOf(misspelledOnion.id to onion.id), mergeRequests)
        assertEquals(leftoverEdit(onion.id.value, "玉ねぎ"), leftoverEdits.edits.value[LeftoverRecipeEditKey.NewRecipe])
        assertEquals(RenameItemUiState.Closed, viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun まとめるのに失敗したら残った編集を変えずに失敗を示す() = runTest {
        val viewModel = viewModel(mergeResult = MergeItemsResult.Unexpected(IllegalStateException()))
        viewModel.save()

        viewModel.merge()

        assertEquals(ItemEditorPhase.SaveFailed, viewModel.editor.phase)
        assertEquals(0, leftoverEdits.writes)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 確かめずにまとめる操作を呼んでも何もしない() = runTest {
        viewModel().merge()

        assertEquals(emptyList(), mergeRequests)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 登録済みかを確かめるときは名前を変えるItem自身を除く() = runTest {
        val renamingItemIds = mutableListOf<ItemId?>()
        viewModel(findRegisteredItem = { _, renamingItemId ->
            renamingItemIds += renamingItemId
            FindRegisteredItemResult.NotRegistered
        })
        testScheduler.advanceUntilIdle()

        assertEquals(listOf<ItemId?>(misspelledOnion.id), renamingItemIds)
    }
}

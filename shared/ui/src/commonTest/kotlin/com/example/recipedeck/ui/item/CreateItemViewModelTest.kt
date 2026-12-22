package com.example.recipedeck.ui.item

import com.example.recipedeck.usecase.item.CreateItemResult
import com.example.recipedeck.usecase.item.CreateItemUseCase
import com.example.recipedeck.usecase.item.FindRegisteredItemResult
import com.example.recipedeck.usecase.item.FindRegisteredItemUseCase
import kotlinx.coroutines.CompletableDeferred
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
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class CreateItemViewModelTest {
    private val onion = item("item-onion", "玉ねぎ")

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        createItem: CreateItemUseCase = CreateItemUseCase { CreateItemResult.Created(onion.id) },
        findRegisteredItem: FindRegisteredItemUseCase = FindRegisteredItemUseCase { _, _ -> FindRegisteredItemResult.NotRegistered },
    ) = CreateItemViewModel(createItem, RegisteredItemFinder(findRegisteredItem))

    private val CreateItemViewModel.editor: ItemEditorUiState get() = assertIs<CreateItemUiState.Editing>(uiState.value).editor

    @Test
    fun 打った表示名でItemを作れたら閉じる() = runTest {
        val created = mutableListOf<String>()
        val viewModel = viewModel(createItem = {
            created += it
            CreateItemResult.Created(onion.id)
        })
        viewModel.changeDisplayName("玉ねぎ")

        viewModel.save()

        assertEquals(listOf("玉ねぎ"), created)
        assertEquals(CreateItemUiState.Closed, viewModel.uiState.value)
    }

    @Test
    fun 保存を連打しても1回だけ作る() = runTest {
        val result = CompletableDeferred<CreateItemResult>()
        var calls = 0
        val viewModel = viewModel(createItem = {
            calls++
            result.await()
        })

        viewModel.save()
        viewModel.save()
        assertEquals(ItemEditorPhase.Saving, viewModel.editor.phase)
        result.complete(CreateItemResult.Created(onion.id))

        assertEquals(1, calls)
        assertEquals(CreateItemUiState.Closed, viewModel.uiState.value)
    }

    @Test
    fun 作れなかった理由ごとに入力を残して示す() = runTest {
        val results = ArrayDeque(
            listOf(CreateItemResult.DisplayNameRequired, CreateItemResult.AlreadyExists(onion), CreateItemResult.Unexpected(IllegalStateException())),
        )
        val viewModel = viewModel(createItem = { results.removeFirst() })
        viewModel.changeDisplayName("玉ねぎ")

        viewModel.save()
        assertEquals(ItemEditorPhase.DisplayNameRequired, viewModel.editor.phase)

        viewModel.save()
        assertEquals(ItemEditorPhase.Editing, viewModel.editor.phase)
        assertEquals(onion, viewModel.editor.registeredItem)

        viewModel.save()
        assertEquals(ItemEditorPhase.SaveFailed, viewModel.editor.phase)
        assertEquals("玉ねぎ", viewModel.editor.displayName)
    }

    @Test
    fun 打つ手が止まってから登録済みかを確かめて示す() = runTest {
        val checked = mutableListOf<String>()
        val viewModel = viewModel(findRegisteredItem = { displayName, _ ->
            checked += displayName
            if (displayName == "玉ねぎ") FindRegisteredItemResult.Registered(onion) else FindRegisteredItemResult.NotRegistered
        })
        testScheduler.advanceUntilIdle()
        checked.clear()

        viewModel.changeDisplayName("玉ね")
        testScheduler.advanceTimeBy(100)
        viewModel.changeDisplayName("玉ねぎ")
        assertNull(viewModel.editor.registeredItem)
        testScheduler.advanceUntilIdle()

        assertEquals(listOf("玉ねぎ"), checked)
        assertEquals(onion, viewModel.editor.registeredItem)
    }

    @Test
    fun 入力があれば破棄するかを確かめてから閉じる() = runTest {
        val viewModel = viewModel()
        viewModel.changeDisplayName("玉ねぎ")

        viewModel.requestClose()
        assertEquals(ItemEditorPhase.ConfirmingDiscard, viewModel.editor.phase)
        viewModel.discard()

        assertEquals(CreateItemUiState.Closed, viewModel.uiState.value)
    }
}

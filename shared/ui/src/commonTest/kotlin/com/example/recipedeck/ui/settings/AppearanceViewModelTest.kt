package com.example.recipedeck.ui.settings

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceViewModelTest {
    private val store = FakeAppearanceStore(Appearance.LIGHT)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存してある外観で始める() {
        val viewModel = AppearanceViewModel(store)

        assertEquals(AppearanceUiState.Shown(Appearance.LIGHT), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選んだ外観を保存して切り替える() {
        val viewModel = AppearanceViewModel(store)

        viewModel.select(Appearance.DARK)

        assertEquals(Appearance.DARK, store.appearance.value)
        assertEquals(AppearanceUiState.Shown(Appearance.DARK), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun 保存できなかったら外観を変えずに知らせる() {
        store.failsWrites = true
        val viewModel = AppearanceViewModel(store)

        viewModel.select(Appearance.DARK)

        assertEquals(AppearanceUiState.Shown(Appearance.LIGHT), viewModel.uiState.value)
        assertTrue(viewModel.showsSaveFailure.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 保存できなかった後に選び直して保存できたら知らせを消す() {
        store.failsWrites = true
        val viewModel = AppearanceViewModel(store)
        viewModel.select(Appearance.DARK)
        store.failsWrites = false

        viewModel.select(Appearance.DARK)

        assertFalse(viewModel.showsSaveFailure.value)
    }
}

package com.example.recipedeck.ui.settings

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class OpenSourceLibraryListViewModelTest {
    private val apache = OpenSourceLicense("Apache License 2.0", "Apache の全文")
    private val kermit = OpenSourceLibrary("co.touchlab:kermit", "Kermit", "2.2.0", persistentListOf(apache))
    private val symbols = OpenSourceLibrary("com.google.material:material-symbols", "Material Symbols", null, persistentListOf(apache))
    private val atomicfu = OpenSourceLibrary("org.jetbrains.kotlinx:atomicfu", "atomicfu", "0.28.0", persistentListOf(apache))

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun ライブラリを大文字と小文字を区別せずに名前の順に並べる() = runTest {
        val viewModel = OpenSourceLibraryListViewModel { listOf(symbols, kermit, atomicfu) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(
            OpenSourceLibraryListUiState.Shown(
                persistentListOf(
                    OpenSourceLibraryListItem(atomicfu.id, "atomicfu", "org.jetbrains.kotlinx:atomicfu 0.28.0", "Apache License 2.0"),
                    OpenSourceLibraryListItem(kermit.id, "Kermit", "co.touchlab:kermit 2.2.0", "Apache License 2.0"),
                    OpenSourceLibraryListItem(symbols.id, "Material Symbols", "com.google.material:material-symbols", "Apache License 2.0"),
                ),
            ),
            viewModel.uiState.value,
        )
    }
}

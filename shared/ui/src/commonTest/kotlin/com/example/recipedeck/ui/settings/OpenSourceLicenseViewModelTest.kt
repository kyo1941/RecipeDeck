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
class OpenSourceLicenseViewModelTest {
    private val apache = OpenSourceLicense("Apache License 2.0", "Apache の全文")
    private val kermit = OpenSourceLibrary("co.touchlab:kermit", "Kermit", "2.2.0", persistentListOf(apache))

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
    fun 選んだライブラリのライセンスの全文を出す() = runTest {
        val viewModel = OpenSourceLicenseViewModel(kermit.id) { listOf(kermit) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(OpenSourceLicenseUiState.Shown("Kermit", persistentListOf(apache)), viewModel.uiState.value)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 開いていたライブラリが更新後の版で使われていなければそのことを示す() = runTest {
        val viewModel = OpenSourceLicenseViewModel("com.example:removed") { listOf(kermit) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(OpenSourceLicenseUiState.LibraryNotUsed, viewModel.uiState.value)
    }
}

package com.example.recipedeck.ui

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ShownUiStateTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 閉じるまでは今の状態を渡す() = runTest {
        assertEquals(listOf(Shown("読み込み中", isClosing = false), Shown("編集中", isClosing = false)), shownWhile("読み込み中", "編集中"))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 閉じる間は閉じていることと最後に見せていた状態を渡す() = runTest {
        assertEquals(
            listOf(Shown("編集中", isClosing = false), Shown("保存中", isClosing = false), Shown("保存中", isClosing = true)),
            shownWhile("編集中", "保存中", CLOSED),
        )
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 何も見せないうちに閉じたら閉じた状態を渡す() = runTest {
        assertEquals(listOf(Shown(CLOSED, isClosing = true)), shownWhile(CLOSED))
    }

    private fun TestScope.shownWhile(vararg uiStates: String): List<Shown> {
        val shown = mutableListOf<Shown>()
        val frameClock = BroadcastFrameClock()
        val recomposer = Recomposer(backgroundScope.coroutineContext)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler) + frameClock) { recomposer.runRecomposeAndApplyChanges() }
        var uiState by mutableStateOf(uiStates.first())
        val composition = Composition(NoNodeApplier, recomposer)

        composition.setContent { ShownUiState(uiState, closed = CLOSED) { shown += Shown(it, isClosing = LocalIsClosing.current) } }
        uiStates.drop(1).forEach { next ->
            uiState = next
            Snapshot.sendApplyNotifications()
            testScheduler.runCurrent()
            frameClock.sendFrame(0L)
            testScheduler.runCurrent()
        }
        composition.dispose()
        return shown
    }

    private data class Shown(val uiState: String, val isClosing: Boolean)

    private object NoNodeApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    private companion object {
        const val CLOSED = "閉じた"
    }
}

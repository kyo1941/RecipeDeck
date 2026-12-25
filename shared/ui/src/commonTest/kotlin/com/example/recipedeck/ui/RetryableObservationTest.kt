package com.example.recipedeck.ui

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RetryableObservationTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 再試行しなくても監視を始める() = runTest {
        val source = MutableSharedFlow<String>()
        val results = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { RetryableObservation { source }.results.toList(results) }

        source.emit("1回目")
        source.emit("2回目")

        assertEquals(listOf("1回目", "2回目"), results)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 再試行すると前の監視をやめて監視し直す() = runTest {
        val sources = listOf(MutableSharedFlow<String>(), MutableSharedFlow())
        val remaining = sources.toMutableList()
        val observation = RetryableObservation { remaining.removeFirst() }
        val results = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { observation.results.toList(results) }

        observation.retry()
        sources.first().emit("前の監視")
        sources.last().emit("監視し直した結果")

        assertEquals(listOf("監視し直した結果"), results)
    }
}

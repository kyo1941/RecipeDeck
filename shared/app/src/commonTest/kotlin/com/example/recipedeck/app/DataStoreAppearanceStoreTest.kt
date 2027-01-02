package com.example.recipedeck.app

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import com.example.recipedeck.ui.settings.Appearance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DataStoreAppearanceStoreTest {
    private val directory: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "appearance-${Random.nextLong()}"
    private val file: Path = directory / APPEARANCE_FILE_NAME

    @AfterTest
    fun deleteFiles() = FileSystem.SYSTEM.deleteRecursively(directory)

    @Test
    @TestCase(Situation.NORMAL)
    fun まだ選んでいなければ端末に合わせる() = runTest {
        val appearance = DataStoreAppearanceStore(file.toString()).appearance.first()

        assertEquals(Appearance.FOLLOW_DEVICE, appearance)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 選んだ外観をファイルに残す() = runTest {
        DataStoreAppearanceStore(file.toString()).save(Appearance.DARK)

        assertEquals("\"dark\"", FileSystem.SYSTEM.read(file) { readUtf8() })
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun ファイルに残っている外観を読む() = runTest {
        write("\"light\"")

        val appearance = DataStoreAppearanceStore(file.toString()).appearance.first()

        assertEquals(Appearance.LIGHT, appearance)
    }

    @Test
    @TestCase(Situation.UNEXPECTED_FAILURE)
    fun ファイルが壊れていたら端末に合わせる() = runTest {
        write("\"sepia\"")

        val appearance = DataStoreAppearanceStore(file.toString()).appearance.first()

        assertEquals(Appearance.FOLLOW_DEVICE, appearance)
    }

    private fun write(content: String) {
        FileSystem.SYSTEM.createDirectories(directory)
        FileSystem.SYSTEM.write(file) { writeUtf8(content) }
    }
}

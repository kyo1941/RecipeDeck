package com.example.recipedeck.data

import androidx.room3.RoomDatabase
import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue

class OneShoppingSessionTriggerTest {
    private suspend fun RoomDatabase.write(sql: String): Result<Unit> =
        runCatching { useWriterConnection { it.executeSQL(sql) } }

    private suspend fun RoomDatabase.insertSession(id: String): Result<Unit> =
        write("INSERT INTO shopping_session (id, created_at_epoch_millis) VALUES ('$id', 0)")

    @Test
    @TestCase(Situation.REJECTED)
    fun Sessionがほかにあると別のSessionは入れられない() = runTestWithRecipeDeckDatabase { database ->
        database.insertSession("session-1").getOrThrow()

        val rejection = database.insertSession("session-2").exceptionOrNull()

        assertContains(rejection?.message.orEmpty(), "進行中の Session はすでにある")
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Sessionを消すと新しいSessionを入れられる() = runTestWithRecipeDeckDatabase { database ->
        database.insertSession("session-1").getOrThrow()
        database.write("DELETE FROM shopping_session WHERE id = 'session-1'").getOrThrow()

        assertTrue(database.insertSession("session-2").isSuccess)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun トリガーが消えたデータベースでも開き直すと別のSessionは入れられない() = runTest {
        val builder = recipeDeckFileTestDatabaseBuilder()
        buildRecipeDeckDatabase(builder).use { database ->
            database.insertSession("session-1").getOrThrow()
            database.write("DROP TRIGGER one_shopping_session_before_insert").getOrThrow()
        }

        buildRecipeDeckDatabase(builder).use { database ->
            val rejection = database.insertSession("session-2").exceptionOrNull()

            assertContains(rejection?.message.orEmpty(), "進行中の Session はすでにある")
        }
    }

    private inline fun RoomDatabase.use(block: (RoomDatabase) -> Unit) {
        try {
            block(this)
        } finally {
            close()
        }
    }
}

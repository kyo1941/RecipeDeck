package com.example.recipedeck.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test
import kotlin.test.assertTrue

class OneShoppingSessionTriggerTest {
    private suspend fun RecipeDeckDatabase.write(sql: String): Result<Unit> =
        runCatching { useWriterConnection { it.executeSQL(sql) } }

    private suspend fun RecipeDeckDatabase.insertSession(id: String): Result<Unit> =
        write("INSERT INTO shopping_session (id, created_at_epoch_millis) VALUES ('$id', 0)")

    @Test
    @TestCase(Situation.REJECTED)
    fun Sessionがほかにあると別のSessionは入れられない() = runTestWithRecipeDeckDatabase { database ->
        database.insertSession("session-1").getOrThrow()

        assertTrue(database.insertSession("session-2").isFailure)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun Sessionを消すと新しいSessionを入れられる() = runTestWithRecipeDeckDatabase { database ->
        database.insertSession("session-1").getOrThrow()
        database.write("DELETE FROM shopping_session WHERE id = 'session-1'").getOrThrow()

        assertTrue(database.insertSession("session-2").isSuccess)
    }
}

package com.example.recipedeck.domain

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotBlankStringTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 前後の空白を除いた文字列になる() {
        assertEquals("麻婆豆腐", NotBlankString.of("　麻婆豆腐 \n")?.value)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 空白だけの文字列からは作れない() {
        assertNull(NotBlankString.of(" 　\n"))
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 空の文字列からは作れない() {
        assertNull(NotBlankString.of(""))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 前後の空白だけが違う文字列は同じになる() {
        assertEquals(NotBlankString.of("麻婆豆腐"), NotBlankString.of(" 麻婆豆腐"))
    }

    @Test
    fun 検証用に落とす() {
        kotlin.test.assertTrue(false)
    }
}

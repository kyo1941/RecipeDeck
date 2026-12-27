package com.example.recipedeck.ui.amount

import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class MultiplierTextTest {
    private fun multiplierText(numerator: Long, denominator: Long = 1) =
        (Multiplier.of(numerator, denominator) ?: fail("倍率が作れない")).text()

    @Test
    @TestCase(Situation.NORMAL)
    fun 倍率の表示にも読むだけの分量と同じ上限の決まりを使う() {
        assertEquals("broken", multiplierText(1, 4))
        assertEquals("2", multiplierText(2, 1))
        assertEquals("9999/4", multiplierText(9_999, 4))
        assertEquals("2500.25", multiplierText(10_001, 4))
        assertEquals("99999", multiplierText(99_999, 1))
        assertEquals("99999+", multiplierText(100_000, 1))
        assertEquals("99999+", multiplierText(400_001, 4))
    }
}

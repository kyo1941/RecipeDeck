package com.example.recipedeck.domain.amount

import com.example.recipedeck.testing.Situation
import com.example.recipedeck.testing.TestCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountTest {
    @Test
    @TestCase(Situation.NORMAL)
    fun 入力した数量と入力形式と単位が分量になる() {
        val amount = Amount.ofOrNull(quantityOrFail(1, 2), QuantityNotation.DECIMAL, AmountUnit.PIECE)

        assertEquals(Amount(quantityOrFail(1, 2), QuantityNotation.DECIMAL, AmountUnit.PIECE), amount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 単位を入力しなければ単位なしの分量になる() {
        val amount = Amount.ofOrNull(quantityOrFail(2), QuantityNotation.FRACTION, unit = null)

        assertEquals(Amount(quantityOrFail(2), QuantityNotation.FRACTION, unit = null), amount)
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 単位だけを入力すると分量なしになる() {
        assertNull(Amount.ofOrNull(quantity = null, QuantityNotation.FRACTION, AmountUnit.GRAM))
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 同じ単位の分量は数量を足して1つの分量になる() {
        val sum = listOf(fraction(1, 2), fraction(1, 3), fraction(1, 6)).sumOrNull()

        assertEquals(fraction(1), sum)
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 単位が違う分量は足せない() {
        assertNull(listOf(decimal(1), decimal(1).copy(unit = AmountUnit.GRAM)).sumOrNull())
        assertNull(listOf(decimal(1), decimal(1).copy(unit = null)).sumOrNull())
    }

    @Test
    @TestCase(Situation.REJECTED)
    fun 足した数量があふれる分量は足せない() {
        assertNull(listOf(decimal(Long.MAX_VALUE), decimal(1)).sumOrNull())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分量が1つもなければ足した分量もない() {
        assertNull(emptyList<Amount>().sumOrNull())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 整数を分数に足すと分母によらず分数になる() {
        assertEquals(fraction(3, 2), listOf(decimal(1), fraction(1, 2)).sumOrNull())
        assertEquals(fraction(4, 3), listOf(fraction(1, 3), decimal(1)).sumOrNull())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 分数が混じらなければ整数を足しても小数のまま() {
        assertEquals(decimal(3, 2), listOf(decimal(1), decimal(1, 2)).sumOrNull())
        assertEquals(decimal(3), listOf(decimal(1), decimal(2)).sumOrNull())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 整数になった分数は整数に足しても分数のまま() {
        assertEquals(fraction(3), listOf(fraction(2), decimal(1)).sumOrNull())
    }

    @Test
    @TestCase(Situation.NORMAL)
    fun 整数でない小数が混じれば足す順によらず小数になる() {
        val half = decimal(1, 2)

        assertEquals(decimal(3, 2), listOf(half, half, fraction(1, 2)).sumOrNull())
        assertEquals(decimal(3, 2), listOf(half, fraction(1, 2), half).sumOrNull())
        assertEquals(decimal(3, 2), listOf(fraction(1, 2), half, half).sumOrNull())
    }

    private fun fraction(numerator: Long, denominator: Long = 1) =
        Amount(quantityOrFail(numerator, denominator), QuantityNotation.FRACTION, AmountUnit.PIECE)

    private fun decimal(numerator: Long, denominator: Long = 1) =
        Amount(quantityOrFail(numerator, denominator), QuantityNotation.DECIMAL, AmountUnit.PIECE)
}

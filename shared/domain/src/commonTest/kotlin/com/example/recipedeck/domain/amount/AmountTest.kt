package com.example.recipedeck.domain.amount

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountTest {
    @Test
    fun 入力した数量と入力形式と単位が分量になる() {
        val amount = Amount.ofOrNull(quantityOrFail(1, 2), QuantityNotation.DECIMAL, AmountUnit.PIECE)

        assertEquals(Amount(quantityOrFail(1, 2), QuantityNotation.DECIMAL, AmountUnit.PIECE), amount)
    }

    @Test
    fun 単位を入力しなければ単位なしの分量になる() {
        val amount = Amount.ofOrNull(quantityOrFail(2), QuantityNotation.FRACTION, unit = null)

        assertEquals(Amount(quantityOrFail(2), QuantityNotation.FRACTION, unit = null), amount)
    }

    @Test
    fun 単位だけを入力すると分量なしになる() {
        assertNull(Amount.ofOrNull(quantity = null, QuantityNotation.FRACTION, AmountUnit.GRAM))
    }

    @Test
    fun 倍率を掛けても入力形式と単位は変わらない() {
        val amount = Amount(quantityOrFail(1, 2), QuantityNotation.DECIMAL, AmountUnit.GRAM)

        assertEquals(Amount(quantityOrFail(3, 2), QuantityNotation.DECIMAL, AmountUnit.GRAM), amount.times(multiplierOrFail(3)))
    }

    @Test
    fun 倍率を掛けて桁があふれると分量を作れない() {
        val amount = Amount(quantityOrFail(Long.MAX_VALUE), QuantityNotation.FRACTION, unit = null)

        assertNull(amount.times(multiplierOrFail(2)))
    }
}

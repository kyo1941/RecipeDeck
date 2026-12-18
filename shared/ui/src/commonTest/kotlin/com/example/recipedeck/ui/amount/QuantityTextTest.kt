package com.example.recipedeck.ui.amount

import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

class QuantityTextTest {
    private fun editableText(numerator: Long, denominator: Long, notation: QuantityNotation) =
        (Quantity.of(numerator, denominator) ?: fail("数量が作れない")).editableText(notation)

    @Test
    fun 欄に出す分量は打てる桁に収まる形を小数から順に選びどちらも収まらなければ小数で出す() {
        assertEquals("0.125", editableText(1, 8, QuantityNotation.DECIMAL))
        assertEquals("1/32", editableText(1, 32, QuantityNotation.DECIMAL))
        assertEquals("12000", editableText(12000, 1, QuantityNotation.DECIMAL))
        assertEquals("12345.5", editableText(24691, 2, QuantityNotation.DECIMAL))
    }

    @Test
    fun 分数で入れた分量は分母が1でも分数で出す() {
        assertEquals("2/1", editableText(2, 1, QuantityNotation.FRACTION))
    }
}

package com.example.recipedeck.ui.amount

import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class QuantityTextTest {
    private fun editableText(numerator: Long, denominator: Long, notation: QuantityNotation) =
        (Quantity.of(numerator, denominator) ?: fail("数量が作れない")).editableText(notation)

    private fun displayText(numerator: Long, denominator: Long, notation: QuantityNotation) =
        (Quantity.of(numerator, denominator) ?: fail("数量が作れない")).text(notation)

    private fun multiplierText(numerator: Long, denominator: Long = 1) =
        (Multiplier.of(numerator, denominator) ?: fail("倍率が作れない")).text()

    @Test
    fun 読むだけの表示は整数部が5桁を超えたら99999プラスで出す() {
        assertEquals("99999", displayText(99_999, 1, QuantityNotation.DECIMAL))
        assertEquals("99999", displayText(99_999, 1, QuantityNotation.FRACTION))
        assertEquals("99999+", displayText(100_000, 1, QuantityNotation.DECIMAL))
        assertEquals("99999+", displayText(100_000, 1, QuantityNotation.FRACTION))
        assertEquals("99999.999", displayText(99_999_999, 1_000, QuantityNotation.DECIMAL))
        assertEquals("99999.999…", displayText(999_999_999, 10_000, QuantityNotation.DECIMAL))
        assertEquals("99999+", displayText(100_000_001, 1_000, QuantityNotation.DECIMAL))
        assertEquals("99999+", displayText(Long.MAX_VALUE, 1, QuantityNotation.DECIMAL))
    }

    @Test
    fun 読むだけの小数表示は小数点以下3桁で打ち切り続きがあれば末尾の0を残して三点リーダを付ける() {
        assertEquals("0.5", displayText(1, 2, QuantityNotation.DECIMAL))
        assertEquals("0.125", displayText(1, 8, QuantityNotation.DECIMAL))
        assertEquals("0.062…", displayText(1, 16, QuantityNotation.DECIMAL))
        assertEquals("1.200…", displayText(12_001, 10_000, QuantityNotation.DECIMAL))
        assertEquals("1.000…", displayText(10_001, 10_000, QuantityNotation.DECIMAL))
        assertEquals("0.000…", displayText(1, 10_000, QuantityNotation.DECIMAL))
    }

    @Test
    fun 読むだけの表示は割り切れない小数や分数を4桁以内なら分数で出し超えたら10進で丸める() {
        assertEquals("4/3", displayText(4, 3, QuantityNotation.DECIMAL))
        assertEquals("9999/9998", displayText(9_999, 9_998, QuantityNotation.FRACTION))
        assertEquals("9999/9997", displayText(9_999, 9_997, QuantityNotation.DECIMAL))
        assertEquals("3333.333…", displayText(10_000, 3, QuantityNotation.DECIMAL))
        assertEquals("3333.333…", displayText(10_000, 3, QuantityNotation.FRACTION))
        assertEquals("0.000…", displayText(1, 10_000, QuantityNotation.FRACTION))
        assertEquals("1.000…", displayText(10_000, 9_999, QuantityNotation.FRACTION))
        assertEquals("10000", displayText(10_000, 1, QuantityNotation.FRACTION))
        assertEquals("0.333…", displayText(Long.MAX_VALUE / 3, Long.MAX_VALUE, QuantityNotation.FRACTION))
    }

    @Test
    fun 倍率の表示にも読むだけの分量と同じ上限の決まりを使う() {
        assertEquals("1/4", multiplierText(1, 4))
        assertEquals("2", multiplierText(2, 1))
        assertEquals("9999/4", multiplierText(9_999, 4))
        assertEquals("2500.25", multiplierText(10_001, 4))
        assertEquals("99999", multiplierText(99_999, 1))
        assertEquals("99999+", multiplierText(100_000, 1))
        assertEquals("99999+", multiplierText(400_001, 4))
    }

    @Test
    fun 欄に出す分量は読むだけの表示の丸めを受けず正確な文字を出す() {
        assertEquals("100000", editableText(100_000, 1, QuantityNotation.DECIMAL))
        assertEquals("1/10000", editableText(1, 10_000, QuantityNotation.FRACTION))
        assertEquals("1/16", editableText(1, 16, QuantityNotation.DECIMAL))
    }

    @Test
    fun 欄に出す分量は打てる桁に収まる形を小数から順に選びどちらも収まらなければ小数で出す() {
        assertEquals("0.125", editableText(1, 8, QuantityNotation.DECIMAL))
        assertEquals("1/32", editableText(1, 32, QuantityNotation.DECIMAL))
        assertEquals("12000", editableText(12000, 1, QuantityNotation.DECIMAL))
        assertEquals("12345.5", editableText(24691, 2, QuantityNotation.DECIMAL))
    }

    @Test
    fun 分数で入れた分量は分母が1なら整数で出しそれ以外は分数で出す() {
        assertEquals("2", editableText(2, 1, QuantityNotation.FRACTION))
        assertEquals("12000", editableText(12000, 1, QuantityNotation.FRACTION))
        assertEquals("3/2", editableText(3, 2, QuantityNotation.FRACTION))
    }

    @Test
    fun 末尾がスラッシュの正の整数は整数を打ったときと同じ数量と入力形式で読む() {
        for ((typed, integer) in listOf("120/" to "120", "1/" to "1", "012/" to "12", "9999/" to "9999")) {
            assertEquals(Quantity.of(integer.toLong()), quantityOrNull(typed), typed)
            assertEquals(notationOf(integer), notationOf(typed), typed)
        }
    }

    @Test
    fun 分母まで打った分数は分数のまま読む() {
        assertEquals(Quantity.of(1, 3), quantityOrNull("1/3"))
        assertEquals(QuantityNotation.FRACTION, notationOf("1/3"))
        assertEquals(Quantity.of(120), quantityOrNull("120/1"))
        assertEquals(QuantityNotation.FRACTION, notationOf("120/1"))
    }

    @Test
    fun 値が決まらない形とゼロと打てない形は数量なしとして読む() {
        for (typed in listOf("", ".", "/", "0/", "0000/", "/120", "120/0", "0/3", "1.5/", "1//", "12345/")) {
            assertNull(quantityOrNull(typed), typed)
        }
    }

    @Test
    fun 最初の小数の桁まで読めるが整数と分母は通常の桁に従う() {
        val initial = "22.00025"
        assertTrue(isAcceptableQuantityText("22.99999", initial))
        assertFalse(isAcceptableQuantityText("22.000251", initial))
        assertTrue(isAcceptableQuantityText("9999.12345", initial))
        assertFalse(isAcceptableQuantityText("10000.00025", initial))
        assertFalse(isAcceptableQuantityText("22/10000", initial))
        assertEquals(Quantity.of(110001, 5000), quantityOrNull("22.0002", initial))
    }

    @Test
    fun 最初の分数の桁まで読めるが分母と小数部の桁は連動しない() {
        val initial = "19997/99970002"
        assertTrue(isAcceptableQuantityText("99999/99999999", initial))
        assertFalse(isAcceptableQuantityText("99999/100000000", initial))
        assertFalse(isAcceptableQuantityText("100000/99999999", initial))
        assertTrue(isAcceptableQuantityText("99999.999", initial))
        assertFalse(isAcceptableQuantityText("99999.9999", initial))
        assertEquals(Quantity.of(19996, 99970002), quantityOrNull("19996/99970002", initial))
    }

    @Test
    fun 桁数の上限に収まっていても数量として表せない入力は拒否する() {
        val maxIntText = Long.MAX_VALUE.toString()
        assertTrue(isAcceptableQuantityText(maxIntText, maxIntText))
        assertEquals(Quantity.of(Long.MAX_VALUE), quantityOrNull(maxIntText, maxIntText))
        assertFalse(isAcceptableQuantityText("9223372036854775808", maxIntText))
        assertNull(quantityOrNull("9223372036854775808", maxIntText))
        assertFalse(isAcceptableQuantityText("9999999999999999999/", maxIntText))
        assertFalse(isAcceptableQuantityText("9999999999999999999/0", maxIntText))
        assertFalse(isAcceptableQuantityText("1/9999999999999999999", "1/$maxIntText"))
        assertFalse(isAcceptableQuantityText("/9999999999999999999", "1/$maxIntText"))
        assertFalse(isAcceptableQuantityText("$maxIntText.5", maxIntText))
        assertFalse(isAcceptableQuantityText("0.0000000000000000001", "0.0000000000000000001"))
        assertFalse(isAcceptableQuantityText("+1"))
        assertFalse(isAcceptableQuantityText("-1"))

        assertTrue(isAcceptableQuantityText(".000"))
        assertNull(quantityOrNull(".000"))
        assertTrue(isAcceptableQuantityText("120000/", "120000"))
        assertEquals(Quantity.of(120000), quantityOrNull("120000/", "120000"))
        assertEquals(QuantityNotation.DECIMAL, notationOf("120000/"))
        assertTrue(isAcceptableQuantityText("/120000", "1/120000"))
        assertNull(quantityOrNull("/120000", "1/120000"))
        assertTrue(isAcceptableQuantityText("120000/0", "120000"))
        assertNull(quantityOrNull("120000/0", "120000"))
    }
}

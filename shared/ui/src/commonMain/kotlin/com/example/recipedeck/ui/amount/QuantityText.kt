package com.example.recipedeck.ui.amount

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation

internal fun Quantity.text(notation: QuantityNotation): String =
    formatDisplayRational(numerator, denominator, notation)

internal fun Quantity.editableText(notation: QuantityNotation): String {
    val text = exactText(notation)
    return listOf(text, fractionText()).find(::isAcceptableQuantityText) ?: text
}

internal fun formatDisplayRational(numerator: Long, denominator: Long, notation: QuantityNotation): String {
    if (denominator == 1L) return formatDisplayInteger(numerator)
    return when (notation) {
        QuantityNotation.FRACTION ->
            if (isWithinFractionDisplayDigits(numerator, denominator)) "$numerator/$denominator" else formatDisplayDecimal(numerator, denominator)
        QuantityNotation.DECIMAL -> when {
            isTerminatingDecimal(denominator) -> formatDisplayDecimal(numerator, denominator)
            isWithinFractionDisplayDigits(numerator, denominator) -> "$numerator/$denominator"
            else -> formatDisplayDecimal(numerator, denominator)
        }
    }
}

internal fun Amount?.editableQuantityText(): String =
    this?.let { it.quantity.editableText(it.notation) }.orEmpty()

private const val QUANTITY_CHARACTERS = "0123456789./"

internal fun isAcceptableQuantityText(text: String, initialText: String = ""): Boolean =
    readQuantity(text, initialText) != QuantityReading.Invalid

internal fun TextFieldValue.withQuantityInput(next: TextFieldValue, initialText: String = ""): TextFieldValue {
    val accepted = next.text.filter { it in QUANTITY_CHARACTERS }
    return when {
        !isAcceptableQuantityText(accepted, initialText) -> this
        accepted == next.text -> next
        else -> TextFieldValue(accepted, TextRange(accepted.length))
    }
}

internal fun TextFieldValue.withFractionSlashInserted(initialText: String = ""): TextFieldValue {
    val inserted = text.replaceRange(selection.min, selection.max, "/")
    return if (isAcceptableQuantityText(inserted, initialText)) TextFieldValue(inserted, TextRange(selection.min + 1)) else this
}

internal fun notationOf(text: String): QuantityNotation =
    if ('/' in text.withoutUnusedFractionSlash()) QuantityNotation.FRACTION else QuantityNotation.DECIMAL

internal fun quantityOrNull(text: String, initialText: String = ""): Quantity? =
    (readQuantity(text, initialText) as? QuantityReading.Specified)?.quantity

private val decimalQuantityText = Regex("""[0-9]*(\.[0-9]*)?""")
private val fractionQuantityText = Regex("""[0-9]*/[0-9]*""")

private sealed interface QuantityParts {
    data class Decimal(val integer: String, val fraction: String) : QuantityParts
    data class Fraction(val numerator: String, val denominator: String) : QuantityParts
}

private data class QuantityDigitLimits(
    val integerOrNumerator: Int,
    val fraction: Int,
    val denominator: Int,
) {
    fun accepts(parts: QuantityParts): Boolean = when (parts) {
        is QuantityParts.Decimal ->
            parts.integer.length <= integerOrNumerator && parts.fraction.length <= fraction
        is QuantityParts.Fraction ->
            parts.numerator.length <= integerOrNumerator && parts.denominator.length <= denominator
    }

    companion object {
        private const val DEFAULT_INTEGER_OR_NUMERATOR = 4
        private const val DEFAULT_FRACTION = 3
        private const val DEFAULT_DENOMINATOR = 4

        fun from(initialText: String): QuantityDigitLimits = when (val initial = parseQuantityParts(initialText)) {
            is QuantityParts.Decimal -> QuantityDigitLimits(
                integerOrNumerator = maxOf(DEFAULT_INTEGER_OR_NUMERATOR, initial.integer.length),
                fraction = maxOf(DEFAULT_FRACTION, initial.fraction.length),
                denominator = DEFAULT_DENOMINATOR,
            )
            is QuantityParts.Fraction -> QuantityDigitLimits(
                integerOrNumerator = maxOf(DEFAULT_INTEGER_OR_NUMERATOR, initial.numerator.length),
                fraction = DEFAULT_FRACTION,
                denominator = maxOf(DEFAULT_DENOMINATOR, initial.denominator.length),
            )
            null -> QuantityDigitLimits(DEFAULT_INTEGER_OR_NUMERATOR, DEFAULT_FRACTION, DEFAULT_DENOMINATOR)
        }
    }
}

private sealed interface QuantityReading {
    data object Invalid : QuantityReading
    data object Unspecified : QuantityReading
    data class Specified(val quantity: Quantity) : QuantityReading
}

private fun parseQuantityParts(text: String): QuantityParts? = when {
    decimalQuantityText.matches(text) -> QuantityParts.Decimal(
        integer = text.substringBefore('.'),
        fraction = text.substringAfter('.', missingDelimiterValue = ""),
    )
    fractionQuantityText.matches(text) -> QuantityParts.Fraction(
        numerator = text.substringBefore('/'),
        denominator = text.substringAfter('/'),
    )
    else -> null
}

private fun readQuantity(text: String, initialText: String): QuantityReading {
    val parts = parseQuantityParts(text) ?: return QuantityReading.Invalid
    if (!QuantityDigitLimits.from(initialText).accepts(parts)) return QuantityReading.Invalid
    return when (parts) {
        is QuantityParts.Decimal -> readDecimal(parts.integer, parts.fraction)
        is QuantityParts.Fraction -> readFraction(parts.numerator, parts.denominator)
    }
}

private fun readDecimal(integer: String, fraction: String): QuantityReading {
    val significantFraction = fraction.trimEnd('0')
    val digits = integer + significantFraction
    if (digits.isEmpty()) return QuantityReading.Unspecified
    val numerator = digits.toLongOrNull() ?: return QuantityReading.Invalid
    val denominator = powerOfTenOrNull(significantFraction.length) ?: return QuantityReading.Invalid
    return readingOf(numerator, denominator)
}

private fun readFraction(numeratorText: String, denominatorText: String): QuantityReading {
    if (denominatorText.isEmpty()) return readDecimal(integer = numeratorText, fraction = "")
    val denominator = denominatorText.toLongOrNull() ?: return QuantityReading.Invalid
    if (numeratorText.isEmpty()) return QuantityReading.Unspecified
    val numerator = numeratorText.toLongOrNull() ?: return QuantityReading.Invalid
    return readingOf(numerator, denominator)
}

private fun readingOf(numerator: Long, denominator: Long): QuantityReading =
    Quantity.of(numerator, denominator)?.let(QuantityReading::Specified) ?: QuantityReading.Unspecified

private fun powerOfTenOrNull(exponent: Int): Long? {
    var result = 1L
    repeat(exponent) {
        if (result > Long.MAX_VALUE / 10) return null
        result *= 10
    }
    return result
}

private const val MAX_DISPLAY_INTEGER = 99_999L
private const val MAX_DISPLAY_FRACTION_PART = 9_999L
private const val DISPLAY_DECIMAL_PLACES = 3

private fun Quantity.exactText(notation: QuantityNotation): String = when (notation) {
    QuantityNotation.FRACTION -> fractionText()
    QuantityNotation.DECIMAL -> decimalTextOrNull() ?: fractionText()
}

private fun formatDisplayInteger(value: Long): String =
    if (value > MAX_DISPLAY_INTEGER) "${MAX_DISPLAY_INTEGER}+" else "$value"

private fun isWithinFractionDisplayDigits(numerator: Long, denominator: Long): Boolean =
    numerator <= MAX_DISPLAY_FRACTION_PART && denominator <= MAX_DISPLAY_FRACTION_PART

private fun isTerminatingDecimal(denominator: Long): Boolean {
    var d = denominator
    while (d % 2L == 0L) d /= 2L
    while (d % 5L == 0L) d /= 5L
    return d == 1L
}

private fun formatDisplayDecimal(numerator: Long, denominator: Long): String {
    val integerPart = numerator / denominator
    if (integerPart > MAX_DISPLAY_INTEGER) return "${MAX_DISPLAY_INTEGER}+"
    var remainder = numerator % denominator
    if (remainder == 0L) return "$integerPart"

    val digits = StringBuilder(DISPLAY_DECIMAL_PLACES)
    repeat(DISPLAY_DECIMAL_PLACES) {
        val (digit, nextRemainder) = nextDecimalDigit(remainder, denominator)
        digits.append(digit)
        remainder = nextRemainder
    }
    return if (remainder != 0L) {
        "$integerPart.$digits…"
    } else {
        "$integerPart.${digits.toString().trimEnd('0')}"
    }
}

// remainder * 10 は分母が大きいときに Long をあふれるため、10 回の加算と減算で商と余りを求める。
private fun nextDecimalDigit(remainder: Long, denominator: Long): Pair<Int, Long> {
    var digit = 0
    var acc = 0L
    repeat(10) {
        val room = denominator - remainder
        if (acc >= room) {
            acc -= room
            digit++
        } else {
            acc += remainder
        }
    }
    return digit to acc
}

private fun String.withoutUnusedFractionSlash(): String = removeSuffix("/")

private fun Quantity.fractionText(): String = if (denominator == 1L) "$numerator" else "$numerator/$denominator"

private fun Quantity.decimalTextOrNull(): String? {
    var scale = 1L
    var digits = 0
    while (scale % denominator != 0L) {
        if (scale > Long.MAX_VALUE / 10) return null
        scale *= 10
        digits++
    }
    val multiplier = scale / denominator
    if (numerator > Long.MAX_VALUE / multiplier) return null
    val scaled = numerator * multiplier
    if (digits == 0) return "$scaled"
    val integerPart = scaled / scale
    val fractionPart = (scaled % scale).toString().padStart(digits, '0').trimEnd('0')
    return "$integerPart.$fractionPart"
}

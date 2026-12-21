package com.example.recipedeck.ui.amount

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation

internal fun Quantity.text(notation: QuantityNotation): String = when (notation) {
    QuantityNotation.FRACTION -> fractionText()
    QuantityNotation.DECIMAL -> decimalTextOrNull() ?: fractionText()
}

/**
 * 分数で入力した数量は、分母が 1 でも「2/1」のまま返す。
 * 「2」にすると入力文字から入力形式を決め直したときに小数になり、触っていない材料の入力形式が保存で変わるため。
 */
internal fun Quantity.editableText(notation: QuantityNotation): String = when (notation) {
    QuantityNotation.FRACTION -> "$numerator/$denominator"
    QuantityNotation.DECIMAL -> {
        val decimal = text(notation)
        listOf(decimal, "$numerator/$denominator").find(::isAcceptableQuantityText) ?: decimal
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

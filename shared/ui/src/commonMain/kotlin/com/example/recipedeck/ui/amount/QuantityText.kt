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

private val quantityText = Regex("""[0-9]{0,19}(\.[0-9]{0,18})?|[0-9]{0,19}/[0-9]{0,19}""")

private fun quantityDigitsFit(text: String, initialText: String): Boolean =
    text.substringBefore('.').substringBefore('/').length <= maxOf(4, initialText.substringBefore('.').substringBefore('/').length) &&
        text.substringAfter('.', "").length <= maxOf(3, initialText.substringAfter('.', "").length) &&
        text.substringAfter('/', "").length <= maxOf(4, initialText.substringAfter('/', "").length)

private sealed interface QuantityReading {
    data object Invalid : QuantityReading
    data object Unspecified : QuantityReading
    data class Specified(val quantity: Quantity) : QuantityReading
}

private fun readQuantity(text: String, initialText: String): QuantityReading {
    if (!quantityText.matches(text) || !quantityDigitsFit(text, initialText)) return QuantityReading.Invalid
    val confirmed = text.withoutUnusedFractionSlash()
    if ('/' in confirmed) {
        val numerator = confirmed.substringBefore('/').ifEmpty { "0" }.toLongOrNull() ?: return QuantityReading.Invalid
        val denominator = confirmed.substringAfter('/').ifEmpty { "0" }.toLongOrNull() ?: return QuantityReading.Invalid
        return readQuantity(numerator, denominator)
    }
    val integerPart = confirmed.substringBefore('.')
    val fractionPart = confirmed.substringAfter('.', missingDelimiterValue = "").trimEnd('0')
    val numerator = (integerPart + fractionPart).ifEmpty { "0" }.toLongOrNull() ?: return QuantityReading.Invalid
    var denominator = 1L
    repeat(fractionPart.length) { denominator *= 10 }
    return readQuantity(numerator, denominator)
}

private fun readQuantity(numerator: Long, denominator: Long): QuantityReading =
    Quantity.of(numerator, denominator)?.let(QuantityReading::Specified) ?: QuantityReading.Unspecified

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

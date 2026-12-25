package com.example.recipedeck.domain.amount

data class Amount(
    val quantity: Quantity,
    val notation: QuantityNotation,
    val unit: AmountUnit?,
) {
    companion object {
        fun ofOrNull(quantity: Quantity?, notation: QuantityNotation, unit: AmountUnit?): Amount? =
            quantity?.let { Amount(it, notation, unit) }
    }
}

fun List<Amount>.sumOrNull(): Amount? {
    val first = firstOrNull() ?: return null
    if (any { it.unit != first.unit }) return null
    val quantity = drop(1).fold(first.quantity) { sum, amount -> sum.plus(amount.quantity) ?: return null }
    return Amount(quantity, summedNotation(), first.unit)
}

private fun List<Amount>.summedNotation(): QuantityNotation {
    val includesFraction = any { it.notation == QuantityNotation.FRACTION }
    val includesNonWholeDecimal = any { it.notation == QuantityNotation.DECIMAL && !it.quantity.isWholeNumber }
    return if (includesFraction && !includesNonWholeDecimal) QuantityNotation.FRACTION else QuantityNotation.DECIMAL
}

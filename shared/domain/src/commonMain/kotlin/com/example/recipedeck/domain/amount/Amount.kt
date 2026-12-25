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

private fun List<Amount>.summedNotation(): QuantityNotation =
    if (all { it.notation == QuantityNotation.FRACTION }) QuantityNotation.FRACTION else QuantityNotation.DECIMAL

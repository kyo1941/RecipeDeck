package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

@ConsistentCopyVisibility
data class CombinedAmount private constructor(
    val amounts: ImmutableList<Amount>,
    val hasUnspecifiedAmount: Boolean,
) {
    companion object {
        fun of(sourcesToBuy: List<ShoppingListItemSource>): CombinedAmount {
            val amounts = sourcesToBuy.map { it.amount }
            val combined = mutableListOf<Amount>()
            amounts.filterNotNull().forEach { amount ->
                val merged = combined.withIndex().firstNotNullOfOrNull { (index, sum) ->
                    if (sum.unit != amount.unit) return@firstNotNullOfOrNull null
                    sum.quantity.plus(amount.quantity)?.let { index to Amount(it, combinedNotation(sum.notation, amount.notation), sum.unit) }
                }
                if (merged == null) combined += amount else combined[merged.first] = merged.second
            }
            return CombinedAmount(combined.toImmutableList(), hasUnspecifiedAmount = amounts.any { it == null })
        }
    }
}

private val ShoppingListItemSource.amount: Amount?
    get() = when (this) {
        is ShoppingListItemSource.FromRecipe -> amount
        is ShoppingListItemSource.Manual -> amount
    }

private fun combinedNotation(first: QuantityNotation, second: QuantityNotation): QuantityNotation =
    if (first == QuantityNotation.FRACTION && second == QuantityNotation.FRACTION) QuantityNotation.FRACTION else QuantityNotation.DECIMAL

package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.sumOrNull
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
            val addableAmountGroups = mutableListOf<List<Amount>>()
            amounts.filterNotNull().forEach { amount ->
                val index = addableAmountGroups.indexOfFirst { (it + amount).sumOrNull() != null }
                if (index == -1) addableAmountGroups += listOf(amount) else addableAmountGroups[index] += amount
            }
            val combined = addableAmountGroups.mapNotNull { it.sumOrNull() }
            return CombinedAmount(combined.toImmutableList(), hasUnspecifiedAmount = amounts.any { it == null })
        }
    }
}

private val ShoppingListItemSource.amount: Amount?
    get() = when (this) {
        is ShoppingListItemSource.FromRecipe -> amount
        is ShoppingListItemSource.Manual -> amount
    }

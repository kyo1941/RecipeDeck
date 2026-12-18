package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.usecase.shopping.RecipeAdditionInput
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

data class RecipeCartContents(val entries: ImmutableList<RecipeCartEntry> = persistentListOf()) {
    val isEmpty: Boolean get() = entries.isEmpty()

    fun placed(entry: RecipeCartEntry): RecipeCartContents? {
        val existing = entries.find { it.recipeId == entry.recipeId } ?: return RecipeCartContents((entries + entry).toImmutableList())
        val merged = existing.mergedWith(entry) ?: return null
        return replaced(merged)
    }

    fun replaced(entry: RecipeCartEntry): RecipeCartContents =
        RecipeCartContents(entries.map { if (it.recipeId == entry.recipeId) entry else it }.toImmutableList())

    fun removalOf(recipeId: RecipeId): RemovedRecipeCartEntry? {
        val index = entries.indexOfFirst { it.recipeId == recipeId }
        return entries.getOrNull(index)?.let { RemovedRecipeCartEntry(it, index) }
    }

    fun removed(removal: RemovedRecipeCartEntry): RecipeCartContents =
        RecipeCartContents(entries.filterNot { it.recipeId == removal.entry.recipeId }.toImmutableList())

    fun restored(removal: RemovedRecipeCartEntry): RecipeCartContents {
        val placedAgain = entries.find { it.recipeId == removal.entry.recipeId }
        val entry = if (placedAgain == null) removal.entry else removal.entry.mergedWith(placedAgain) ?: return this
        val restored = entries.filterNot { it.recipeId == entry.recipeId }.toMutableList().apply { add(removal.index, entry) }
        return RecipeCartContents(restored.toImmutableList())
    }

    fun toShoppingListAdditionInputs(): List<RecipeAdditionInput> =
        entries.map { RecipeAdditionInput(it.recipeId, it.appliedMultiplier, it.form.toInputs()) }
}

data class RecipeCartEntry(val recipeId: RecipeId, val appliedMultiplier: Multiplier, val form: SessionRecipeForm) {
    val ingredientsToBuy: ImmutableList<RecipeCartIngredient>
        get() {
            val fromRecipe = form.recipeIngredients
                .filterNot { it.isExcluded }
                .map { RecipeCartIngredient(it.ingredient.name, it.toInput().ingredient.amount) }
            val extra = form.extraIngredients.rows.mapNotNull { row ->
                row.ingredient.name.trim().takeIf { it.isNotEmpty() }?.let { RecipeCartIngredient(it, row.ingredient.toInput().amount) }
            }
            return (fromRecipe + extra).toImmutableList()
        }

    fun mergedWith(other: RecipeCartEntry): RecipeCartEntry? {
        val multiplier = appliedMultiplier.plus(other.appliedMultiplier) ?: return null
        return copy(appliedMultiplier = multiplier, form = form.mergedWith(other.form))
    }
}

data class RecipeCartIngredient(val name: String, val amount: Amount?)

data class RemovedRecipeCartEntry(val entry: RecipeCartEntry, val index: Int)

private fun SessionRecipeForm.mergedWith(other: SessionRecipeForm): SessionRecipeForm = copy(
    recipeIngredients = other.recipeIngredients.fold(recipeIngredients.toList()) { rows, row -> rows.withMerged(row) }.toImmutableList(),
    extraIngredients = extraIngredients.appended(other.extraIngredients),
)

private fun List<RecipeIngredientForm>.withMerged(other: RecipeIngredientForm): List<RecipeIngredientForm> {
    val samePositionFirst = sortedByDescending { it.key == other.key }
    val merged = samePositionFirst.firstNotNullOfOrNull { it.mergedWith(other) }
        ?: return this + other.withKey((maxOfOrNull { it.key } ?: -1) + 1)
    return map { if (it.key == merged.key) merged else it }
}

private fun RecipeIngredientForm.mergedWith(other: RecipeIngredientForm): RecipeIngredientForm? {
    if (ingredient.name != other.ingredient.name || ingredient.selectedItemId != other.ingredient.selectedItemId) return null
    if (isExcluded != other.isExcluded) return if (isExcluded) other.withKey(key) else this
    val amount = toInput().ingredient.amount
    val otherAmount = other.toInput().ingredient.amount
    return when {
        amount == null && otherAmount == null -> this
        amount == null || otherAmount == null -> null
        else -> amount.plus(otherAmount)?.let(::filledWith)
    }
}

private fun Amount.plus(other: Amount): Amount? {
    if (unit != other.unit) return null
    val quantity = quantity.plus(other.quantity) ?: return null
    val notation = if (notation == QuantityNotation.FRACTION && other.notation == QuantityNotation.FRACTION) {
        QuantityNotation.FRACTION
    } else {
        QuantityNotation.DECIMAL
    }
    return Amount(quantity, notation, unit)
}

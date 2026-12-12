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
        val restored = entries.toMutableList().apply { add(removal.index.coerceAtMost(size), removal.entry) }
        return RecipeCartContents(restored.toImmutableList())
    }

    fun toAdditionInputs(): List<RecipeAdditionInput> =
        entries.map { RecipeAdditionInput(it.recipeId, it.appliedMultiplier, it.form.toInputs()) }
}

/** `form` の欄は、倍率を掛けた後の分量。`appliedMultiplier` は、その分量に掛け終えた倍率（入れた倍率の合計）で、追加するときに記録する。 */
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

private fun SessionRecipeForm.mergedWith(other: SessionRecipeForm): SessionRecipeForm {
    val otherRowsByKey = other.recipeIngredients.associateBy { it.key }
    val mergedRows = recipeIngredients.map { row -> row to otherRowsByKey[row.key]?.let { row.mergedWith(it) } }
    val consumedKeys = mergedRows.filter { (_, merged) -> merged != null }.map { (row, _) -> row.key }.toSet()
    val firstFreeKey = (recipeIngredients + other.recipeIngredients).maxOfOrNull { it.key + 1 } ?: 0
    val unmergedRows = other.recipeIngredients
        .filterNot { it.key in consumedKeys }
        .mapIndexed { index, row -> row.withKey(firstFreeKey + index) }
    return copy(
        recipeIngredients = (mergedRows.map { (row, merged) -> merged ?: row } + unmergedRows).toImmutableList(),
        extraIngredients = extraIngredients.appended(other.extraIngredients),
    )
}

private fun RecipeIngredientForm.mergedWith(other: RecipeIngredientForm): RecipeIngredientForm? {
    if (ingredient.name != other.ingredient.name || ingredient.selectedItemId != other.ingredient.selectedItemId) return null
    if (isExcluded != other.isExcluded) return if (isExcluded) other.withKey(key) else this
    val amount = toInput().ingredient.amount
    val otherAmount = other.toInput().ingredient.amount
    if (amount == null || otherAmount == null) return if (amount == null && otherAmount == null) this else null
    if (amount.unit != otherAmount.unit) return null
    val quantity = amount.quantity.plus(otherAmount.quantity) ?: return null
    val notation = if (amount.notation == QuantityNotation.FRACTION && otherAmount.notation == QuantityNotation.FRACTION) {
        QuantityNotation.FRACTION
    } else {
        QuantityNotation.DECIMAL
    }
    return filledWith(Amount(quantity, notation, amount.unit))
}

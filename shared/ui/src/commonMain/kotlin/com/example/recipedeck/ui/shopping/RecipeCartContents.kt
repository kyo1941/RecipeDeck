package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.usecase.ingredient.IngredientInput
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.shopping.RecipeAdditionInput
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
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
        entries.map { it.toShoppingListAdditionInput() }
}

data class RecipeCartEntry(
    val recipeId: RecipeId,
    val recipeName: NotBlankString,
    val appliedMultiplier: Multiplier,
    val recipeIngredients: ImmutableList<RecipeIngredient>,
    val extraIngredients: ImmutableList<ExtraIngredient> = persistentListOf(),
) {
    data class RecipeIngredient(
        val item: Item,
        val amount: Amount?,
        val isExcluded: Boolean,
    ) {
        fun toInput(): SessionIngredientInput =
            SessionIngredientInput(ingredientInputOf(ItemInput.Selected(item.id), amount), isExcluded)
    }

    data class ExtraIngredient(
        val item: ExtraItem,
        val amount: Amount?,
    ) {
        val displayName: NotBlankString
            get() = when (item) {
                is ExtraItem.Selected -> item.item.displayName
                is ExtraItem.Typed -> item.displayName
            }

        fun toInput(): SessionIngredientInput {
            val itemInput = when (item) {
                is ExtraItem.Selected -> ItemInput.Selected(item.item.id)
                is ExtraItem.Typed -> ItemInput.Typed(item.displayName.value)
            }
            return SessionIngredientInput(ingredientInputOf(itemInput, amount), isExcluded = false)
        }
    }

    sealed interface ExtraItem {
        data class Selected(val item: Item) : ExtraItem
        data class Typed(val displayName: NotBlankString) : ExtraItem
    }

    val ingredientsToBuy: ImmutableList<RecipeCartIngredient>
        get() {
            val fromRecipe = recipeIngredients
                .filterNot { it.isExcluded }
                .map { RecipeCartIngredient(it.item.displayName.value, it.amount) }
            val extra = extraIngredients
                .map { RecipeCartIngredient(it.displayName.value, it.amount) }
            return (fromRecipe + extra).toImmutableList()
        }

    fun mergedWith(other: RecipeCartEntry): RecipeCartEntry? {
        val multiplier = appliedMultiplier.plus(other.appliedMultiplier) ?: return null
        val mergedIngredients = other.recipeIngredients.withIndex().fold(recipeIngredients.toList()) { rows, (index, row) ->
            rows.withMerged(row, preferredIndex = index)
        }.toImmutableList()
        return copy(
            appliedMultiplier = multiplier,
            recipeIngredients = mergedIngredients,
            extraIngredients = (extraIngredients + other.extraIngredients).toImmutableList(),
        )
    }

    fun toShoppingListAdditionInput(): RecipeAdditionInput = RecipeAdditionInput(
        recipeId = recipeId,
        multiplier = appliedMultiplier,
        ingredients = recipeIngredients.map { it.toInput() } + extraIngredients.map { it.toInput() },
    )

    companion object {
        fun of(found: ObserveRecipeResult.Found, multiplierToApply: Multiplier): RecipeCartEntry? {
            val ingredients = found.ingredients.map { ingredient ->
                val amount = ingredient.amount?.let { it.times(multiplierToApply) ?: return null }
                RecipeIngredient(ingredient.item, amount, isExcluded = false)
            }.toImmutableList()
            return RecipeCartEntry(
                recipeId = found.recipe.id,
                recipeName = found.recipe.name,
                appliedMultiplier = multiplierToApply,
                recipeIngredients = ingredients,
            )
        }
    }
}

data class RecipeCartIngredient(val name: String, val amount: Amount?)

data class RemovedRecipeCartEntry(val entry: RecipeCartEntry, val index: Int)

internal fun Amount.times(multiplier: Multiplier): Amount? =
    quantity.times(multiplier)?.let { copy(quantity = it) }

internal fun ingredientInputOf(item: ItemInput, amount: Amount?) = IngredientInput(
    item = item,
    quantity = amount?.quantity,
    notation = amount?.notation ?: QuantityNotation.DECIMAL,
    unit = amount?.unit,
)

private fun List<RecipeCartEntry.RecipeIngredient>.withMerged(
    other: RecipeCartEntry.RecipeIngredient,
    preferredIndex: Int,
): List<RecipeCartEntry.RecipeIngredient> {
    val candidateIndices = listOfNotNull(preferredIndex.takeIf { it in indices }) + indices.filterNot { it == preferredIndex }
    for (index in candidateIndices) {
        val merged = this[index].mergedWith(other)
        if (merged != null) return toMutableList().apply { set(index, merged) }
    }
    return this + other
}

private fun RecipeCartEntry.RecipeIngredient.mergedWith(
    other: RecipeCartEntry.RecipeIngredient,
): RecipeCartEntry.RecipeIngredient? {
    if (item != other.item) return null
    if (isExcluded != other.isExcluded) return if (isExcluded) other else this
    return when {
        amount == null && other.amount == null -> this
        amount == null || other.amount == null -> null
        else -> amount.plus(other.amount)?.let { copy(amount = it) }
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

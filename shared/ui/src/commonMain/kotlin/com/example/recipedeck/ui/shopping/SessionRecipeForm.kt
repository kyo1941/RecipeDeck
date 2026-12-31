package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.amount.AmountForm
import com.example.recipedeck.ui.recipe.IngredientForm
import com.example.recipedeck.ui.recipe.IngredientListForm
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap

data class SessionRecipeForm(
    val recipeName: NotBlankString,
    val recipeIngredients: ImmutableList<RecipeIngredientForm>,
    val extraIngredients: IngredientListForm,
) {
    fun withRecipeIngredientChanged(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm): SessionRecipeForm =
        copy(recipeIngredients = recipeIngredients.map { if (it.key == key) transform(it) else it }.toImmutableList())

    fun withExtraIngredientChanged(key: Long, transform: (IngredientForm) -> IngredientForm): SessionRecipeForm =
        copy(extraIngredients = extraIngredients.updated(key, transform))

    fun withExtraIngredientAdded(): SessionRecipeForm = copy(extraIngredients = extraIngredients.added())

    fun withExtraIngredientRemoved(key: Long): SessionRecipeForm = copy(extraIngredients = extraIngredients.removed(key))

    fun recipeAmountsChangedBy(multiplierToApply: Multiplier): ImmutableMap<Long, Amount?> {
        if (multiplierToApply.numerator == multiplierToApply.denominator) return persistentMapOf()
        return recipeAmountsMultipliedBy(multiplierToApply) ?: persistentMapOf()
    }

    fun toMultipliedInputs(multiplierToApply: Multiplier): List<SessionIngredientInput>? {
        val multipliedAmounts = recipeAmountsMultipliedBy(multiplierToApply) ?: return null
        val fromRecipe = recipeIngredients.map { row ->
            SessionIngredientInput(ingredientInputOf(ItemInput.Selected(row.item.id), multipliedAmounts[row.key]), row.isExcluded)
        }
        val extra = extraIngredients.toInputs().map { SessionIngredientInput(it, isExcluded = false) }
        return fromRecipe + extra
    }

    fun toMultipliedCartEntry(recipeId: RecipeId, multiplierToApply: Multiplier): RecipeCartEntry? {
        val multipliedAmounts = recipeAmountsMultipliedBy(multiplierToApply) ?: return null
        val fromRecipe = recipeIngredients.map { row ->
            RecipeCartEntry.RecipeIngredient(row.item, multipliedAmounts[row.key], row.isExcluded)
        }.toImmutableList()
        return RecipeCartEntry(
            recipeId = recipeId,
            recipeName = recipeName,
            appliedMultiplier = multiplierToApply,
            recipeIngredients = fromRecipe,
            extraIngredients = confirmedExtraIngredients(),
        )
    }

    fun toCartEntry(recipeId: RecipeId, appliedMultiplier: Multiplier): RecipeCartEntry = RecipeCartEntry(
        recipeId = recipeId,
        recipeName = recipeName,
        appliedMultiplier = appliedMultiplier,
        recipeIngredients = recipeIngredients.map { it.toCartIngredient() }.toImmutableList(),
        extraIngredients = confirmedExtraIngredients(),
    )

    fun hasSameContentAs(other: SessionRecipeForm): Boolean =
        recipeIngredients.size == other.recipeIngredients.size &&
            recipeIngredients.zip(other.recipeIngredients).all { (ingredient, otherIngredient) -> ingredient.hasSameContentAs(otherIngredient) } &&
            extraIngredients.hasSameContentAs(other.extraIngredients)

    private fun recipeAmountsMultipliedBy(multiplierToApply: Multiplier): ImmutableMap<Long, Amount?>? =
        recipeIngredients.associate { row ->
            row.key to row.confirmedAmount()?.let { it.times(multiplierToApply) ?: return null }
        }.toImmutableMap()

    private fun confirmedExtraIngredients(): ImmutableList<RecipeCartEntry.ExtraIngredient> =
        extraIngredients.rows.mapNotNull { it.ingredient.toCartExtraIngredientOrNull() }.toImmutableList()

    companion object {
        fun of(found: GetRecipeResult.Found) = SessionRecipeForm(
            recipeName = found.recipe.name,
            recipeIngredients = found.ingredients.mapIndexed { index, ingredient ->
                RecipeIngredientForm.of(index.toLong(), ingredient.item, ingredient.amount, isExcluded = false)
            }.toImmutableList(),
            extraIngredients = IngredientListForm.of(emptyList()),
        )

        fun of(entry: RecipeCartEntry) = SessionRecipeForm(
            recipeName = entry.recipeName,
            recipeIngredients = entry.recipeIngredients.mapIndexed { index, ingredient ->
                RecipeIngredientForm.of(index.toLong(), ingredient.item, ingredient.amount, ingredient.isExcluded)
            }.toImmutableList(),
            extraIngredients = IngredientListForm.of(entry.extraIngredients.map(::ingredientFormOf)),
        )
    }
}

@ConsistentCopyVisibility
data class RecipeIngredientForm private constructor(
    val key: Long,
    val item: Item,
    private val amount: AmountForm,
    val isExcluded: Boolean,
) {
    val quantity: TextFieldValue get() = amount.quantity
    val unit: AmountUnit? get() = amount.unit

    fun withQuantity(quantity: TextFieldValue): RecipeIngredientForm = copy(amount = amount.withQuantity(quantity))

    fun withFractionSlash(): RecipeIngredientForm = copy(amount = amount.withFractionSlash())

    fun withUnit(unit: AmountUnit?): RecipeIngredientForm = copy(amount = amount.withUnit(unit))

    fun withExcluded(isExcluded: Boolean): RecipeIngredientForm = copy(isExcluded = isExcluded)

    fun confirmedAmount(): Amount? = amount.confirmedAmount()

    fun toCartIngredient(): RecipeCartEntry.RecipeIngredient =
        RecipeCartEntry.RecipeIngredient(item, confirmedAmount(), isExcluded)

    fun hasSameContentAs(other: RecipeIngredientForm): Boolean =
        item == other.item && amount.hasSameContentAs(other.amount) && isExcluded == other.isExcluded

    companion object {
        fun of(key: Long, item: Item, amount: Amount?, isExcluded: Boolean) = RecipeIngredientForm(
            key = key,
            item = item,
            amount = AmountForm.of(amount),
            isExcluded = isExcluded,
        )
    }
}

private fun IngredientForm.toCartExtraIngredientOrNull(): RecipeCartEntry.ExtraIngredient? {
    val displayName = NotBlankString.of(name) ?: return null
    val item = selectedItemId?.let { RecipeCartEntry.ExtraItem.Selected(Item(it, displayName)) }
        ?: RecipeCartEntry.ExtraItem.Typed(displayName)
    return RecipeCartEntry.ExtraIngredient(item = item, amount = toInput().amount)
}

private fun ingredientFormOf(extra: RecipeCartEntry.ExtraIngredient): IngredientForm = when (val item = extra.item) {
    is RecipeCartEntry.ExtraItem.Selected -> IngredientForm.of(item.item, extra.amount)
    is RecipeCartEntry.ExtraItem.Typed -> IngredientForm(
        name = item.displayName.value,
        selectedItemId = null,
        amount = AmountForm.of(extra.amount),
    )
}

package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.amount.editableText
import com.example.recipedeck.ui.amount.notationOf
import com.example.recipedeck.ui.amount.quantityOrNull
import com.example.recipedeck.ui.amount.withFractionSlashInserted
import com.example.recipedeck.ui.amount.withQuantityInput
import com.example.recipedeck.ui.recipe.IngredientForm
import com.example.recipedeck.ui.recipe.IngredientListForm
import com.example.recipedeck.usecase.ingredient.ItemInput
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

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

    fun toMultipliedInputs(multiplierToApply: Multiplier): List<SessionIngredientInput>? {
        val fromRecipe = recipeIngredients.map { row ->
            val amount = row.confirmedAmount()?.let { it.times(multiplierToApply) ?: return null }
            SessionIngredientInput(ingredientInputOf(ItemInput.Selected(row.item.id), amount), row.isExcluded)
        }
        val extra = extraIngredients.toInputs().map { SessionIngredientInput(it, isExcluded = false) }
        return fromRecipe + extra
    }

    fun toMultipliedCartEntry(recipeId: RecipeId, multiplierToApply: Multiplier): RecipeCartEntry? {
        val fromRecipe = recipeIngredients.map { row ->
            val amount = row.confirmedAmount()?.let { it.times(multiplierToApply) ?: return null }
            RecipeCartEntry.RecipeIngredient(row.item, amount, row.isExcluded)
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

    private fun confirmedExtraIngredients(): ImmutableList<RecipeCartEntry.ExtraIngredient> =
        extraIngredients.rows.mapNotNull { it.ingredient.toCartExtraIngredientOrNull() }.toImmutableList()

    companion object {
        fun of(found: ObserveRecipeResult.Found) = SessionRecipeForm(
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
    val quantity: TextFieldValue,
    val unit: AmountUnit?,
    val isExcluded: Boolean,
    private val filledAmount: Amount?,
) {
    fun withQuantity(quantity: TextFieldValue): RecipeIngredientForm = copy(quantity = this.quantity.withQuantityInput(quantity))

    fun withFractionSlash(): RecipeIngredientForm = copy(quantity = quantity.withFractionSlashInserted())

    fun withUnit(unit: AmountUnit?): RecipeIngredientForm = copy(unit = unit)

    fun withExcluded(isExcluded: Boolean): RecipeIngredientForm = copy(isExcluded = isExcluded)

    /** 掛けたり足したりした分量は欄の文字では誤差なく表せないことがあるので、欄の文字が埋めたときのままなら、埋めた分量を使う。 */
    fun confirmedAmount(): Amount? {
        val preserved = filledAmount?.takeIf { isQuantityUntouched(it) }
        return if (preserved == null) {
            Amount.ofOrNull(quantityOrNull(quantity.text), notationOf(quantity.text), unit)
        } else {
            preserved.copy(unit = unit)
        }
    }

    fun toCartIngredient(): RecipeCartEntry.RecipeIngredient =
        RecipeCartEntry.RecipeIngredient(item, confirmedAmount(), isExcluded)

    fun hasSameContentAs(other: RecipeIngredientForm): Boolean =
        item == other.item && quantity.text == other.quantity.text && unit == other.unit && isExcluded == other.isExcluded

    private fun isQuantityUntouched(amount: Amount): Boolean =
        quantity.text == amount.quantity.editableText(amount.notation)

    companion object {
        fun of(key: Long, item: Item, amount: Amount?, isExcluded: Boolean) = RecipeIngredientForm(
            key = key,
            item = item,
            quantity = TextFieldValue(amount?.let { it.quantity.editableText(it.notation) }.orEmpty()),
            unit = amount?.unit,
            isExcluded = isExcluded,
            filledAmount = amount,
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
        quantity = TextFieldValue(extra.amount?.let { it.quantity.editableText(it.notation) }.orEmpty()),
        unit = extra.amount?.unit,
    )
}

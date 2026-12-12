package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.ui.amount.editableText
import com.example.recipedeck.ui.recipe.IngredientForm
import com.example.recipedeck.ui.recipe.IngredientListForm
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import com.example.recipedeck.usecase.shopping.SessionIngredientInput
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

data class SessionRecipeForm(
    val recipeName: String,
    val recipeIngredients: ImmutableList<RecipeIngredientForm>,
    val extraIngredients: IngredientListForm,
) {
    fun withRecipeIngredientChanged(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm): SessionRecipeForm =
        copy(recipeIngredients = recipeIngredients.map { if (it.key == key) transform(it) else it }.toImmutableList())

    fun withExtraIngredientChanged(key: Long, transform: (IngredientForm) -> IngredientForm): SessionRecipeForm =
        copy(extraIngredients = extraIngredients.updated(key, transform))

    fun withExtraIngredientAdded(): SessionRecipeForm = copy(extraIngredients = extraIngredients.added())

    fun withExtraIngredientRemoved(key: Long): SessionRecipeForm = copy(extraIngredients = extraIngredients.removed(key))

    fun toInputs(): List<SessionIngredientInput> =
        recipeIngredients.map { it.toInput() } + extraIngredients.toInputs().map { SessionIngredientInput(it, isExcluded = false) }

    fun multipliedBy(multiplier: Multiplier): SessionRecipeForm? {
        val rows = recipeIngredients.map { it.multipliedBy(multiplier) ?: return null }
        return copy(recipeIngredients = rows.toImmutableList())
    }

    fun hasSameContentAs(other: SessionRecipeForm): Boolean =
        recipeIngredients.size == other.recipeIngredients.size &&
            recipeIngredients.zip(other.recipeIngredients).all { (ingredient, otherIngredient) -> ingredient.hasSameContentAs(otherIngredient) } &&
            extraIngredients.hasSameContentAs(other.extraIngredients)

    companion object {
        fun of(found: ObserveRecipeResult.Found) = SessionRecipeForm(
            recipeName = found.recipe.name.value,
            recipeIngredients = found.ingredients.mapIndexed { index, ingredient ->
                RecipeIngredientForm.of(index.toLong(), ingredient)
            }.toImmutableList(),
            extraIngredients = IngredientListForm.of(emptyList()),
        )
    }
}

@ConsistentCopyVisibility
data class RecipeIngredientForm private constructor(
    val key: Long,
    val ingredient: IngredientForm,
    val isExcluded: Boolean,
    private val filledAmount: Amount?,
) {
    fun withExcluded(isExcluded: Boolean): RecipeIngredientForm = copy(isExcluded = isExcluded)

    fun withIngredientChanged(transform: (IngredientForm) -> IngredientForm): RecipeIngredientForm = copy(ingredient = transform(ingredient))

    /** 掛けたり足したりした分量は欄の文字では誤差なく表せないことがあるので、欄の文字が埋めたときのままなら、埋めた分量を使う。 */
    fun toInput(): SessionIngredientInput {
        val typed = ingredient.toInput()
        val amount = filledAmount?.takeIf { isQuantityUntouched(it) }
        val input = if (amount == null) typed else typed.copy(quantity = amount.quantity, notation = amount.notation)
        return SessionIngredientInput(input, isExcluded)
    }

    fun hasSameContentAs(other: RecipeIngredientForm): Boolean =
        ingredient.hasSameContentAs(other.ingredient) && isExcluded == other.isExcluded

    internal fun withKey(key: Long): RecipeIngredientForm = copy(key = key)

    internal fun multipliedBy(multiplier: Multiplier): RecipeIngredientForm? {
        val amount = toInput().ingredient.amount ?: return this
        val quantity = amount.quantity.times(multiplier) ?: return null
        return filledWith(amount.copy(quantity = quantity))
    }

    internal fun filledWith(amount: Amount): RecipeIngredientForm = copy(
        ingredient = ingredient.copy(quantity = TextFieldValue(amount.quantity.editableText(amount.notation)), unit = amount.unit),
        filledAmount = amount,
    )

    private fun isQuantityUntouched(amount: Amount): Boolean =
        ingredient.quantity.text == amount.quantity.editableText(amount.notation)

    companion object {
        fun of(key: Long, found: ObserveRecipeResult.Found.Ingredient) =
            RecipeIngredientForm(key = key, ingredient = IngredientForm.of(found), isExcluded = false, filledAmount = found.amount)
    }
}

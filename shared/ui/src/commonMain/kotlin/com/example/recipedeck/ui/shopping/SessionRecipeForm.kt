package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.TextRange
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
    val multiplier: Multiplier,
    val recipeIngredients: ImmutableList<RecipeIngredientForm>,
    val extraIngredients: IngredientListForm,
) {
    fun withMultiplier(multiplier: Multiplier): SessionRecipeForm =
        copy(multiplier = multiplier, recipeIngredients = recipeIngredients.map { it.scaled(multiplier) }.toImmutableList())

    fun withRecipeIngredientChanged(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm): SessionRecipeForm =
        copy(recipeIngredients = recipeIngredients.map { if (it.key == key) transform(it) else it }.toImmutableList())

    fun withExtraIngredientChanged(key: Long, transform: (IngredientForm) -> IngredientForm): SessionRecipeForm =
        copy(extraIngredients = extraIngredients.updated(key, transform))

    fun withExtraIngredientAdded(): SessionRecipeForm = copy(extraIngredients = extraIngredients.added())

    fun withExtraIngredientRemoved(key: Long): SessionRecipeForm = copy(extraIngredients = extraIngredients.removed(key))

    fun toInputs(): List<SessionIngredientInput> =
        recipeIngredients.map { it.toInput() } + extraIngredients.toInputs().map { SessionIngredientInput(it, isExcluded = false) }

    fun hasSameContentAs(other: SessionRecipeForm): Boolean =
        multiplier == other.multiplier &&
            recipeIngredients.size == other.recipeIngredients.size &&
            recipeIngredients.zip(other.recipeIngredients).all { (ingredient, otherIngredient) -> ingredient.hasSameContentAs(otherIngredient) } &&
            extraIngredients.hasSameContentAs(other.extraIngredients)

    companion object {
        val MULTIPLIER_CHOICES: List<Multiplier> = listOf(1L to 4L, 1L to 2L, 1L to 1L, 2L to 1L, 3L to 1L, 4L to 1L)
            .mapNotNull { (numerator, denominator) -> Multiplier.of(numerator, denominator) }

        private val DEFAULT_MULTIPLIER = checkNotNull(Multiplier.of(1)) { "倍率 1 は正の有理数なので作れるはず" }

        fun of(found: ObserveRecipeResult.Found) = SessionRecipeForm(
            recipeName = found.recipe.name.value,
            multiplier = DEFAULT_MULTIPLIER,
            recipeIngredients = found.ingredients.mapIndexed { index, ingredient ->
                RecipeIngredientForm.of(index.toLong(), ingredient, DEFAULT_MULTIPLIER)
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
    private val recipeAmount: Amount?,
    private val scaledAmount: Amount?,
) {
    fun scaled(multiplier: Multiplier): RecipeIngredientForm {
        // 数量は4桁まで、倍率は4倍までしか選べないので、桁はあふれない。あふれたら、掛ける前の分量を出す。
        val scaled = recipeAmount?.let { it.times(multiplier) ?: it }
        return copy(ingredient = ingredient.withAmount(scaled), scaledAmount = scaled)
    }

    fun withExcluded(isExcluded: Boolean): RecipeIngredientForm = copy(isExcluded = isExcluded)

    fun withIngredientChanged(transform: (IngredientForm) -> IngredientForm): RecipeIngredientForm = copy(ingredient = transform(ingredient))

    /**
     * 倍率を掛けた数量（0.125 に 1/4 を掛けた 0.03125 など）は、手で打てる桁数を超えることがあり、欄の文字から読み直すと値を失う。
     * そのため、欄に出したまま触っていなければ、掛けた分量をそのまま渡す。
     */
    fun toInput(): SessionIngredientInput {
        val typed = ingredient.toInput()
        val input = if (scaledAmount != null && ingredient.hasAmount(scaledAmount)) {
            typed.copy(quantity = scaledAmount.quantity, notation = scaledAmount.notation)
        } else {
            typed
        }
        return SessionIngredientInput(input, isExcluded)
    }

    fun hasSameContentAs(other: RecipeIngredientForm): Boolean =
        ingredient.hasSameContentAs(other.ingredient) && isExcluded == other.isExcluded

    companion object {
        fun of(key: Long, found: ObserveRecipeResult.Found.Ingredient, multiplier: Multiplier) = RecipeIngredientForm(
            key = key,
            ingredient = IngredientForm.of(found),
            isExcluded = false,
            recipeAmount = found.amount,
            scaledAmount = found.amount,
        ).scaled(multiplier)
    }
}

private fun IngredientForm.withAmount(amount: Amount?): IngredientForm {
    val text = amount?.let { it.quantity.editableText(it.notation) }.orEmpty()
    return copy(quantity = TextFieldValue(text, TextRange(text.length)), unit = amount?.unit)
}

private fun IngredientForm.hasAmount(amount: Amount): Boolean =
    unit == amount.unit && quantity.text == amount.quantity.editableText(amount.notation)

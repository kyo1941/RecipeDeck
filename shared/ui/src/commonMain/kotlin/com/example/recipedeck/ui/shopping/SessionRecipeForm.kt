package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.ui.recipe.IngredientForm
import com.example.recipedeck.ui.recipe.IngredientListForm
import com.example.recipedeck.usecase.ingredient.IngredientInput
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
    fun withMultiplier(multiplier: Multiplier): SessionRecipeForm = copy(multiplier = multiplier)

    fun withRecipeIngredientChanged(key: Long, transform: (RecipeIngredientForm) -> RecipeIngredientForm): SessionRecipeForm =
        copy(recipeIngredients = recipeIngredients.map { if (it.key == key) transform(it) else it }.toImmutableList())

    fun withExtraIngredientChanged(key: Long, transform: (IngredientForm) -> IngredientForm): SessionRecipeForm =
        copy(extraIngredients = extraIngredients.updated(key, transform))

    fun withExtraIngredientAdded(): SessionRecipeForm = copy(extraIngredients = extraIngredients.added())

    fun withExtraIngredientRemoved(key: Long): SessionRecipeForm = copy(extraIngredients = extraIngredients.removed(key))

    fun toInputs(): List<SessionIngredientInput> =
        recipeIngredients.map { it.toInput().let { input -> input.copy(ingredient = input.ingredient.multipliedBy(multiplier)) } } +
            extraIngredients.toInputs().map { SessionIngredientInput(it, isExcluded = false) }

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
                RecipeIngredientForm.of(index.toLong(), ingredient)
            }.toImmutableList(),
            extraIngredients = IngredientListForm.of(emptyList()),
        )
    }
}

data class RecipeIngredientForm(
    val key: Long,
    val ingredient: IngredientForm,
    val isExcluded: Boolean,
) {
    fun withExcluded(isExcluded: Boolean): RecipeIngredientForm = copy(isExcluded = isExcluded)

    fun withIngredientChanged(transform: (IngredientForm) -> IngredientForm): RecipeIngredientForm = copy(ingredient = transform(ingredient))

    fun toInput(): SessionIngredientInput = SessionIngredientInput(ingredient.toInput(), isExcluded)

    fun hasSameContentAs(other: RecipeIngredientForm): Boolean =
        ingredient.hasSameContentAs(other.ingredient) && isExcluded == other.isExcluded

    companion object {
        fun of(key: Long, found: ObserveRecipeResult.Found.Ingredient) =
            RecipeIngredientForm(key = key, ingredient = IngredientForm.of(found), isExcluded = false)
    }
}

private fun IngredientInput.multipliedBy(multiplier: Multiplier): IngredientInput = copy(quantity = quantity?.let { it.times(multiplier) ?: it })

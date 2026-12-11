package com.example.recipedeck.usecase.shopping

import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.recipe.RecipeId

data class RecipeAdditionInput(
    val recipeId: RecipeId,
    val multiplier: Multiplier,
    val ingredients: List<SessionIngredientInput>,
)

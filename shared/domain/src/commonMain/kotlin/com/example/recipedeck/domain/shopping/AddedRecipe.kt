package com.example.recipedeck.domain.shopping

import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.recipe.RecipeId

data class AddedRecipe(
    val sourceRecipeId: RecipeId,
    val recipeName: NotBlankString,
    val multiplier: Multiplier,
    val ingredients: List<AddedRecipeIngredient>,
)

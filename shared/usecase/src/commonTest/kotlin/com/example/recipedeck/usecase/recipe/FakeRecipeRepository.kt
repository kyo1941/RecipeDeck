package com.example.recipedeck.usecase.recipe

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeRecipeRepository : RecipeRepository {
    val savedRecipes = mutableListOf<Recipe>()
    var saveFailure: RecipeRepositoryFailure? = null
    var deleteFailure: RecipeRepositoryFailure? = null
    var findFailure: RecipeRepositoryFailure? = null
    private val changeCount = MutableStateFlow(0)

    override suspend fun save(recipe: Recipe): Outcome<Unit, RecipeRepositoryFailure> {
        saveFailure?.let { return Outcome.Failure(it) }
        savedRecipes += recipe
        changeCount.update { it + 1 }
        return Outcome.Success(Unit)
    }

    override suspend fun delete(id: RecipeId): Outcome<Unit, RecipeRepositoryFailure> {
        deleteFailure?.let { return Outcome.Failure(it) }
        savedRecipes.removeAll { it.id == id }
        changeCount.update { it + 1 }
        return Outcome.Success(Unit)
    }

    override suspend fun findById(id: RecipeId): Outcome<Recipe?, RecipeRepositoryFailure> {
        findFailure?.let { return Outcome.Failure(it) }
        return Outcome.Success(savedRecipes.lastOrNull { it.id == id })
    }

    override suspend fun findAll(): Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure> {
        findFailure?.let { return Outcome.Failure(it) }
        return Outcome.Success(savedRecipes.associateBy { it.id }.values.toImmutableSet())
    }

    override suspend fun findUsingItem(itemId: ItemId): Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure> {
        findFailure?.let { return Outcome.Failure(it) }
        val latestRecipes = savedRecipes.associateBy { it.id }.values
        return Outcome.Success(latestRecipes.filter { recipe -> recipe.ingredients.any { it.itemId == itemId } }.toImmutableSet())
    }

    override fun observeById(id: RecipeId): Flow<Outcome<Recipe?, RecipeRepositoryFailure>> =
        changeCount.map { findFailure?.let { Outcome.Failure(it) } ?: Outcome.Success(savedRecipes.lastOrNull { it.id == id }) }

    override fun observeAll(): Flow<Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure>> =
        changeCount.map {
            findFailure?.let { Outcome.Failure(it) } ?: Outcome.Success(savedRecipes.associateBy { it.id }.values.toImmutableSet())
        }
}

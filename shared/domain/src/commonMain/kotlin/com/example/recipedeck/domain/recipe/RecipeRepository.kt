package com.example.recipedeck.domain.recipe

import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.ItemId
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.coroutines.flow.Flow

interface RecipeRepository {
    suspend fun save(recipe: Recipe): Outcome<Unit, RecipeRepositoryFailure>
    suspend fun delete(id: RecipeId): Outcome<Unit, RecipeRepositoryFailure>
    suspend fun findById(id: RecipeId): Outcome<Recipe?, RecipeRepositoryFailure>
    suspend fun findAll(): Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure>
    suspend fun findUsingItem(itemId: ItemId): Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure>
    fun observeAll(): Flow<Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure>>
    fun observeById(id: RecipeId): Flow<Outcome<Recipe?, RecipeRepositoryFailure>>
}

package com.example.recipedeck.data.recipe

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.example.recipedeck.data.RecipeDeckDatabase
import com.example.recipedeck.data.amount.toAmountColumns
import com.example.recipedeck.data.amount.toAmountOrNull
import com.example.recipedeck.data.observeOutcomeOf
import com.example.recipedeck.data.outcomeOf
import com.example.recipedeck.data.storedEnumOf
import com.example.recipedeck.data.storedNotBlankStringOf
import com.example.recipedeck.domain.Outcome
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeRepository
import com.example.recipedeck.domain.recipe.RecipeRepositoryFailure
import com.example.recipedeck.domain.recipe.RecipeStatus
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

class RoomRecipeRepository(private val database: RecipeDeckDatabase) : RecipeRepository {
    private val dao = database.recipeDao()

    override suspend fun save(recipe: Recipe): Outcome<Unit, RecipeRepositoryFailure> =
        outcomeOf(RecipeRepositoryFailure::Unexpected) {
            database.withWriteTransaction {
                dao.saveRecipe(
                    id = recipe.id.value,
                    createdAtEpochMillis = recipe.createdAt.toEpochMilliseconds(),
                    name = recipe.name.value,
                    status = recipe.status.storedValue,
                    photoRef = recipe.photoRef,
                    memo = recipe.memo?.value,
                )
                dao.deleteIngredients(recipe.id.value)
                dao.insertIngredients(
                    recipe.ingredients.mapIndexed { position, ingredient ->
                        RecipeIngredientEntity(
                            recipeId = recipe.id.value,
                            position = position,
                            itemId = ingredient.itemId.value,
                            amount = ingredient.amount.toAmountColumns(),
                        )
                    },
                )
            }
        }

    override suspend fun delete(id: RecipeId): Outcome<Unit, RecipeRepositoryFailure> =
        outcomeOf(RecipeRepositoryFailure::Unexpected) { dao.deleteRecipe(id.value) }

    override suspend fun findById(id: RecipeId): Outcome<Recipe?, RecipeRepositoryFailure> =
        outcomeOf(RecipeRepositoryFailure::Unexpected) {
            database.withReadTransaction {
                dao.findById(id.value)?.toRecipe(dao.findIngredients(id.value))
            }
        }

    override suspend fun findAll(): Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure> =
        outcomeOf(RecipeRepositoryFailure::Unexpected) { readAll() }

    override suspend fun findUsingItem(itemId: ItemId): Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure> =
        outcomeOf(RecipeRepositoryFailure::Unexpected) {
            database.withReadTransaction {
                dao.findUsingItem(itemId.value).map { it.toRecipe(dao.findIngredients(it.id)) }.toImmutableSet()
            }
        }

    override fun observeAll(): Flow<Outcome<ImmutableSet<Recipe>, RecipeRepositoryFailure>> =
        database.observeOutcomeOf(
            RecipeEntity.TABLE_NAME,
            RecipeIngredientEntity.TABLE_NAME,
            toFailure = RecipeRepositoryFailure::Unexpected,
        ) { readAll() }

    override fun observeById(id: RecipeId): Flow<Outcome<Recipe?, RecipeRepositoryFailure>> =
        database.observeOutcomeOf(
            RecipeEntity.TABLE_NAME,
            RecipeIngredientEntity.TABLE_NAME,
            toFailure = RecipeRepositoryFailure::Unexpected,
        ) {
            database.withReadTransaction {
                dao.findById(id.value)?.toRecipe(dao.findIngredients(id.value))
            }
        }

    private suspend fun readAll(): ImmutableSet<Recipe> =
        database.withReadTransaction {
            val ingredientsByRecipeId = dao.findAllIngredients().groupBy { it.recipeId }
            dao.findAll().map { it.toRecipe(ingredientsByRecipeId[it.id].orEmpty()) }.toImmutableSet()
        }
}

private val RecipeStatus.storedValue: String
    get() = when (this) {
        RecipeStatus.DRAFT -> "draft"
        RecipeStatus.READY -> "ready"
    }

private fun RecipeEntity.toRecipe(ingredients: List<RecipeIngredientEntity>): Recipe = Recipe(
    id = RecipeId(id),
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMillis),
    name = storedNotBlankStringOf(name) { "Recipe $id の名前" },
    status = storedEnumOf(status, RecipeStatus.entries, RecipeStatus::storedValue) { "Recipe $id の状態" },
    photoRef = photoRef,
    memo = memo?.let { storedNotBlankStringOf(it) { "Recipe $id のメモ" } },
    ingredients = ingredients.map { it.toRecipeIngredient() }.toImmutableList(),
)

private fun RecipeIngredientEntity.toRecipeIngredient(): RecipeIngredient = RecipeIngredient(
    itemId = ItemId(itemId),
    amount = amount.toAmountOrNull(),
)

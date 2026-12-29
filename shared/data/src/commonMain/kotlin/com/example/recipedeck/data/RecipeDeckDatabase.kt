package com.example.recipedeck.data

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.example.recipedeck.data.item.ItemDao
import com.example.recipedeck.data.item.ItemEntity
import com.example.recipedeck.data.recipe.RecipeDao
import com.example.recipedeck.data.recipe.RecipeEntity
import com.example.recipedeck.data.recipe.RecipeIngredientEntity
import com.example.recipedeck.data.shopping.PurchaseRecordDao
import com.example.recipedeck.data.shopping.PurchaseRecordEntity
import com.example.recipedeck.data.shopping.SessionItemEntity
import com.example.recipedeck.data.shopping.SessionRecipeEntity
import com.example.recipedeck.data.shopping.SessionRecipeIngredientEntity
import com.example.recipedeck.data.shopping.ShoppingSessionDao
import com.example.recipedeck.data.shopping.ShoppingSessionEntity

@Database(
    entities = [
        ItemEntity::class,
        RecipeEntity::class,
        RecipeIngredientEntity::class,
        ShoppingSessionEntity::class,
        SessionRecipeEntity::class,
        SessionItemEntity::class,
        SessionRecipeIngredientEntity::class,
        PurchaseRecordEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@ConstructedBy(RecipeDeckDatabaseConstructor::class)
abstract class RecipeDeckDatabase : RoomDatabase() {
    internal abstract fun itemDao(): ItemDao
    internal abstract fun recipeDao(): RecipeDao
    internal abstract fun shoppingSessionDao(): ShoppingSessionDao
    internal abstract fun purchaseRecordDao(): PurchaseRecordDao
}

@Suppress("KotlinNoActualForExpect")
expect object RecipeDeckDatabaseConstructor : RoomDatabaseConstructor<RecipeDeckDatabase> {
    override fun initialize(): RecipeDeckDatabase
}

internal const val RECIPE_DECK_DATABASE_FILE_NAME = "recipe-deck.db"

fun buildRecipeDeckDatabase(builder: RoomDatabase.Builder<RecipeDeckDatabase>): RecipeDeckDatabase =
    builder.setDriver(BundledSQLiteDriver()).addCallback(OneShoppingSessionTrigger).build()

/**
 * 進行中の Session を最大1件に保つ。
 * Room には行の数を縛る手段がないため、Room が検証しないトリガーで守る。
 * 表を作り直す移行ではトリガーも消え、Room はそれに気づかないので、作るときだけでなく、開くたびに作り直す。
 */
private object OneShoppingSessionTrigger : RoomDatabase.Callback() {
    override suspend fun onOpen(connection: SQLiteConnection) {
        connection.execSQL("BEGIN IMMEDIATE TRANSACTION")
        connection.execSQL("DROP TRIGGER IF EXISTS one_shopping_session_before_insert")
        connection.execSQL(
            """
            CREATE TRIGGER one_shopping_session_before_insert BEFORE INSERT ON shopping_session
            WHEN EXISTS (SELECT 1 FROM shopping_session WHERE id <> NEW.id)
            BEGIN SELECT RAISE(ABORT, '進行中の Session はすでにある'); END
            """,
        )
        connection.execSQL("END TRANSACTION")
    }
}

package com.sift.recipes.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SiftDao {
    @Transaction
    @Query("SELECT * FROM recipes ORDER BY savedAt DESC")
    fun observeAllRecipesWithCollections(): Flow<List<RecipeWithCollections>>

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY savedAt DESC")
    suspend fun getAllRecipesWithCollections(): List<RecipeWithCollections>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :recipeId")
    fun observeRecipeWithCollections(recipeId: Long): Flow<RecipeWithCollections?>

    @Query("SELECT * FROM recipes WHERE id = :recipeId LIMIT 1")
    suspend fun findRecipeById(recipeId: Long): RecipeEntity?

    @Query("SELECT * FROM recipes WHERE sourceUrl = :sourceUrl LIMIT 1")
    suspend fun findRecipeByUrl(sourceUrl: String): RecipeEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecipe(recipe: RecipeEntity): Long

    @Update
    suspend fun updateRecipe(recipe: RecipeEntity)

    @Query("UPDATE recipes SET notes = :notes, updatedAt = :updatedAt WHERE id = :recipeId")
    suspend fun updateRecipeNotes(recipeId: Long, notes: String, updatedAt: Long)

    @Query("DELETE FROM recipes WHERE id = :recipeId")
    suspend fun deleteRecipe(recipeId: Long)

    @Query("DELETE FROM recipes WHERE sourceUrl = :sourceUrl")
    suspend fun deleteRecipeByUrl(sourceUrl: String)

    @Transaction
    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE ASC")
    fun observeAllCollectionsWithRecipes(): Flow<List<CollectionWithRecipes>>

    @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllCollections(): List<CollectionEntity>

    @Transaction
    @Query("SELECT * FROM collections WHERE id = :collectionId")
    fun observeCollectionWithRecipes(collectionId: Long): Flow<CollectionWithRecipes?>

    @Query("SELECT * FROM collections WHERE id = :collectionId LIMIT 1")
    suspend fun findCollectionById(collectionId: Long): CollectionEntity?

    @Query("SELECT * FROM collections WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun findCollectionByName(name: String): CollectionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Query("UPDATE collections SET name = :name, accentIndex = :accentIndex, updatedAt = :updatedAt WHERE id = :collectionId")
    suspend fun updateCollection(collectionId: Long, name: String, accentIndex: Int, updatedAt: Long)

    @Query("DELETE FROM collections WHERE id = :collectionId")
    suspend fun deleteCollection(collectionId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addRecipeToCollection(crossRef: RecipeCollectionCrossRef)

    @Query("DELETE FROM recipe_collection_cross_ref WHERE recipeId = :recipeId AND collectionId = :collectionId")
    suspend fun removeRecipeFromCollection(recipeId: Long, collectionId: Long)

    @Query("DELETE FROM recipe_collection_cross_ref WHERE recipeId = :recipeId")
    suspend fun clearCollectionsForRecipe(recipeId: Long)

    @Query("DELETE FROM recipe_collection_cross_ref")
    suspend fun clearAllMemberships()
}

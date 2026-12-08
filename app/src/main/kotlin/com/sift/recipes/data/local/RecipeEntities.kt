package com.sift.recipes.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "recipes",
    indices = [Index(value = ["sourceUrl"], unique = true)],
)
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceUrl: String,
    val sourceDomain: String,
    val title: String,
    val description: String,
    val author: String?,
    val imageUrl: String?,
    val prepTimeMinutes: Int?,
    val cookTimeMinutes: Int?,
    val totalTimeMinutes: Int?,
    val servings: String?,
    val ingredientsJson: String,
    val instructionSectionsJson: String,
    val nutritionJson: String?,
    val notes: String = "",
    val savedAt: Long,
    val updatedAt: Long = savedAt,
)

@Entity(
    tableName = "collections",
    indices = [Index(value = ["name"], unique = true)],
)
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val accentIndex: Int = 0,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
)

@Entity(
    tableName = "recipe_collection_cross_ref",
    primaryKeys = ["recipeId", "collectionId"],
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["recipeId"]),
        Index(value = ["collectionId"]),
    ],
)
data class RecipeCollectionCrossRef(
    val recipeId: Long,
    val collectionId: Long,
)

data class RecipeWithCollections(
    @Embedded val recipe: RecipeEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = RecipeCollectionCrossRef::class,
            parentColumn = "recipeId",
            entityColumn = "collectionId",
        ),
    )
    val collections: List<CollectionEntity>,
)

data class CollectionWithRecipes(
    @Embedded val collection: CollectionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = RecipeCollectionCrossRef::class,
            parentColumn = "collectionId",
            entityColumn = "recipeId",
        ),
    )
    val recipes: List<RecipeEntity>,
)

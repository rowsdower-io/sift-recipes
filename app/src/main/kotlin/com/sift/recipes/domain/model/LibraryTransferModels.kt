package com.sift.recipes.domain.model

import kotlinx.serialization.Serializable

/**
 * Structured, human-readable JSON schema for full library export/import and LAN sync.
 * Natural keys (`sourceUrl` for recipes, case-insensitive `name` for collections) keep
 * exports portable and multi-device merges duplicate-free.
 */
@Serializable
data class LibraryExportPayload(
    val format: String = FORMAT_ID,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val recipes: List<RecipeTransferDto> = emptyList(),
    val collections: List<CollectionTransferDto> = emptyList(),
    val memberships: List<MembershipTransferDto> = emptyList(),
) {
    companion object {
        const val FORMAT_ID = "sift-recipes-backup"
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

@Serializable
data class RecipeTransferDto(
    val sourceUrl: String,
    val sourceDomain: String,
    val title: String,
    val description: String = "",
    val author: String? = null,
    val imageUrl: String? = null,
    val prepTimeMinutes: Int? = null,
    val cookTimeMinutes: Int? = null,
    val totalTimeMinutes: Int? = null,
    val servings: String? = null,
    val ingredients: List<String> = emptyList(),
    val instructionSections: List<InstructionSection> = emptyList(),
    val nutrition: NutritionInfo? = null,
    val notes: String = "",
    val savedAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class CollectionTransferDto(
    val name: String,
    val accentIndex: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class MembershipTransferDto(
    val recipeSourceUrl: String,
    val collectionName: String,
)

@Serializable
data class SyncRequestPayload(
    val schemaVersion: Int = LibraryExportPayload.CURRENT_SCHEMA_VERSION,
    val clientTime: Long = System.currentTimeMillis(),
    val recipes: List<RecipeTransferDto> = emptyList(),
    val collections: List<CollectionTransferDto> = emptyList(),
    val memberships: List<MembershipTransferDto> = emptyList(),
    val deletedRecipeUrls: Map<String, Long> = emptyMap(),
    val deletedCollectionNames: Map<String, Long> = emptyMap(),
)

@Serializable
data class SyncResponsePayload(
    val schemaVersion: Int = LibraryExportPayload.CURRENT_SCHEMA_VERSION,
    val serverTime: Long = 0L,
    val recipes: List<RecipeTransferDto> = emptyList(),
    val collections: List<CollectionTransferDto> = emptyList(),
    val memberships: List<MembershipTransferDto> = emptyList(),
    val deletedRecipeUrls: Map<String, Long> = emptyMap(),
    val deletedCollectionNames: Map<String, Long> = emptyMap(),
)

@Serializable
data class ServerHealthResponse(
    val status: String = "",
    val service: String = "",
    val version: String = "",
    val recipeCount: Int = 0,
    val collectionCount: Int = 0,
)

data class ImportSummary(
    val recipesImported: Int,
    val recipesUpdated: Int,
    val collectionsImported: Int,
)

data class SyncSummary(
    val totalRecipes: Int,
    val totalCollections: Int,
    val syncedAt: Long,
)

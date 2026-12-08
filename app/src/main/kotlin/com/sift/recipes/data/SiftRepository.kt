package com.sift.recipes.data

import com.sift.recipes.data.local.CollectionEntity
import com.sift.recipes.data.local.CollectionWithRecipes
import com.sift.recipes.data.local.RecipeCollectionCrossRef
import com.sift.recipes.data.local.RecipeEntity
import com.sift.recipes.data.local.RecipeWithCollections
import com.sift.recipes.data.local.SiftDao
import com.sift.recipes.domain.model.CollectionTransferDto
import com.sift.recipes.domain.model.ExtractedRecipe
import com.sift.recipes.domain.model.ImportSummary
import com.sift.recipes.domain.model.InstructionSection
import com.sift.recipes.domain.model.LibraryExportPayload
import com.sift.recipes.domain.model.MembershipTransferDto
import com.sift.recipes.domain.model.NutritionInfo
import com.sift.recipes.domain.model.Recipe
import com.sift.recipes.domain.model.RecipeCollection
import com.sift.recipes.domain.model.RecipeTransferDto
import com.sift.recipes.domain.model.SyncRequestPayload
import com.sift.recipes.domain.model.SyncResponsePayload
import com.sift.recipes.domain.model.SyncSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SiftRepository(
    private val dao: SiftDao,
    private val syncStore: SyncStore = InMemorySyncStore(),
    private val json: Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    },
) {
    fun observeAllRecipes(): Flow<List<Recipe>> =
        dao.observeAllRecipesWithCollections().map { list ->
            list.map { it.toDomain() }
        }

    fun observeRecipe(recipeId: Long): Flow<Recipe?> =
        dao.observeRecipeWithCollections(recipeId).map { it?.toDomain() }

    fun observeAllCollections(): Flow<List<RecipeCollection>> =
        dao.observeAllCollectionsWithRecipes().map { list ->
            list.map { it.toDomain() }
        }

    fun observeCollectionRecipes(collectionId: Long): Flow<Pair<RecipeCollection, List<Recipe>>?> =
        dao.observeCollectionWithRecipes(collectionId).map { relation ->
            relation?.let { rel ->
                val collection = rel.toDomain()
                val recipes = rel.recipes
                    .sortedByDescending { it.savedAt }
                    .map { entity -> entity.toDomain(setOf(rel.collection.id)) }
                collection to recipes
            }
        }

    suspend fun saveExtractedRecipe(
        extracted: ExtractedRecipe,
        collectionIds: Set<Long> = emptySet(),
    ): Long {
        val now = System.currentTimeMillis()
        syncStore.clearDeletedRecipe(extracted.sourceUrl)

        val existing = dao.findRecipeByUrl(extracted.sourceUrl)
        val recipeId = if (existing != null) {
            dao.updateRecipe(
                existing.copy(
                    sourceDomain = extracted.sourceDomain,
                    title = extracted.title,
                    description = extracted.description,
                    author = extracted.author,
                    imageUrl = extracted.imageUrl,
                    prepTimeMinutes = extracted.prepTimeMinutes,
                    cookTimeMinutes = extracted.cookTimeMinutes,
                    totalTimeMinutes = extracted.totalTimeMinutes,
                    servings = extracted.servings,
                    ingredientsJson = json.encodeToString(extracted.ingredients),
                    instructionSectionsJson = json.encodeToString(extracted.instructionSections),
                    nutritionJson = extracted.nutrition?.takeIf { it.hasAnyData() }?.let { json.encodeToString(it) },
                    savedAt = now,
                    updatedAt = now,
                ),
            )
            existing.id
        } else {
            dao.insertRecipe(
                RecipeEntity(
                    sourceUrl = extracted.sourceUrl,
                    sourceDomain = extracted.sourceDomain,
                    title = extracted.title,
                    description = extracted.description,
                    author = extracted.author,
                    imageUrl = extracted.imageUrl,
                    prepTimeMinutes = extracted.prepTimeMinutes,
                    cookTimeMinutes = extracted.cookTimeMinutes,
                    totalTimeMinutes = extracted.totalTimeMinutes,
                    servings = extracted.servings,
                    ingredientsJson = json.encodeToString(extracted.ingredients),
                    instructionSectionsJson = json.encodeToString(extracted.instructionSections),
                    nutritionJson = extracted.nutrition?.takeIf { it.hasAnyData() }?.let { json.encodeToString(it) },
                    savedAt = now,
                    updatedAt = now,
                ),
            )
        }

        collectionIds.forEach { collectionId ->
            dao.addRecipeToCollection(RecipeCollectionCrossRef(recipeId = recipeId, collectionId = collectionId))
        }
        return recipeId
    }

    suspend fun updateRecipeNotes(recipeId: Long, notes: String) {
        dao.updateRecipeNotes(recipeId, notes.trim(), System.currentTimeMillis())
    }

    suspend fun deleteRecipe(recipeId: Long) {
        val existing = dao.findRecipeById(recipeId)
        if (existing != null) {
            syncStore.recordDeletedRecipe(existing.sourceUrl, System.currentTimeMillis())
        }
        dao.deleteRecipe(recipeId)
    }

    suspend fun createCollection(name: String, accentIndex: Int = 0): Result<Long> {
        val cleaned = name.trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Collection name cannot be empty."))
        }
        val existing = dao.findCollectionByName(cleaned)
        if (existing != null) {
            return Result.failure(IllegalArgumentException("A collection named \"$cleaned\" already exists."))
        }
        val now = System.currentTimeMillis()
        syncStore.clearDeletedCollection(cleaned)
        val id = dao.insertCollection(
            CollectionEntity(
                name = cleaned,
                accentIndex = accentIndex,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return Result.success(id)
    }

    suspend fun renameCollection(collectionId: Long, newName: String, accentIndex: Int): Result<Unit> {
        val cleaned = newName.trim()
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Collection name cannot be empty."))
        }
        val existing = dao.findCollectionByName(cleaned)
        if (existing != null && existing.id != collectionId) {
            return Result.failure(IllegalArgumentException("A collection named \"$cleaned\" already exists."))
        }
        val current = dao.findCollectionById(collectionId)
        val now = System.currentTimeMillis()
        if (current != null && !current.name.equals(cleaned, ignoreCase = true)) {
            syncStore.recordDeletedCollection(current.name, now)
        }
        syncStore.clearDeletedCollection(cleaned)
        dao.updateCollection(collectionId, cleaned, accentIndex, now)
        return Result.success(Unit)
    }

    suspend fun deleteCollection(collectionId: Long) {
        val existing = dao.findCollectionById(collectionId)
        if (existing != null) {
            syncStore.recordDeletedCollection(existing.name, System.currentTimeMillis())
        }
        dao.deleteCollection(collectionId)
    }

    suspend fun setRecipeCollectionMembership(
        recipeId: Long,
        collectionId: Long,
        included: Boolean,
    ) {
        if (included) {
            dao.addRecipeToCollection(RecipeCollectionCrossRef(recipeId = recipeId, collectionId = collectionId))
        } else {
            dao.removeRecipeFromCollection(recipeId = recipeId, collectionId = collectionId)
        }
        // Touch recipe timestamp so membership edits propagate in LAN sync
        dao.findRecipeById(recipeId)?.let { recipe ->
            dao.updateRecipe(recipe.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun exportLibraryToJson(): String {
        val payload = buildExportPayload()
        return json.encodeToString(payload)
    }

    suspend fun buildExportPayload(): LibraryExportPayload {
        val recipesWithCols = dao.getAllRecipesWithCollections()
        val allCollections = dao.getAllCollections()

        val recipeDtos = recipesWithCols.map { it.recipe.toTransferDto() }
        val collectionDtos = allCollections.map { it.toTransferDto() }
        val memberships = recipesWithCols.flatMap { rwc ->
            rwc.collections.map { col ->
                MembershipTransferDto(
                    recipeSourceUrl = rwc.recipe.sourceUrl,
                    collectionName = col.name,
                )
            }
        }

        return LibraryExportPayload(
            exportedAt = System.currentTimeMillis(),
            recipes = recipeDtos,
            collections = collectionDtos,
            memberships = memberships,
        )
    }

    suspend fun importLibraryFromJson(rawJson: String): Result<ImportSummary> {
        val payload = runCatching {
            json.decodeFromString<LibraryExportPayload>(rawJson)
        }.getOrElse { err ->
            return Result.failure(
                IllegalArgumentException("Invalid Sift JSON backup file: ${err.localizedMessage ?: "parse error"}"),
            )
        }

        if (payload.recipes.isEmpty() && payload.collections.isEmpty()) {
            return Result.failure(IllegalArgumentException("This JSON file does not contain any recipes or collections."))
        }

        var recipesImported = 0
        var recipesUpdated = 0
        var collectionsImported = 0
        val now = System.currentTimeMillis()

        // 1. Merge collections by case-insensitive name
        val collectionIdsByKey = mutableMapOf<String, Long>()
        dao.getAllCollections().forEach { col ->
            collectionIdsByKey[col.name.trim().lowercase()] = col.id
        }

        for (dto in payload.collections) {
            val cleanedName = dto.name.trim()
            if (cleanedName.isBlank()) continue
            val key = cleanedName.lowercase()
            syncStore.clearDeletedCollection(cleanedName)
            val existingId = collectionIdsByKey[key]
            if (existingId == null) {
                val createdAt = dto.createdAt.takeIf { it > 0L } ?: now
                val updatedAt = dto.updatedAt.takeIf { it > 0L } ?: createdAt
                val newId = dao.insertCollection(
                    CollectionEntity(
                        name = cleanedName,
                        accentIndex = dto.accentIndex,
                        createdAt = createdAt,
                        updatedAt = updatedAt,
                    ),
                )
                collectionIdsByKey[key] = newId
                collectionsImported++
            }
        }

        // 2. Merge recipes by sourceUrl
        val recipeIdsByUrl = mutableMapOf<String, Long>()
        for (dto in payload.recipes) {
            val url = dto.sourceUrl.trim()
            val title = dto.title.trim()
            if (url.isBlank() || title.isBlank()) continue

            syncStore.clearDeletedRecipe(url)
            val existing = dao.findRecipeByUrl(url)
            val savedAt = dto.savedAt.takeIf { it > 0L } ?: now
            val updatedAt = dto.updatedAt.takeIf { it > 0L } ?: savedAt

            if (existing == null) {
                val id = dao.insertRecipe(dto.toEntity(savedAt = savedAt, updatedAt = updatedAt))
                recipeIdsByUrl[url] = id
                recipesImported++
            } else {
                // Keep newer fields when importing; merge non-blank notes if local notes are blank
                val mergedNotes = if (dto.notes.isNotBlank() && (updatedAt >= existing.updatedAt || existing.notes.isBlank())) {
                    dto.notes
                } else {
                    existing.notes
                }
                if (updatedAt >= existing.updatedAt) {
                    dao.updateRecipe(
                        dto.toEntity(
                            id = existing.id,
                            savedAt = existing.savedAt,
                            updatedAt = maxOf(updatedAt, now),
                            notesOverride = mergedNotes,
                        ),
                    )
                    recipesUpdated++
                }
                recipeIdsByUrl[url] = existing.id
            }
        }

        // Also map existing local recipes that may be referenced by memberships
        dao.getAllRecipesWithCollections().forEach { rwc ->
            recipeIdsByUrl.putIfAbsent(rwc.recipe.sourceUrl, rwc.recipe.id)
        }

        // 3. Merge memberships
        for (membership in payload.memberships) {
            val recipeId = recipeIdsByUrl[membership.recipeSourceUrl.trim()] ?: continue
            val colKey = membership.collectionName.trim().lowercase()
            var collectionId = collectionIdsByKey[colKey]
            if (collectionId == null && membership.collectionName.isNotBlank()) {
                val newName = membership.collectionName.trim()
                collectionId = dao.insertCollection(
                    CollectionEntity(
                        name = newName,
                        accentIndex = collectionIdsByKey.size % 6,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                collectionIdsByKey[colKey] = collectionId
                collectionsImported++
            }
            if (collectionId != null) {
                dao.addRecipeToCollection(RecipeCollectionCrossRef(recipeId = recipeId, collectionId = collectionId))
            }
        }

        return Result.success(
            ImportSummary(
                recipesImported = recipesImported,
                recipesUpdated = recipesUpdated,
                collectionsImported = collectionsImported,
            ),
        )
    }

    suspend fun buildSyncRequest(): SyncRequestPayload {
        val export = buildExportPayload()
        return SyncRequestPayload(
            clientTime = System.currentTimeMillis(),
            recipes = export.recipes,
            collections = export.collections,
            memberships = export.memberships,
            deletedRecipeUrls = syncStore.loadDeletedRecipeUrls(),
            deletedCollectionNames = syncStore.loadDeletedCollectionNames(),
        )
    }

    suspend fun applySyncResponse(response: SyncResponsePayload): SyncSummary {
        // 1. Apply remote tombstones first
        response.deletedRecipeUrls.forEach { (url, deletedAt) ->
            val local = dao.findRecipeByUrl(url)
            if (local != null && deletedAt >= local.updatedAt) {
                dao.deleteRecipeByUrl(url)
            }
        }
        response.deletedCollectionNames.forEach { (nameKey, deletedAt) ->
            val local = dao.findCollectionByName(nameKey)
            if (local != null && deletedAt >= local.updatedAt) {
                dao.deleteCollection(local.id)
            }
        }

        // 2. Upsert canonical collections from server
        val collectionIdsByKey = mutableMapOf<String, Long>()
        dao.getAllCollections().forEach { col ->
            collectionIdsByKey[col.name.trim().lowercase()] = col.id
        }

        for (dto in response.collections) {
            val cleanedName = dto.name.trim()
            if (cleanedName.isBlank()) continue
            val key = cleanedName.lowercase()
            val existing = dao.findCollectionByName(cleanedName)
            val id = if (existing == null) {
                dao.insertCollection(
                    CollectionEntity(
                        name = cleanedName,
                        accentIndex = dto.accentIndex,
                        createdAt = dto.createdAt,
                        updatedAt = dto.updatedAt,
                    ),
                )
            } else {
                if (dto.updatedAt >= existing.updatedAt) {
                    dao.updateCollection(existing.id, cleanedName, dto.accentIndex, dto.updatedAt)
                }
                existing.id
            }
            collectionIdsByKey[key] = id
        }

        // 3. Upsert canonical recipes from server
        val recipeIdsByUrl = mutableMapOf<String, Long>()
        for (dto in response.recipes) {
            val url = dto.sourceUrl.trim()
            if (url.isBlank()) continue
            val existing = dao.findRecipeByUrl(url)
            val id = if (existing == null) {
                dao.insertRecipe(dto.toEntity(savedAt = dto.savedAt, updatedAt = dto.updatedAt))
            } else {
                if (dto.updatedAt >= existing.updatedAt) {
                    dao.updateRecipe(
                        dto.toEntity(
                            id = existing.id,
                            savedAt = dto.savedAt.takeIf { it > 0L } ?: existing.savedAt,
                            updatedAt = dto.updatedAt,
                        ),
                    )
                }
                existing.id
            }
            recipeIdsByUrl[url] = id
        }

        // 4. Reconcile memberships to match canonical server state
        dao.clearAllMemberships()
        for (membership in response.memberships) {
            val recipeId = recipeIdsByUrl[membership.recipeSourceUrl.trim()] ?: continue
            val collectionId = collectionIdsByKey[membership.collectionName.trim().lowercase()] ?: continue
            dao.addRecipeToCollection(RecipeCollectionCrossRef(recipeId = recipeId, collectionId = collectionId))
        }

        // 5. Store merged tombstones and last sync timestamp
        syncStore.replaceDeletedRecipes(response.deletedRecipeUrls)
        syncStore.replaceDeletedCollections(response.deletedCollectionNames)
        val syncedAt = response.serverTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        syncStore.saveLastSyncedAt(syncedAt)

        return SyncSummary(
            totalRecipes = response.recipes.size,
            totalCollections = response.collections.size,
            syncedAt = syncedAt,
        )
    }

    private fun RecipeTransferDto.toEntity(
        id: Long = 0L,
        savedAt: Long = this.savedAt,
        updatedAt: Long = this.updatedAt,
        notesOverride: String? = null,
    ): RecipeEntity = RecipeEntity(
        id = id,
        sourceUrl = sourceUrl.trim(),
        sourceDomain = sourceDomain.trim(),
        title = title.trim(),
        description = description,
        author = author,
        imageUrl = imageUrl,
        prepTimeMinutes = prepTimeMinutes,
        cookTimeMinutes = cookTimeMinutes,
        totalTimeMinutes = totalTimeMinutes,
        servings = servings,
        ingredientsJson = json.encodeToString(ingredients),
        instructionSectionsJson = json.encodeToString(instructionSections),
        nutritionJson = nutrition?.takeIf { it.hasAnyData() }?.let { json.encodeToString(it) },
        notes = notesOverride ?: notes,
        savedAt = savedAt,
        updatedAt = updatedAt,
    )

    private fun RecipeEntity.toTransferDto(): RecipeTransferDto = RecipeTransferDto(
        sourceUrl = sourceUrl,
        sourceDomain = sourceDomain,
        title = title,
        description = description,
        author = author,
        imageUrl = imageUrl,
        prepTimeMinutes = prepTimeMinutes,
        cookTimeMinutes = cookTimeMinutes,
        totalTimeMinutes = totalTimeMinutes,
        servings = servings,
        ingredients = runCatching { json.decodeFromString<List<String>>(ingredientsJson) }.getOrDefault(emptyList()),
        instructionSections = runCatching {
            json.decodeFromString<List<InstructionSection>>(instructionSectionsJson)
        }.getOrDefault(emptyList()),
        nutrition = nutritionJson?.let { raw ->
            runCatching { json.decodeFromString<NutritionInfo>(raw) }.getOrNull()
        },
        notes = notes,
        savedAt = savedAt,
        updatedAt = updatedAt,
    )

    private fun CollectionEntity.toTransferDto(): CollectionTransferDto = CollectionTransferDto(
        name = name,
        accentIndex = accentIndex,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun RecipeWithCollections.toDomain(): Recipe =
        recipe.toDomain(collections.mapTo(mutableSetOf()) { it.id })

    private fun RecipeEntity.toDomain(collectionIds: Set<Long>): Recipe =
        Recipe(
            id = id,
            sourceUrl = sourceUrl,
            sourceDomain = sourceDomain,
            title = title,
            description = description,
            author = author,
            imageUrl = imageUrl,
            prepTimeMinutes = prepTimeMinutes,
            cookTimeMinutes = cookTimeMinutes,
            totalTimeMinutes = totalTimeMinutes,
            servings = servings,
            ingredients = runCatching { json.decodeFromString<List<String>>(ingredientsJson) }.getOrDefault(emptyList()),
            instructionSections = runCatching {
                json.decodeFromString<List<InstructionSection>>(instructionSectionsJson)
            }.getOrDefault(emptyList()),
            nutrition = nutritionJson?.let { raw ->
                runCatching { json.decodeFromString<NutritionInfo>(raw) }.getOrNull()
            },
            notes = notes,
            savedAt = savedAt,
            collectionIds = collectionIds,
        )

    private fun CollectionWithRecipes.toDomain(): RecipeCollection =
        RecipeCollection(
            id = collection.id,
            name = collection.name,
            accentIndex = collection.accentIndex,
            createdAt = collection.createdAt,
            recipeCount = recipes.size,
            coverImageUrls = recipes
                .sortedByDescending { it.savedAt }
                .mapNotNull { it.imageUrl?.takeIf { url -> url.isNotBlank() } }
                .take(4),
        )
}

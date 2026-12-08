package com.sift.recipes.data

import com.sift.recipes.data.local.CollectionEntity
import com.sift.recipes.data.local.CollectionWithRecipes
import com.sift.recipes.data.local.RecipeCollectionCrossRef
import com.sift.recipes.data.local.RecipeEntity
import com.sift.recipes.data.local.RecipeWithCollections
import com.sift.recipes.data.local.SiftDao
import com.sift.recipes.domain.model.CollectionTransferDto
import com.sift.recipes.domain.model.ExtractedRecipe
import com.sift.recipes.domain.model.InstructionSection
import com.sift.recipes.domain.model.MembershipTransferDto
import com.sift.recipes.domain.model.RecipeTransferDto
import com.sift.recipes.domain.model.SyncResponsePayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiftRepositoryTest {

    @Test
    fun savesRecipesAndManagesCustomCollections() = runTest {
        val fakeDao = FakeSiftDao()
        val repository = SiftRepository(fakeDao, InMemorySyncStore())

        val dinnerId = repository.createCollection("Weeknight Dinners", accentIndex = 0).getOrThrow()
        val drinksId = repository.createCollection("Cocktails", accentIndex = 2).getOrThrow()

        val dupResult = repository.createCollection("weeknight dinners", accentIndex = 1)
        assertTrue(dupResult.isFailure)

        val recipeId = repository.saveExtractedRecipe(
            extracted = ExtractedRecipe(
                sourceUrl = "https://www.gohealthyeverafter.com/easy-healthy-sesame-chicken-stir-fry/",
                sourceDomain = "gohealthyeverafter.com",
                title = "Sesame Chicken Stir-Fry",
                ingredients = listOf("500g chicken", "2 tbsp soy sauce"),
                instructionSections = listOf(InstructionSection("Cook", listOf("Stir fry until done."))),
            ),
            collectionIds = setOf(dinnerId),
        )

        val savedRecipes = repository.observeAllRecipes().first()
        assertEquals(1, savedRecipes.size)
        assertEquals(setOf(dinnerId), savedRecipes.first().collectionIds)

        repository.setRecipeCollectionMembership(recipeId, drinksId, included = true)
        assertEquals(setOf(dinnerId, drinksId), repository.observeRecipe(recipeId).first()?.collectionIds)

        repository.deleteCollection(dinnerId)
        val afterDelete = repository.observeRecipe(recipeId).first()
        assertEquals("Sesame Chicken Stir-Fry", afterDelete?.title)
        assertEquals(setOf(drinksId), afterDelete?.collectionIds)
    }

    @Test
    fun exportsAndImportsLibraryJsonWithoutDuplicates() = runTest {
        val sourceRepo = SiftRepository(FakeSiftDao(), InMemorySyncStore())
        val colId = sourceRepo.createCollection("Weeknight Dinners", accentIndex = 3).getOrThrow()
        val rId = sourceRepo.saveExtractedRecipe(
            extracted = ExtractedRecipe(
                sourceUrl = "https://www.gohealthyeverafter.com/easy-healthy-sesame-chicken-stir-fry/",
                sourceDomain = "gohealthyeverafter.com",
                title = "Sesame Chicken Stir-Fry",
                prepTimeMinutes = 5,
                cookTimeMinutes = 15,
                totalTimeMinutes = 40,
                servings = "3 servings",
                ingredients = listOf("500g chicken", "2 tsp baking soda"),
                instructionSections = listOf(InstructionSection("Prep", listOf("Soak chicken."))),
            ),
            collectionIds = setOf(colId),
        )
        sourceRepo.updateRecipeNotes(rId, "Add extra garlic next time.")

        val exportedJson = sourceRepo.exportLibraryToJson()
        assertTrue(exportedJson.contains("sift-recipes-backup"))
        assertTrue(exportedJson.contains("Add extra garlic next time."))

        // Import into a brand new device repository
        val targetRepo = SiftRepository(FakeSiftDao(), InMemorySyncStore())
        val summary1 = targetRepo.importLibraryFromJson(exportedJson).getOrThrow()
        assertEquals(1, summary1.recipesImported)
        assertEquals(1, summary1.collectionsImported)

        val importedRecipes = targetRepo.observeAllRecipes().first()
        val importedCollections = targetRepo.observeAllCollections().first()
        assertEquals(1, importedRecipes.size)
        assertEquals("Add extra garlic next time.", importedRecipes.first().notes)
        assertEquals(1, importedCollections.size)
        assertEquals("Weeknight Dinners", importedCollections.first().name)
        assertEquals(3, importedCollections.first().accentIndex)
        assertEquals(setOf(importedCollections.first().id), importedRecipes.first().collectionIds)

        // Importing the same backup a second time must not duplicate
        val summary2 = targetRepo.importLibraryFromJson(exportedJson).getOrThrow()
        assertEquals(0, summary2.recipesImported)
        assertEquals(0, summary2.collectionsImported)
        assertEquals(1, targetRepo.observeAllRecipes().first().size)
        assertEquals(1, targetRepo.observeAllCollections().first().size)
    }

    @Test
    fun appliesLanSyncResponseAndRespectsTombstones() = runTest {
        val syncStore = InMemorySyncStore()
        val repo = SiftRepository(FakeSiftDao(), syncStore)

        val localId = repo.saveExtractedRecipe(
            extracted = ExtractedRecipe(
                sourceUrl = "https://example.com/old-recipe",
                sourceDomain = "example.com",
                title = "Old Recipe",
                ingredients = listOf("1 cup flour"),
                instructionSections = listOf(InstructionSection(null, listOf("Mix."))),
            ),
        )
        assertEquals(1, repo.observeAllRecipes().first().size)

        val futureTs = System.currentTimeMillis() + 60_000L
        val response = SyncResponsePayload(
            serverTime = futureTs,
            recipes = listOf(
                RecipeTransferDto(
                    sourceUrl = "https://www.acouplecooks.com/apple-cider-margarita/",
                    sourceDomain = "acouplecooks.com",
                    title = "Apple Cider Margarita",
                    ingredients = listOf("2 oz tequila", "2 oz apple cider"),
                    instructionSections = listOf(InstructionSection(null, listOf("Shake with ice."))),
                    savedAt = futureTs,
                    updatedAt = futureTs,
                ),
            ),
            collections = listOf(
                CollectionTransferDto(
                    name = "Cocktails",
                    accentIndex = 2,
                    createdAt = futureTs,
                    updatedAt = futureTs,
                ),
            ),
            memberships = listOf(
                MembershipTransferDto(
                    recipeSourceUrl = "https://www.acouplecooks.com/apple-cider-margarita/",
                    collectionName = "Cocktails",
                ),
            ),
            deletedRecipeUrls = mapOf("https://example.com/old-recipe" to futureTs),
        )

        val summary = repo.applySyncResponse(response)
        assertEquals(1, summary.totalRecipes)
        assertEquals(1, summary.totalCollections)

        // Old recipe deleted by remote tombstone; new recipe & collection synced
        assertNull(repo.observeRecipe(localId).first())
        val syncedRecipes = repo.observeAllRecipes().first()
        assertEquals(1, syncedRecipes.size)
        assertEquals("Apple Cider Margarita", syncedRecipes.first().title)
        assertEquals(1, syncedRecipes.first().collectionIds.size)
        assertEquals(futureTs, syncStore.loadConfig().lastSyncedAt)
    }

    @Test
    fun normalizesLanServerUrls() {
        assertEquals("http://192.168.1.42:8765", LanSyncClient.normalizeBaseUrl("192.168.1.42:8765"))
        assertEquals("http://10.0.2.2:8765", LanSyncClient.normalizeBaseUrl("http://10.0.2.2:8765/"))
        assertEquals("https://sift.home.lan", LanSyncClient.normalizeBaseUrl("  https://sift.home.lan/// "))
        assertNull(LanSyncClient.normalizeBaseUrl("   "))
        assertNull(LanSyncClient.normalizeBaseUrl("not a url with spaces"))
    }

    private class FakeSiftDao : SiftDao {
        private var nextRecipeId = 1L
        private var nextCollectionId = 1L
        private val recipes = MutableStateFlow<List<RecipeEntity>>(emptyList())
        private val collections = MutableStateFlow<List<CollectionEntity>>(emptyList())
        private val crossRefs = MutableStateFlow<Set<RecipeCollectionCrossRef>>(emptySet())

        override fun observeAllRecipesWithCollections(): Flow<List<RecipeWithCollections>> =
            recipes.map { buildRecipesWithCollections(it) }

        override suspend fun getAllRecipesWithCollections(): List<RecipeWithCollections> =
            buildRecipesWithCollections(recipes.value)

        private fun buildRecipesWithCollections(list: List<RecipeEntity>): List<RecipeWithCollections> =
            list.sortedByDescending { it.savedAt }.map { r ->
                val colIds = crossRefs.value.filter { it.recipeId == r.id }.map { it.collectionId }.toSet()
                RecipeWithCollections(r, collections.value.filter { it.id in colIds })
            }

        override fun observeRecipeWithCollections(recipeId: Long): Flow<RecipeWithCollections?> =
            observeAllRecipesWithCollections().map { list -> list.firstOrNull { it.recipe.id == recipeId } }

        override suspend fun findRecipeById(recipeId: Long): RecipeEntity? =
            recipes.value.firstOrNull { it.id == recipeId }

        override suspend fun findRecipeByUrl(sourceUrl: String): RecipeEntity? =
            recipes.value.firstOrNull { it.sourceUrl == sourceUrl }

        override suspend fun insertRecipe(recipe: RecipeEntity): Long {
            val id = nextRecipeId++
            recipes.value = recipes.value + recipe.copy(id = id)
            return id
        }

        override suspend fun updateRecipe(recipe: RecipeEntity) {
            recipes.value = recipes.value.map { if (it.id == recipe.id) recipe else it }
        }

        override suspend fun updateRecipeNotes(recipeId: Long, notes: String, updatedAt: Long) {
            recipes.value = recipes.value.map {
                if (it.id == recipeId) it.copy(notes = notes, updatedAt = updatedAt) else it
            }
        }

        override suspend fun deleteRecipe(recipeId: Long) {
            recipes.value = recipes.value.filterNot { it.id == recipeId }
            crossRefs.value = crossRefs.value.filterNot { it.recipeId == recipeId }.toSet()
        }

        override suspend fun deleteRecipeByUrl(sourceUrl: String) {
            val ids = recipes.value.filter { it.sourceUrl == sourceUrl }.map { it.id }.toSet()
            recipes.value = recipes.value.filterNot { it.sourceUrl == sourceUrl }
            crossRefs.value = crossRefs.value.filterNot { it.recipeId in ids }.toSet()
        }

        override fun observeAllCollectionsWithRecipes(): Flow<List<CollectionWithRecipes>> =
            collections.map { list ->
                list.sortedBy { it.name.lowercase() }.map { c ->
                    val rIds = crossRefs.value.filter { it.collectionId == c.id }.map { it.recipeId }.toSet()
                    CollectionWithRecipes(c, recipes.value.filter { it.id in rIds })
                }
            }

        override suspend fun getAllCollections(): List<CollectionEntity> =
            collections.value.sortedBy { it.name.lowercase() }

        override fun observeCollectionWithRecipes(collectionId: Long): Flow<CollectionWithRecipes?> =
            observeAllCollectionsWithRecipes().map { list -> list.firstOrNull { it.collection.id == collectionId } }

        override suspend fun findCollectionById(collectionId: Long): CollectionEntity? =
            collections.value.firstOrNull { it.id == collectionId }

        override suspend fun findCollectionByName(name: String): CollectionEntity? =
            collections.value.firstOrNull { it.name.equals(name, ignoreCase = true) }

        override suspend fun insertCollection(collection: CollectionEntity): Long {
            val id = nextCollectionId++
            collections.value = collections.value + collection.copy(id = id)
            return id
        }

        override suspend fun updateCollection(collectionId: Long, name: String, accentIndex: Int, updatedAt: Long) {
            collections.value = collections.value.map {
                if (it.id == collectionId) it.copy(name = name, accentIndex = accentIndex, updatedAt = updatedAt) else it
            }
        }

        override suspend fun deleteCollection(collectionId: Long) {
            collections.value = collections.value.filterNot { it.id == collectionId }
            crossRefs.value = crossRefs.value.filterNot { it.collectionId == collectionId }.toSet()
        }

        override suspend fun addRecipeToCollection(crossRef: RecipeCollectionCrossRef) {
            crossRefs.value = crossRefs.value + crossRef
        }

        override suspend fun removeRecipeFromCollection(recipeId: Long, collectionId: Long) {
            crossRefs.value = crossRefs.value.filterNot {
                it.recipeId == recipeId && it.collectionId == collectionId
            }.toSet()
        }

        override suspend fun clearCollectionsForRecipe(recipeId: Long) {
            crossRefs.value = crossRefs.value.filterNot { it.recipeId == recipeId }.toSet()
        }

        override suspend fun clearAllMemberships() {
            crossRefs.value = emptySet()
        }
    }
}

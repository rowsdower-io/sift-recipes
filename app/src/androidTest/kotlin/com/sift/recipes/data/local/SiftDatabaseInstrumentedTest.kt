package com.sift.recipes.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sift.recipes.data.SiftRepository
import com.sift.recipes.domain.model.ExtractedRecipe
import com.sift.recipes.domain.model.InstructionSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiftDatabaseInstrumentedTest {

    private lateinit var db: SiftDatabase
    private lateinit var repository: SiftRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SiftDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = SiftRepository(db.siftDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun persistsRecipesAndCollectionsAcrossQueries() = runTest {
        val colId = repository.createCollection("Weeknight Dinners", accentIndex = 1).getOrThrow()
        val recipeId = repository.saveExtractedRecipe(
            extracted = ExtractedRecipe(
                sourceUrl = "https://www.gohealthyeverafter.com/easy-healthy-sesame-chicken-stir-fry/",
                sourceDomain = "gohealthyeverafter.com",
                title = "Sweet and spicy sesame chicken stir fry recipe",
                ingredients = listOf("500g chicken", "2 tsp baking soda"),
                instructionSections = listOf(InstructionSection("Cook", listOf("Stir fry on high heat."))),
            ),
            collectionIds = setOf(colId),
        )

        val fetched = repository.observeRecipe(recipeId).first()
        assertEquals("Sweet and spicy sesame chicken stir fry recipe", fetched?.title)
        assertEquals(setOf(colId), fetched?.collectionIds)

        val collectionWithRecipes = repository.observeCollectionRecipes(colId).first()
        assertEquals("Weeknight Dinners", collectionWithRecipes?.first?.name)
        assertEquals(1, collectionWithRecipes?.second?.size)
    }
}

package com.sift.recipes.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class InstructionSection(
    val title: String? = null,
    val steps: List<String> = emptyList(),
)

@Serializable
data class NutritionInfo(
    val calories: String? = null,
    val protein: String? = null,
    val carbohydrates: String? = null,
    val fat: String? = null,
    val fiber: String? = null,
    val sugar: String? = null,
    val sodium: String? = null,
    val servingSize: String? = null,
) {
    fun hasAnyData(): Boolean =
        listOf(calories, protein, carbohydrates, fat, fiber, sugar, sodium, servingSize)
            .any { !it.isNullOrBlank() }
}

data class ExtractedRecipe(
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
    val ingredients: List<String>,
    val instructionSections: List<InstructionSection>,
    val nutrition: NutritionInfo? = null,
    val extractionSource: ExtractionSource = ExtractionSource.JSON_LD,
)

enum class ExtractionSource {
    JSON_LD,
    MICRODATA,
    RECIPE_CARD_DOM,
    HEURISTIC_DOM,
}

sealed class ExtractionResult {
    data class Success(val recipe: ExtractedRecipe) : ExtractionResult()
    data class BrowserVerificationRequired(
        val url: String,
        val reason: String,
    ) : ExtractionResult()

    data class Error(
        val message: String,
        val canRetryInBrowser: Boolean = true,
    ) : ExtractionResult()
}

data class Recipe(
    val id: Long = 0L,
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
    val ingredients: List<String>,
    val instructionSections: List<InstructionSection>,
    val nutrition: NutritionInfo?,
    val notes: String = "",
    val savedAt: Long,
    val collectionIds: Set<Long> = emptySet(),
) {
    val totalStepCount: Int
        get() = instructionSections.sumOf { it.steps.size }
}

data class RecipeCollection(
    val id: Long = 0L,
    val name: String,
    val accentIndex: Int = 0,
    val createdAt: Long = 0L,
    val recipeCount: Int = 0,
    val coverImageUrls: List<String> = emptyList(),
)

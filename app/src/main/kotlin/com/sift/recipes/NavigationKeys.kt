package com.sift.recipes

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute : NavKey

@Serializable
data class RecipeDetailRoute(val recipeId: Long) : NavKey

@Serializable
data class CollectionDetailRoute(val collectionId: Long) : NavKey

@Serializable
data class BrowserExtractRoute(val url: String) : NavKey

@Serializable
data object SettingsRoute : NavKey

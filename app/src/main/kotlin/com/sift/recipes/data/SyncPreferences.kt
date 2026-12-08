package com.sift.recipes.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class SyncConfig(
    val serverUrl: String = "",
    val autoSyncOnLaunch: Boolean = false,
    val lastSyncedAt: Long? = null,
)

interface SyncStore {
    fun loadConfig(): SyncConfig
    fun saveServerUrl(url: String)
    fun saveAutoSyncOnLaunch(enabled: Boolean)
    fun saveLastSyncedAt(timestamp: Long)
    fun loadDeletedRecipeUrls(): Map<String, Long>
    fun recordDeletedRecipe(sourceUrl: String, deletedAt: Long)
    fun clearDeletedRecipe(sourceUrl: String)
    fun replaceDeletedRecipes(map: Map<String, Long>)
    fun loadDeletedCollectionNames(): Map<String, Long>
    fun recordDeletedCollection(name: String, deletedAt: Long)
    fun clearDeletedCollection(name: String)
    fun replaceDeletedCollections(map: Map<String, Long>)
}

class InMemorySyncStore : SyncStore {
    private var config = SyncConfig()
    private val deletedRecipes = mutableMapOf<String, Long>()
    private val deletedCollections = mutableMapOf<String, Long>()

    override fun loadConfig(): SyncConfig = config
    override fun saveServerUrl(url: String) {
        config = config.copy(serverUrl = url.trim())
    }

    override fun saveAutoSyncOnLaunch(enabled: Boolean) {
        config = config.copy(autoSyncOnLaunch = enabled)
    }

    override fun saveLastSyncedAt(timestamp: Long) {
        config = config.copy(lastSyncedAt = timestamp)
    }

    override fun loadDeletedRecipeUrls(): Map<String, Long> = deletedRecipes.toMap()
    override fun recordDeletedRecipe(sourceUrl: String, deletedAt: Long) {
        deletedRecipes[sourceUrl] = deletedAt
    }

    override fun clearDeletedRecipe(sourceUrl: String) {
        deletedRecipes.remove(sourceUrl)
    }

    override fun replaceDeletedRecipes(map: Map<String, Long>) {
        deletedRecipes.clear()
        deletedRecipes.putAll(map)
    }

    override fun loadDeletedCollectionNames(): Map<String, Long> = deletedCollections.toMap()
    override fun recordDeletedCollection(name: String, deletedAt: Long) {
        deletedCollections[name.trim().lowercase()] = deletedAt
    }

    override fun clearDeletedCollection(name: String) {
        deletedCollections.remove(name.trim().lowercase())
    }

    override fun replaceDeletedCollections(map: Map<String, Long>) {
        deletedCollections.clear()
        map.forEach { (k, v) -> deletedCollections[k.trim().lowercase()] = v }
    }
}

class SharedPrefsSyncStore(
    context: Context,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : SyncStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadConfig(): SyncConfig {
        val last = prefs.getLong(KEY_LAST_SYNCED, 0L).takeIf { it > 0L }
        return SyncConfig(
            serverUrl = prefs.getString(KEY_SERVER_URL, "").orEmpty(),
            autoSyncOnLaunch = prefs.getBoolean(KEY_AUTO_SYNC, false),
            lastSyncedAt = last,
        )
    }

    override fun saveServerUrl(url: String) {
        prefs.edit { putString(KEY_SERVER_URL, url.trim()) }
    }

    override fun saveAutoSyncOnLaunch(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_SYNC, enabled) }
    }

    override fun saveLastSyncedAt(timestamp: Long) {
        prefs.edit { putLong(KEY_LAST_SYNCED, timestamp) }
    }

    override fun loadDeletedRecipeUrls(): Map<String, Long> = readMap(KEY_DELETED_RECIPES)

    override fun recordDeletedRecipe(sourceUrl: String, deletedAt: Long) {
        val updated = loadDeletedRecipeUrls().toMutableMap()
        updated[sourceUrl] = deletedAt
        writeMap(KEY_DELETED_RECIPES, updated)
    }

    override fun clearDeletedRecipe(sourceUrl: String) {
        val updated = loadDeletedRecipeUrls().toMutableMap()
        if (updated.remove(sourceUrl) != null) {
            writeMap(KEY_DELETED_RECIPES, updated)
        }
    }

    override fun replaceDeletedRecipes(map: Map<String, Long>) {
        writeMap(KEY_DELETED_RECIPES, map)
    }

    override fun loadDeletedCollectionNames(): Map<String, Long> = readMap(KEY_DELETED_COLLECTIONS)

    override fun recordDeletedCollection(name: String, deletedAt: Long) {
        val updated = loadDeletedCollectionNames().toMutableMap()
        updated[name.trim().lowercase()] = deletedAt
        writeMap(KEY_DELETED_COLLECTIONS, updated)
    }

    override fun clearDeletedCollection(name: String) {
        val updated = loadDeletedCollectionNames().toMutableMap()
        if (updated.remove(name.trim().lowercase()) != null) {
            writeMap(KEY_DELETED_COLLECTIONS, updated)
        }
    }

    override fun replaceDeletedCollections(map: Map<String, Long>) {
        val normalized = map.entries.associate { (k, v) -> k.trim().lowercase() to v }
        writeMap(KEY_DELETED_COLLECTIONS, normalized)
    }

    private fun readMap(key: String): Map<String, Long> {
        val raw = prefs.getString(key, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())
    }

    private fun writeMap(key: String, map: Map<String, Long>) {
        prefs.edit { putString(key, json.encodeToString(map)) }
    }

    companion object {
        private const val PREFS_NAME = "sift_sync_preferences"
        private const val KEY_SERVER_URL = "lan_server_url"
        private const val KEY_AUTO_SYNC = "auto_sync_on_launch"
        private const val KEY_LAST_SYNCED = "last_synced_at"
        private const val KEY_DELETED_RECIPES = "deleted_recipe_urls"
        private const val KEY_DELETED_COLLECTIONS = "deleted_collection_names"
    }
}

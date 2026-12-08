package com.sift.recipes.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sift.recipes.data.AppThemeMode
import com.sift.recipes.data.LanSyncClient
import com.sift.recipes.data.SiftRepository
import com.sift.recipes.data.SyncConfig
import com.sift.recipes.data.SyncStore
import com.sift.recipes.data.ThemeStore
import com.sift.recipes.domain.model.ExtractedRecipe
import com.sift.recipes.domain.model.ExtractionResult
import com.sift.recipes.domain.model.Recipe
import com.sift.recipes.domain.model.RecipeCollection
import com.sift.recipes.extraction.RecipeFetcher
import com.sift.recipes.extraction.RecipeTextCleaner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeTab {
    RECIPES,
    COLLECTIONS,
}

data class ImportUiState(
    val isVisible: Boolean = false,
    val urlInput: String = "",
    val isExtracting: Boolean = false,
    val previewRecipe: ExtractedRecipe? = null,
    val selectedCollectionIds: Set<Long> = emptySet(),
    val errorMessage: String? = null,
    val canRetryInBrowser: Boolean = false,
    val browserVerificationUrl: String? = null,
    val browserVerificationReason: String? = null,
)

data class SyncUiState(
    val serverUrlInput: String = "",
    val autoSyncOnLaunch: Boolean = false,
    val lastSyncedAt: Long? = null,
    val isTestingConnection: Boolean = false,
    val isSyncing: Boolean = false,
    val isTransferBusy: Boolean = false,
    val infoMessage: String? = null,
    val errorMessage: String? = null,
)

class SiftViewModel(
    private val repository: SiftRepository,
    private val fetcher: RecipeFetcher,
    private val themeStore: ThemeStore,
    private val syncStore: SyncStore,
    private val lanSyncClient: LanSyncClient,
) : ViewModel() {

    private val _themeMode = MutableStateFlow(themeStore.loadThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _syncUiState = MutableStateFlow(
        syncStore.loadConfig().let { cfg ->
            SyncUiState(
                serverUrlInput = cfg.serverUrl,
                autoSyncOnLaunch = cfg.autoSyncOnLaunch,
                lastSyncedAt = cfg.lastSyncedAt,
            )
        },
    )
    val syncUiState: StateFlow<SyncUiState> = _syncUiState.asStateFlow()

    private val _selectedTab = MutableStateFlow(HomeTab.RECIPES)
    val selectedTab: StateFlow<HomeTab> = _selectedTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _importState = MutableStateFlow(ImportUiState())
    val importState: StateFlow<ImportUiState> = _importState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val allRecipes: StateFlow<List<Recipe>> = repository.observeAllRecipes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredRecipes: StateFlow<List<Recipe>> = combine(allRecipes, _searchQuery) { recipes, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            recipes
        } else {
            recipes.filter { recipe ->
                recipe.title.lowercase().contains(q) ||
                    recipe.sourceDomain.lowercase().contains(q) ||
                    recipe.ingredients.any { it.lowercase().contains(q) } ||
                    recipe.author?.lowercase()?.contains(q) == true
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<RecipeCollection>> = repository.observeAllCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        val initial = syncStore.loadConfig()
        if (initial.autoSyncOnLaunch && initial.serverUrl.isNotBlank()) {
            syncNow(silent = true)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        themeStore.saveThemeMode(mode)
    }

    fun selectTab(tab: HomeTab) {
        _selectedTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun observeRecipe(recipeId: Long): Flow<Recipe?> = repository.observeRecipe(recipeId)

    fun observeCollectionRecipes(collectionId: Long): Flow<Pair<RecipeCollection, List<Recipe>>?> =
        repository.observeCollectionRecipes(collectionId)

    fun openImportSheet(prefillUrl: String? = null, autoExtract: Boolean = false) {
        val cleaned = prefillUrl?.trim().orEmpty()
        _importState.value = ImportUiState(
            isVisible = true,
            urlInput = cleaned,
        )
        if (autoExtract && cleaned.isNotBlank()) {
            extractFromUrl(cleaned)
        }
    }

    fun dismissImportSheet() {
        _importState.update { it.copy(isVisible = false) }
    }

    fun updateImportUrl(url: String) {
        _importState.update {
            it.copy(
                urlInput = url,
                errorMessage = null,
                browserVerificationUrl = null,
                browserVerificationReason = null,
            )
        }
    }

    fun extractFromUrl(rawUrl: String = _importState.value.urlInput) {
        val url = rawUrl.trim()
        if (url.isBlank()) {
            _importState.update { it.copy(errorMessage = "Paste a recipe link to get started.") }
            return
        }

        _importState.update {
            it.copy(
                isVisible = true,
                urlInput = url,
                isExtracting = true,
                previewRecipe = null,
                errorMessage = null,
                canRetryInBrowser = false,
                browserVerificationUrl = null,
                browserVerificationReason = null,
            )
        }

        viewModelScope.launch {
            applyExtractionResult(fetcher.fetchAndExtract(url))
        }
    }

    fun extractFromBrowserHtml(html: String, url: String) {
        _importState.update {
            it.copy(
                isVisible = true,
                urlInput = url,
                isExtracting = true,
                errorMessage = null,
                browserVerificationUrl = null,
                browserVerificationReason = null,
            )
        }
        viewModelScope.launch {
            applyExtractionResult(fetcher.extractFromHtml(html, url))
        }
    }

    private fun applyExtractionResult(result: ExtractionResult) {
        when (result) {
            is ExtractionResult.Success -> {
                _importState.update {
                    it.copy(
                        isExtracting = false,
                        previewRecipe = result.recipe,
                        errorMessage = null,
                        browserVerificationUrl = null,
                        browserVerificationReason = null,
                    )
                }
            }

            is ExtractionResult.BrowserVerificationRequired -> {
                _importState.update {
                    it.copy(
                        isExtracting = false,
                        previewRecipe = null,
                        errorMessage = null,
                        browserVerificationUrl = result.url,
                        browserVerificationReason = result.reason,
                    )
                }
            }

            is ExtractionResult.Error -> {
                _importState.update {
                    it.copy(
                        isExtracting = false,
                        previewRecipe = null,
                        errorMessage = result.message,
                        canRetryInBrowser = result.canRetryInBrowser,
                    )
                }
            }
        }
    }

    fun toggleImportCollection(collectionId: Long) {
        _importState.update { state ->
            val updated = if (collectionId in state.selectedCollectionIds) {
                state.selectedCollectionIds - collectionId
            } else {
                state.selectedCollectionIds + collectionId
            }
            state.copy(selectedCollectionIds = updated)
        }
    }

    fun savePreviewedRecipe(onSaved: (Long) -> Unit) {
        val state = _importState.value
        val recipe = state.previewRecipe ?: return
        viewModelScope.launch {
            val savedId = repository.saveExtractedRecipe(recipe, state.selectedCollectionIds)
            _importState.value = ImportUiState()
            _statusMessage.value = "Saved \"${recipe.title}\""
            onSaved(savedId)
        }
    }

    fun createCollection(
        name: String,
        accentIndex: Int,
        autoSelectInImport: Boolean = false,
        onResult: (Result<Long>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = repository.createCollection(name, accentIndex)
            result.onSuccess { newId ->
                if (autoSelectInImport) {
                    _importState.update {
                        it.copy(selectedCollectionIds = it.selectedCollectionIds + newId)
                    }
                }
                _statusMessage.value = "Created collection \"${name.trim()}\""
            }
            onResult(result)
        }
    }

    fun renameCollection(
        collectionId: Long,
        newName: String,
        accentIndex: Int,
        onResult: (Result<Unit>) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = repository.renameCollection(collectionId, newName, accentIndex)
            result.onSuccess {
                _statusMessage.value = "Updated collection"
            }
            onResult(result)
        }
    }

    fun deleteCollection(collectionId: Long) {
        viewModelScope.launch {
            repository.deleteCollection(collectionId)
            _statusMessage.value = "Collection removed"
        }
    }

    fun setRecipeCollectionMembership(
        recipeId: Long,
        collectionId: Long,
        included: Boolean,
    ) {
        viewModelScope.launch {
            repository.setRecipeCollectionMembership(recipeId, collectionId, included)
        }
    }

    fun updateRecipeNotes(recipeId: Long, notes: String) {
        viewModelScope.launch {
            repository.updateRecipeNotes(recipeId, notes)
            _statusMessage.value = "Notes saved"
        }
    }

    fun deleteRecipe(recipeId: Long) {
        viewModelScope.launch {
            repository.deleteRecipe(recipeId)
            _statusMessage.value = "Recipe deleted"
        }
    }

    fun updateSyncServerUrl(url: String) {
        syncStore.saveServerUrl(url)
        _syncUiState.update {
            it.copy(
                serverUrlInput = url,
                infoMessage = null,
                errorMessage = null,
            )
        }
    }

    fun setAutoSyncOnLaunch(enabled: Boolean) {
        syncStore.saveAutoSyncOnLaunch(enabled)
        _syncUiState.update { it.copy(autoSyncOnLaunch = enabled) }
    }

    fun testSyncConnection() {
        val url = _syncUiState.value.serverUrlInput.trim()
        if (url.isBlank()) {
            _syncUiState.update { it.copy(errorMessage = "Enter your LAN server URL first.") }
            return
        }
        syncStore.saveServerUrl(url)
        _syncUiState.update {
            it.copy(isTestingConnection = true, infoMessage = null, errorMessage = null)
        }
        viewModelScope.launch {
            lanSyncClient.checkHealth(url).onSuccess { health ->
                _syncUiState.update {
                    it.copy(
                        isTestingConnection = false,
                        infoMessage = "Connected · ${health.recipeCount} recipes, ${health.collectionCount} collections on server",
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _syncUiState.update {
                    it.copy(
                        isTestingConnection = false,
                        infoMessage = null,
                        errorMessage = err.message ?: "Connection failed.",
                    )
                }
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        val url = _syncUiState.value.serverUrlInput.trim()
        if (url.isBlank()) {
            if (!silent) {
                _syncUiState.update { it.copy(errorMessage = "Enter your LAN server URL before syncing.") }
            }
            return
        }
        syncStore.saveServerUrl(url)
        _syncUiState.update {
            it.copy(
                isSyncing = true,
                infoMessage = if (silent) it.infoMessage else null,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            val request = repository.buildSyncRequest()
            lanSyncClient.sync(url, request).onSuccess { response ->
                val summary = repository.applySyncResponse(response)
                _syncUiState.update {
                    it.copy(
                        isSyncing = false,
                        lastSyncedAt = summary.syncedAt,
                        infoMessage = "Synced · ${summary.totalRecipes} recipes, ${summary.totalCollections} collections",
                        errorMessage = null,
                    )
                }
                if (!silent) {
                    _statusMessage.value = "Synced with LAN server"
                }
            }.onFailure { err ->
                _syncUiState.update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = if (silent) null else (err.message ?: "Sync failed."),
                    )
                }
            }
        }
    }

    suspend fun generateLibraryExportJson(): String = repository.exportLibraryToJson()

    fun importLibraryJson(rawJson: String) {
        _syncUiState.update { it.copy(isTransferBusy = true, infoMessage = null, errorMessage = null) }
        viewModelScope.launch {
            repository.importLibraryFromJson(rawJson).onSuccess { summary ->
                val parts = buildList {
                    if (summary.recipesImported > 0) add("${summary.recipesImported} new recipes")
                    if (summary.recipesUpdated > 0) add("${summary.recipesUpdated} updated")
                    if (summary.collectionsImported > 0) add("${summary.collectionsImported} collections")
                }
                val detail = if (parts.isEmpty()) "All recipes were already up to date." else "Imported ${parts.joinToString(", ")}."
                _syncUiState.update {
                    it.copy(isTransferBusy = false, infoMessage = detail, errorMessage = null)
                }
                _statusMessage.value = detail
            }.onFailure { err ->
                _syncUiState.update {
                    it.copy(
                        isTransferBusy = false,
                        errorMessage = err.message ?: "Could not import JSON file.",
                    )
                }
            }
        }
    }

    fun reportTransferResult(info: String? = null, error: String? = null) {
        _syncUiState.update {
            it.copy(
                isTransferBusy = false,
                infoMessage = info,
                errorMessage = error,
            )
        }
        if (!info.isNullOrBlank()) {
            _statusMessage.value = info
        }
    }

    fun handleSharedText(sharedText: String?) {
        val url = RecipeTextCleaner.extractFirstUrl(sharedText) ?: return
        openImportSheet(prefillUrl = url, autoExtract = true)
    }

    class Factory(
        private val repository: SiftRepository,
        private val fetcher: RecipeFetcher,
        private val themeStore: ThemeStore,
        private val syncStore: SyncStore,
        private val lanSyncClient: LanSyncClient,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SiftViewModel(repository, fetcher, themeStore, syncStore, lanSyncClient) as T
    }
}

package com.sift.recipes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.sift.recipes.domain.model.RecipeCollection
import com.sift.recipes.ui.SiftViewModel
import com.sift.recipes.ui.components.AssignCollectionsSheet
import com.sift.recipes.ui.components.CollectionEditorDialog
import com.sift.recipes.ui.components.ImportRecipeSheet
import com.sift.recipes.ui.screens.BrowserExtractScreen
import com.sift.recipes.ui.screens.CollectionDetailScreen
import com.sift.recipes.ui.screens.HomeScreen
import com.sift.recipes.ui.screens.RecipeDetailScreen
import com.sift.recipes.ui.screens.SettingsScreen

private sealed class CollectionDialogMode {
    data class Create(val autoSelectInImport: Boolean = false, val assignToRecipeId: Long? = null) :
        CollectionDialogMode()

    data class Rename(val collection: RecipeCollection) : CollectionDialogMode()
}

@Composable
fun SiftApp(viewModel: SiftViewModel) {
    val backStack = rememberNavBackStack(HomeRoute)
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val filteredRecipes by viewModel.filteredRecipes.collectAsStateWithLifecycle()
    val allRecipes by viewModel.allRecipes.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val syncUiState by viewModel.syncUiState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var collectionDialogMode by remember { mutableStateOf<CollectionDialogMode?>(null) }
    var collectionDialogError by remember { mutableStateOf<String?>(null) }
    var assignSheetRecipeId by remember { mutableStateOf<Long?>(null) }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<HomeRoute> {
                HomeScreen(
                    themeMode = themeMode,
                    onSelectTheme = viewModel::setThemeMode,
                    onOpenSettings = { backStack.add(SettingsRoute) },
                    selectedTab = selectedTab,
                    recipes = filteredRecipes,
                    totalRecipeCount = allRecipes.size,
                    collections = collections,
                    searchQuery = searchQuery,
                    statusMessage = statusMessage,
                    onClearStatusMessage = viewModel::clearStatusMessage,
                    onSelectTab = viewModel::selectTab,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onOpenImport = { prefill ->
                        viewModel.openImportSheet(prefillUrl = prefill, autoExtract = false)
                    },
                    onOpenRecipe = { recipeId -> backStack.add(RecipeDetailRoute(recipeId)) },
                    onOpenCollection = { collectionId -> backStack.add(CollectionDetailRoute(collectionId)) },
                    onCreateCollection = {
                        collectionDialogError = null
                        collectionDialogMode = CollectionDialogMode.Create()
                    },
                    onQuickCreateCollection = { name, accent ->
                        viewModel.createCollection(name, accent)
                    },
                    onRenameCollection = { col ->
                        collectionDialogError = null
                        collectionDialogMode = CollectionDialogMode.Rename(col)
                    },
                    onDeleteCollection = { col ->
                        viewModel.deleteCollection(col.id)
                    },
                )
            }

            entry<RecipeDetailRoute> { route ->
                val recipe by remember(route.recipeId) {
                    viewModel.observeRecipe(route.recipeId)
                }.collectAsStateWithLifecycle(initialValue = null)

                RecipeDetailScreen(
                    themeMode = themeMode,
                    onSelectTheme = viewModel::setThemeMode,
                    recipe = recipe,
                    allCollections = collections,
                    onBack = { backStack.removeLastOrNull() },
                    onManageCollections = { assignSheetRecipeId = route.recipeId },
                    onOpenCollection = { collectionId -> backStack.add(CollectionDetailRoute(collectionId)) },
                    onSaveNotes = { notes -> viewModel.updateRecipeNotes(route.recipeId, notes) },
                    onDeleteRecipe = {
                        viewModel.deleteRecipe(route.recipeId)
                        backStack.removeLastOrNull()
                    },
                )
            }

            entry<CollectionDetailRoute> { route ->
                val detail by remember(route.collectionId) {
                    viewModel.observeCollectionRecipes(route.collectionId)
                }.collectAsStateWithLifecycle(initialValue = null)

                CollectionDetailScreen(
                    collection = detail?.first,
                    recipesInCollection = detail?.second.orEmpty(),
                    allRecipes = allRecipes,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenRecipe = { recipeId -> backStack.add(RecipeDetailRoute(recipeId)) },
                    onRenameCollection = { col ->
                        collectionDialogError = null
                        collectionDialogMode = CollectionDialogMode.Rename(col)
                    },
                    onSetMembership = { recipeId, included ->
                        viewModel.setRecipeCollectionMembership(
                            recipeId = recipeId,
                            collectionId = route.collectionId,
                            included = included,
                        )
                    },
                )
            }

            entry<BrowserExtractRoute> { route ->
                BrowserExtractScreen(
                    initialUrl = route.url,
                    onBack = { backStack.removeLastOrNull() },
                    onHtmlCaptured = { html, finalUrl ->
                        backStack.removeLastOrNull()
                        viewModel.extractFromBrowserHtml(html, finalUrl)
                    },
                )
            }

            entry<SettingsRoute> {
                SettingsScreen(
                    themeMode = themeMode,
                    onSelectTheme = viewModel::setThemeMode,
                    recipeCount = allRecipes.size,
                    collectionCount = collections.size,
                    syncState = syncUiState,
                    onBack = { backStack.removeLastOrNull() },
                    onExportJson = viewModel::generateLibraryExportJson,
                    onImportJson = viewModel::importLibraryJson,
                    onTransferResult = viewModel::reportTransferResult,
                    onServerUrlChange = viewModel::updateSyncServerUrl,
                    onAutoSyncChange = viewModel::setAutoSyncOnLaunch,
                    onTestConnection = viewModel::testSyncConnection,
                    onSyncNow = { viewModel.syncNow(silent = false) },
                )
            }
        },
    )

    if (importState.isVisible) {
        ImportRecipeSheet(
            state = importState,
            collections = collections,
            onUrlChanged = viewModel::updateImportUrl,
            onExtractClick = { viewModel.extractFromUrl() },
            onOpenInBrowser = { url ->
                viewModel.dismissImportSheet()
                backStack.add(BrowserExtractRoute(url))
            },
            onToggleCollection = viewModel::toggleImportCollection,
            onCreateCollectionClick = {
                collectionDialogError = null
                collectionDialogMode = CollectionDialogMode.Create(autoSelectInImport = true)
            },
            onSaveClick = {
                viewModel.savePreviewedRecipe { savedId ->
                    backStack.add(RecipeDetailRoute(savedId))
                }
            },
            onDismiss = viewModel::dismissImportSheet,
        )
    }

    assignSheetRecipeId?.let { targetRecipeId ->
        val recipe by remember(targetRecipeId) {
            viewModel.observeRecipe(targetRecipeId)
        }.collectAsStateWithLifecycle(initialValue = null)

        AssignCollectionsSheet(
            collections = collections,
            assignedCollectionIds = recipe?.collectionIds.orEmpty(),
            onToggleCollection = { collectionId, included ->
                viewModel.setRecipeCollectionMembership(targetRecipeId, collectionId, included)
            },
            onCreateNewCollection = {
                collectionDialogError = null
                collectionDialogMode = CollectionDialogMode.Create(assignToRecipeId = targetRecipeId)
            },
            onDismiss = { assignSheetRecipeId = null },
        )
    }

    collectionDialogMode?.let { mode ->
        when (mode) {
            is CollectionDialogMode.Create -> {
                CollectionEditorDialog(
                    title = "New Collection",
                    confirmLabel = "Create",
                    initialAccentIndex = collections.size % 6,
                    errorMessage = collectionDialogError,
                    onDismiss = {
                        collectionDialogMode = null
                        collectionDialogError = null
                    },
                    onConfirm = { name, accent ->
                        viewModel.createCollection(
                            name = name,
                            accentIndex = accent,
                            autoSelectInImport = mode.autoSelectInImport,
                        ) { result ->
                            result.onSuccess { newId ->
                                mode.assignToRecipeId?.let { rId ->
                                    viewModel.setRecipeCollectionMembership(rId, newId, true)
                                }
                                collectionDialogMode = null
                                collectionDialogError = null
                            }.onFailure { err ->
                                collectionDialogError = err.message
                            }
                        }
                    },
                )
            }

            is CollectionDialogMode.Rename -> {
                CollectionEditorDialog(
                    title = "Edit Collection",
                    confirmLabel = "Save",
                    initialName = mode.collection.name,
                    initialAccentIndex = mode.collection.accentIndex,
                    errorMessage = collectionDialogError,
                    onDismiss = {
                        collectionDialogMode = null
                        collectionDialogError = null
                    },
                    onConfirm = { name, accent ->
                        viewModel.renameCollection(mode.collection.id, name, accent) { result ->
                            result.onSuccess {
                                collectionDialogMode = null
                                collectionDialogError = null
                            }.onFailure { err ->
                                collectionDialogError = err.message
                            }
                        }
                    },
                )
            }
        }
    }
}

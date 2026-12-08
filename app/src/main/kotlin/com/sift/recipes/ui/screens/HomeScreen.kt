package com.sift.recipes.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.sift.recipes.R
import com.sift.recipes.data.AppThemeMode
import com.sift.recipes.domain.model.Recipe
import com.sift.recipes.domain.model.RecipeCollection
import com.sift.recipes.extraction.DurationParser
import com.sift.recipes.ui.HomeTab
import com.sift.recipes.ui.components.ThemeSwitcherButton
import com.sift.recipes.ui.theme.LocalAppThemeMode
import com.sift.recipes.ui.theme.collectionColorsFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    themeMode: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit,
    onOpenSettings: () -> Unit,
    selectedTab: HomeTab,
    recipes: List<Recipe>,
    totalRecipeCount: Int,
    collections: List<RecipeCollection>,
    searchQuery: String,
    statusMessage: String?,
    onClearStatusMessage: () -> Unit,
    onSelectTab: (HomeTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenImport: (String?) -> Unit,
    onOpenRecipe: (Long) -> Unit,
    onOpenCollection: (Long) -> Unit,
    onCreateCollection: () -> Unit,
    onQuickCreateCollection: (String, Int) -> Unit,
    onRenameCollection: (RecipeCollection) -> Unit,
    onDeleteCollection: (RecipeCollection) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var searchExpanded by remember { mutableStateOf(false) }
    var collectionPendingDelete by remember { mutableStateOf<RecipeCollection?>(null) }
    val collectionsById = remember(collections) { collections.associateBy { it.id } }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatusMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    if (selectedTab == HomeTab.RECIPES) {
                        val logoRes = if (themeMode == AppThemeMode.DARK) {
                            R.drawable.sift_logo_dark
                        } else {
                            R.drawable.sift_logo_light
                        }
                        Image(
                            painter = painterResource(id = logoRes),
                            contentDescription = "Sift",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(34.dp),
                        )
                    } else {
                        Text(
                            text = "Collections",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                },
                actions = {
                    if (selectedTab == HomeTab.RECIPES && totalRecipeCount > 0) {
                        IconButton(
                            onClick = {
                                if (searchExpanded) {
                                    onSearchQueryChange("")
                                }
                                searchExpanded = !searchExpanded
                            },
                        ) {
                            Icon(
                                imageVector = if (searchExpanded) Icons.Outlined.Close else Icons.Outlined.Search,
                                contentDescription = if (searchExpanded) "Close search" else "Search recipes",
                            )
                        }
                    }
                    ThemeSwitcherButton(
                        currentTheme = themeMode,
                        onSelectTheme = onSelectTheme,
                    )
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Backup & LAN Sync",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 0.dp,
                ) {
                    NavigationBarItem(
                        selected = selectedTab == HomeTab.RECIPES,
                        onClick = { onSelectTab(HomeTab.RECIPES) },
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Book,
                                contentDescription = "Recipes",
                            )
                        },
                        label = { Text("Recipes") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                    NavigationBarItem(
                        selected = selectedTab == HomeTab.COLLECTIONS,
                        onClick = { onSelectTab(HomeTab.COLLECTIONS) },
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = "Collections",
                            )
                        },
                        label = { Text("Collections") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            if (selectedTab == HomeTab.RECIPES) {
                ExtendedFloatingActionButton(
                    onClick = { onOpenImport(null) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Outlined.Link, contentDescription = null) },
                    text = { Text("Add Recipe") },
                )
            } else {
                ExtendedFloatingActionButton(
                    onClick = onCreateCollection,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
                    text = { Text("New Collection") },
                )
            }
        },
    ) { innerPadding ->
        when (selectedTab) {
            HomeTab.RECIPES -> {
                RecipesTabContent(
                    recipes = recipes,
                    totalRecipeCount = totalRecipeCount,
                    collectionsById = collectionsById,
                    searchExpanded = searchExpanded,
                    searchQuery = searchQuery,
                    innerPadding = innerPadding,
                    onSearchQueryChange = onSearchQueryChange,
                    onOpenImport = onOpenImport,
                    onOpenRecipe = onOpenRecipe,
                )
            }

            HomeTab.COLLECTIONS -> {
                CollectionsTabContent(
                    collections = collections,
                    innerPadding = innerPadding,
                    onOpenCollection = onOpenCollection,
                    onCreateCollection = onCreateCollection,
                    onQuickCreateCollection = onQuickCreateCollection,
                    onRenameCollection = onRenameCollection,
                    onDeleteRequest = { collectionPendingDelete = it },
                )
            }
        }
    }

    collectionPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { collectionPendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text(
                    "This removes the collection only. All saved recipes inside it will stay in your Recipes library.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCollection(target)
                        collectionPendingDelete = null
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { collectionPendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun RecipesTabContent(
    recipes: List<Recipe>,
    totalRecipeCount: Int,
    collectionsById: Map<Long, RecipeCollection>,
    searchExpanded: Boolean,
    searchQuery: String,
    innerPadding: PaddingValues,
    onSearchQueryChange: (String) -> Unit,
    onOpenImport: (String?) -> Unit,
    onOpenRecipe: (Long) -> Unit,
) {
    val contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = innerPadding.calculateTopPadding() + 8.dp,
        bottom = innerPadding.calculateBottomPadding() + 88.dp,
    )

    if (totalRecipeCount == 0) {
        RecipesEmptyState(
            innerPadding = innerPadding,
            onOpenImport = onOpenImport,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(innerPadding)
            .imePadding(),
    ) {
        AnimatedVisibility(visible = searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search title, ingredient, or site…") },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = innerPadding.calculateTopPadding() + 4.dp,
                        bottom = 8.dp,
                    ),
            )
        }

        if (recipes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "No matching recipes",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "Try searching for another ingredient or recipe name.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            val listTopPadding = if (searchExpanded) 8.dp else contentPadding.calculateTopPadding()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = listTopPadding,
                    bottom = contentPadding.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = recipes,
                    key = { it.id },
                    contentType = { "recipe_row" },
                ) { recipe ->
                    RecipeCardItem(
                        recipe = recipe,
                        collections = recipe.collectionIds.mapNotNull { collectionsById[it] },
                        onClick = { onOpenRecipe(recipe.id) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeCardItem(
    recipe: Recipe,
    collections: List<RecipeCollection>,
    onClick: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val totalTime = DurationParser.formatMinutes(recipe.totalTimeMinutes)
    val themeMode = LocalAppThemeMode.current
    val cardBorderWidth = if (themeMode == AppThemeMode.EINK) 1.5.dp else 1.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(cardBorderWidth, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (!recipe.imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = recipe.imageUrl,
                contentDescription = recipe.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestaurantMenu,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = recipe.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (trailingAction != null) {
                    trailingAction()
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (recipe.sourceDomain.isNotBlank()) {
                    Text(
                        text = recipe.sourceDomain,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (totalTime != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                        Text(
                            text = totalTime,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = "${recipe.ingredients.size} ingredients · ${recipe.totalStepCount} steps",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )

            if (collections.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    collections.take(3).forEach { col ->
                        val colors = collectionColorsFor(col.accentIndex, themeMode)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.container)
                                .then(
                                    if (colors.border != null) {
                                        Modifier.border(1.dp, colors.border, RoundedCornerShape(6.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = col.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipesEmptyState(
    innerPadding: PaddingValues,
    onOpenImport: (String?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.RestaurantMenu,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Recipes, without the fluff.",
            style = MaterialTheme.typography.displaySmall,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Paste any recipe URL or share directly from your browser. Sift strips out the essays and ads, saving just the ingredients and steps offline.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { onOpenImport(null) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(48.dp),
        ) {
            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Import from URL")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollectionsTabContent(
    collections: List<RecipeCollection>,
    innerPadding: PaddingValues,
    onOpenCollection: (Long) -> Unit,
    onCreateCollection: () -> Unit,
    onQuickCreateCollection: (String, Int) -> Unit,
    onRenameCollection: (RecipeCollection) -> Unit,
    onDeleteRequest: (RecipeCollection) -> Unit,
) {
    if (collections.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Organize your kitchen.",
                style = MaterialTheme.typography.displaySmall,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Group your saved recipes into custom collections — a single recipe can belong to as many collections as you like.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onCreateCollection,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Create Collection")
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Quick start",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val starters = listOf("Weeknight Dinners" to 0, "Cocktails" to 2, "Meal Prep" to 1, "Desserts" to 3)
                starters.forEach { (name, accent) ->
                    AssistChip(
                        onClick = { onQuickCreateCollection(name, accent) },
                        label = { Text(name) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(innerPadding),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(
            items = collections,
            key = { it.id },
            contentType = { "collection_card" },
        ) { collection ->
            CollectionCardItem(
                collection = collection,
                onClick = { onOpenCollection(collection.id) },
                onRename = { onRenameCollection(collection) },
                onDelete = { onDeleteRequest(collection) },
            )
        }
    }
}

@Composable
private fun CollectionCardItem(
    collection: RecipeCollection,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val themeMode = LocalAppThemeMode.current
    val colors = collectionColorsFor(collection.accentIndex, themeMode)
    val cardBorderWidth = if (themeMode == AppThemeMode.EINK) 1.5.dp else 1.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(cardBorderWidth, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (collection.coverImageUrls.isNotEmpty()) {
            AsyncImage(
                model = collection.coverImageUrls.first(),
                contentDescription = collection.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.container),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.container)
                    .then(
                        if (colors.border != null) {
                            Modifier.border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = colors.content,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = collection.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when (collection.recipeCount) {
                    0 -> "No recipes yet"
                    1 -> "1 recipe"
                    else -> "${collection.recipeCount} recipes"
                },
                style = MaterialTheme.typography.labelMedium,
                color = colors.content,
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Collection options",
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

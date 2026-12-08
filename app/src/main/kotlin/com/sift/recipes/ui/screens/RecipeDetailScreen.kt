package com.sift.recipes.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.sift.recipes.data.AppThemeMode
import com.sift.recipes.domain.model.NutritionInfo
import com.sift.recipes.domain.model.Recipe
import com.sift.recipes.domain.model.RecipeCollection
import com.sift.recipes.extraction.DurationParser
import com.sift.recipes.ui.components.ThemeSwitcherButton
import com.sift.recipes.ui.theme.LocalAppThemeMode
import com.sift.recipes.ui.theme.collectionColorsFor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeDetailScreen(
    themeMode: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit,
    recipe: Recipe?,
    allCollections: List<RecipeCollection>,
    onBack: () -> Unit,
    onManageCollections: () -> Unit,
    onOpenCollection: (Long) -> Unit,
    onSaveNotes: (String) -> Unit,
    onDeleteRecipe: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var keepScreenOn by remember { mutableStateOf(false) }
    var checkedIngredients by remember(recipe?.id) { mutableStateOf(emptySet<Int>()) }
    var activeStepKey by remember(recipe?.id) { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var notesDraft by remember(recipe?.id, recipe?.notes) { mutableStateOf(recipe?.notes.orEmpty()) }
    var notesDirty by remember(recipe?.id, recipe?.notes) { mutableStateOf(false) }

    DisposableEffect(keepScreenOn, view) {
        view.keepScreenOn = keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    ThemeSwitcherButton(
                        currentTheme = themeMode,
                        onSelectTheme = onSelectTheme,
                    )
                    if (recipe != null) {
                        IconButton(
                            onClick = {
                                keepScreenOn = !keepScreenOn
                                scope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        if (keepScreenOn) "Screen will stay awake while cooking" else "Normal screen timeout restored",
                                    )
                                }
                            },
                        ) {
                            Icon(
                                imageVector = if (keepScreenOn) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = if (keepScreenOn) "Allow screen sleep" else "Keep screen awake while cooking",
                                tint = if (keepScreenOn) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        IconButton(
                            onClick = {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(recipe.sourceUrl))
                                    context.startActivity(intent)
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInBrowser,
                                contentDescription = "Open original website",
                            )
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete recipe",
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        if (recipe == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Recipe not found.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        val memberCollections = remember(allCollections, recipe.collectionIds) {
            allCollections.filter { it.id in recipe.collectionIds }
        }
        val activeTheme = LocalAppThemeMode.current
        val cardBorderWidth = if (activeTheme == AppThemeMode.EINK) 1.5.dp else 1.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!recipe.imageUrl.isNullOrBlank()) {
                item(key = "hero_image", contentType = "hero") {
                    AsyncImage(
                        model = recipe.imageUrl,
                        contentDescription = recipe.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            }

            item(key = "header", contentType = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = recipe.title,
                        style = MaterialTheme.typography.headlineMedium,
                    )

                    val byline = buildList {
                        if (!recipe.author.isNullOrBlank()) add("By ${recipe.author}")
                        if (recipe.sourceDomain.isNotBlank()) add(recipe.sourceDomain)
                    }.joinToString(" · ")
                    if (byline.isNotBlank()) {
                        Text(
                            text = byline,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (recipe.description.isNotBlank()) {
                        Text(
                            text = recipe.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Timing & servings strip
            val prepText = DurationParser.formatMinutes(recipe.prepTimeMinutes)
            val cookText = DurationParser.formatMinutes(recipe.cookTimeMinutes)
            val totalText = DurationParser.formatMinutes(recipe.totalTimeMinutes)
            val hasMeta = prepText != null || cookText != null || totalText != null || !recipe.servings.isNullOrBlank()
            if (hasMeta) {
                item(key = "meta_strip", contentType = "meta") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .border(cardBorderWidth, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (prepText != null) MetaStat("Prep", prepText)
                        if (cookText != null) MetaStat("Cook", cookText)
                        if (totalText != null) MetaStat("Total", totalText)
                        if (!recipe.servings.isNullOrBlank()) MetaStat("Yield", recipe.servings)
                    }
                }
            }

            // Collections membership strip
            item(key = "collections_strip", contentType = "collections") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    memberCollections.forEach { col ->
                        val colors = collectionColorsFor(col.accentIndex, activeTheme)
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.container)
                                .then(
                                    if (colors.border != null) {
                                        Modifier.border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { onOpenCollection(col.id) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = col.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.content,
                            )
                        }
                    }
                    AssistChip(
                        onClick = onManageCollections,
                        label = {
                            Text(
                                if (memberCollections.isEmpty()) "Add to collection" else "Collections",
                            )
                        },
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

            // Ingredients heading
            item(key = "ingredients_header", contentType = "section_header") {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val countLabel = if (checkedIngredients.isNotEmpty()) {
                        "Ingredients (${checkedIngredients.size}/${recipe.ingredients.size})"
                    } else {
                        "Ingredients"
                    }
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (checkedIngredients.isNotEmpty()) {
                        TextButton(onClick = { checkedIngredients = emptySet() }) {
                            Text("Reset")
                        }
                    }
                }
            }

            itemsIndexed(
                items = recipe.ingredients,
                key = { index, _ -> "ing_$index" },
                contentType = { _, _ -> "ingredient" },
            ) { index, ingredient ->
                val isChecked = index in checkedIngredients
                IngredientRow(
                    text = ingredient,
                    checked = isChecked,
                    onToggle = {
                        checkedIngredients = if (isChecked) {
                            checkedIngredients - index
                        } else {
                            checkedIngredients + index
                        }
                    },
                )
            }

            // Instructions heading
            item(key = "instructions_header", contentType = "section_header") {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Instructions",
                    style = MaterialTheme.typography.headlineSmall,
                )
            }

            var runningStepNumber = 0
            recipe.instructionSections.forEachIndexed { sectionIndex, section ->
                if (!section.title.isNullOrBlank()) {
                    item(key = "sec_title_$sectionIndex", contentType = "subsection_header") {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                val baseNumber = runningStepNumber
                runningStepNumber += section.steps.size
                itemsIndexed(
                    items = section.steps,
                    key = { stepIndex, _ -> "step_${sectionIndex}_$stepIndex" },
                    contentType = { _, _ -> "step" },
                ) { stepIndex, stepText ->
                    val stepKey = "${sectionIndex}_$stepIndex"
                    val isActive = activeStepKey == stepKey
                    InstructionStepRow(
                        stepNumber = baseNumber + stepIndex + 1,
                        text = stepText,
                        isActive = isActive,
                        onClick = {
                            activeStepKey = if (isActive) null else stepKey
                        },
                    )
                }
            }

            // Nutrition if available
            recipe.nutrition?.takeIf { it.hasAnyData() }?.let { nutrition ->
                item(key = "nutrition", contentType = "nutrition") {
                    Spacer(Modifier.height(8.dp))
                    NutritionBlock(nutrition = nutrition)
                }
            }

            // Personal kitchen notes
            item(key = "notes", contentType = "notes") {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Kitchen Notes",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (notesDirty) {
                        TextButton(
                            onClick = {
                                onSaveNotes(notesDraft)
                                notesDirty = false
                            },
                        ) {
                            Text("Save Notes")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = {
                        notesDraft = it
                        notesDirty = true
                    },
                    placeholder = { Text("Substitutions, spice tweaks, or serving ideas…") },
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showDeleteDialog && recipe != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            title = { Text("Delete recipe?") },
            text = { Text("\"${recipe.title}\" will be permanently removed from your device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteRecipe()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun MetaStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun IngredientRow(
    text: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val isEInk = LocalAppThemeMode.current == AppThemeMode.EINK
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    checked && isEInk -> MaterialTheme.colorScheme.surfaceContainer
                    checked -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                },
            )
            .border(
                width = if (isEInk) 1.5.dp else 1.dp,
                color = when {
                    isEInk -> MaterialTheme.colorScheme.outline
                    checked -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    if (checked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surface,
                )
                .border(
                    width = 1.5.dp,
                    color = if (checked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Checked",
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
            color = if (checked) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun InstructionStepRow(
    stepNumber: Int,
    text: String,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val isEInk = LocalAppThemeMode.current == AppThemeMode.EINK
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    isActive && isEInk -> MaterialTheme.colorScheme.surfaceContainer
                    isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                },
            )
            .border(
                width = when {
                    isActive && isEInk -> 2.5.dp
                    isActive -> 1.5.dp
                    isEInk -> 1.5.dp
                    else -> 1.dp
                },
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stepNumber.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = if (isActive) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NutritionBlock(nutrition: NutritionInfo) {
    val entries = listOfNotNull(
        nutrition.calories?.let { "Calories" to it },
        nutrition.protein?.let { "Protein" to it },
        nutrition.carbohydrates?.let { "Carbs" to it },
        nutrition.fat?.let { "Fat" to it },
        nutrition.fiber?.let { "Fiber" to it },
        nutrition.sugar?.let { "Sugar" to it },
        nutrition.sodium?.let { "Sodium" to it },
    )
    if (entries.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = nutrition.servingSize?.let { "Nutrition ($it)" } ?: "Nutrition",
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            entries.forEach { (label, value) ->
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

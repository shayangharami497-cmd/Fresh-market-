package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiRecipeUiState
import com.example.model.GroceryItem
import com.example.model.RecipeSuggestion
import com.example.model.SavedRecipe
import com.example.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MarketDrawableImage

private val RECIPE_PREF_OPTIONS = listOf(
    "Seafood Focus",
    "Quick 20m",
    "One-Pan",
    "Kid-Friendly",
    "High Protein",
    "Dairy-Free",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipesScreen(
    groceryItems: List<GroceryItem>,
    selectedPrefs: Set<String>,
    cravingNote: String,
    aiState: AiRecipeUiState,
    savedRecipesState: UiState<List<SavedRecipe>>,
    onTogglePref: (String) -> Unit,
    onCravingNoteChange: (String) -> Unit,
    onGenerateRecipes: () -> Unit,
    onAddMissingToList: (List<String>) -> Unit,
    onSaveRecipe: (RecipeSuggestion) -> Unit,
    onDeleteSavedRecipe: (SavedRecipe) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = AI Ideas, 1 = Family Cookbook
    var viewingRecipe by remember { mutableStateOf<RecipeSuggestion?>(null) }

    val savedRecipes = (savedRecipesState as? UiState.Success)?.data.orEmpty()
    val uncheckedCount = groceryItems.count { !it.checked }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "recipes_hero") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 2.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7.5f),
                    ) {
                        MarketDrawableImage(
                            resId = R.drawable.img_recipe_chef_1798617425804,
                            contentDescription = stringResource(R.string.cd_recipe_hero),
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.08f),
                                            Color.Black.copy(alpha = 0.72f),
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                        ) {
                            Text(
                                text = "Kitchen & Recipes",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                            )
                            Text(
                                text = if (uncheckedCount == 0) {
                                    "Fresh coastal inspiration tailored for your family table"
                                } else {
                                    "Cooking with $uncheckedCount item${if (uncheckedCount == 1) "" else "s"} on your family list"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.92f),
                            )
                        }
                    }
                }
            }

            item(key = "tab_selector") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("recipes_tab_ideas"),
                    ) {
                        Text("Chef Ideas")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("recipes_tab_saved"),
                    ) {
                        Text(if (savedRecipes.isEmpty()) "Family Cookbook" else "Cookbook (${savedRecipes.size})")
                    }
                }
            }

            if (selectedTab == 0) {
                item(key = "generator_controls") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "What sounds good tonight?",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                RECIPE_PREF_OPTIONS.forEach { pref ->
                                    val isSelected = pref in selectedPrefs
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onTogglePref(pref) },
                                        label = { Text(pref) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = cravingNote,
                                onValueChange = onCravingNoteChange,
                                label = { Text("Extra note (optional)") },
                                placeholder = { Text("e.g., grill outside, spicy garlic butter") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recipe_craving_input"),
                            )

                            Button(
                                onClick = onGenerateRecipes,
                                enabled = aiState !is AiRecipeUiState.Loading,
                                shape = MaterialTheme.shapes.large,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("generate_recipes_button"),
                            ) {
                                if (aiState is AiRecipeUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        strokeWidth = 2.5.dp,
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Crafting recipes from your list…")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_suggest_recipes),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                when (aiState) {
                    is AiRecipeUiState.Idle -> {
                        item(key = "idle_panel") {
                            EmptyStatePanel(
                                icon = Icons.Rounded.Restaurant,
                                title = stringResource(R.string.empty_recipes_title),
                                subtitle = stringResource(R.string.empty_recipes_subtitle),
                            )
                        }
                    }

                    is AiRecipeUiState.Loading -> {
                        item(key = "loading_note") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.5.dp,
                                    )
                                    Column {
                                        Text(
                                            text = "Pairing ingredients…",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            text = "Creating 3 recipes matched to your family shopping list.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is AiRecipeUiState.Error -> {
                        item(key = "error_panel") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "Could not fetch recipe ideas",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    Text(
                                        text = aiState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                    OutlinedButton(onClick = onGenerateRecipes) {
                                        Text("Try Again")
                                    }
                                }
                            }
                        }
                    }

                    is AiRecipeUiState.Success -> {
                        items(aiState.recipes, key = { it.title }) { recipe ->
                            val alreadySaved = savedRecipes.any {
                                it.title.equals(recipe.title, ignoreCase = true)
                            }
                            RecipeSuggestionCard(
                                recipe = recipe,
                                alreadySaved = alreadySaved,
                                onOpenDetails = { viewingRecipe = recipe },
                                onAddMissing = { onAddMissingToList(recipe.missingIngredients) },
                                onSave = { onSaveRecipe(recipe) },
                            )
                        }
                    }
                }
            } else {
                // Real-time Synced Family Cookbook Tab
                when (savedRecipesState) {
                    is UiState.Loading -> {
                        item(key = "cookbook_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    is UiState.Error -> {
                        item(key = "cookbook_error") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.errorContainer,
                            ) {
                                Text(
                                    text = savedRecipesState.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
                    is UiState.Success -> {
                        if (savedRecipes.isEmpty()) {
                            item(key = "cookbook_empty") {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.BookmarkAdd,
                                    title = "No saved recipes yet",
                                    subtitle = "Save any chef idea to share it instantly with everyone in your family.",
                                    action = {
                                        Button(onClick = { selectedTab = 0 }) {
                                            Text("Browse Chef Ideas")
                                        }
                                    },
                                )
                            }
                        } else {
                            items(savedRecipes, key = { it.id }) { saved ->
                                val asSuggestion = RecipeSuggestion(
                                    title = saved.title,
                                    summary = saved.summary,
                                    prepTimeMinutes = saved.prepTimeMinutes.toInt(),
                                    cookTimeMinutes = saved.cookTimeMinutes.toInt(),
                                    servings = saved.servings.toInt(),
                                    difficulty = saved.difficulty,
                                    matchedIngredients = saved.matchedIngredients,
                                    missingIngredients = saved.missingIngredients,
                                    ingredients = saved.ingredients,
                                    steps = saved.steps,
                                )
                                SavedRecipeCard(
                                    recipe = saved,
                                    onOpen = { viewingRecipe = asSuggestion },
                                    onAddMissing = { onAddMissingToList(saved.missingIngredients) },
                                    onDelete = { onDeleteSavedRecipe(saved) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    viewingRecipe?.let { recipe ->
        RecipeDetailSheet(
            recipe = recipe,
            onDismiss = { viewingRecipe = null },
            onAddMissing = {
                onAddMissingToList(recipe.missingIngredients)
                viewingRecipe = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeSuggestionCard(
    recipe: RecipeSuggestion,
    alreadySaved: Boolean,
    onOpenDetails: () -> Unit,
    onAddMissing: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetails),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.5.dp,
        shadowElevation = 0.5.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = recipe.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = recipe.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = recipe.difficulty,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetaTag(Icons.Rounded.Schedule, "${recipe.totalMinutes} min")
                MetaTag(Icons.Rounded.PeopleOutline, "Serves ${recipe.servings}")
            }

            if (recipe.matchedIngredients.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    recipe.matchedIngredients.take(5).forEach { ing ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = "Have · $ing",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            if (recipe.missingIngredients.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    recipe.missingIngredients.take(4).forEach { ing ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Text(
                                text = "+ $ing",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (recipe.missingIngredients.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onAddMissing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_missing_${recipe.title.lowercase().take(12).replace(" ", "_")}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddShoppingCart,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Missing", maxLines = 1)
                    }
                }
                Button(
                    onClick = onSave,
                    enabled = !alreadySaved,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_recipe_${recipe.title.lowercase().take(12).replace(" ", "_")}"),
                ) {
                    Icon(
                        imageVector = if (alreadySaved) Icons.Rounded.CheckCircle else Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (alreadySaved) "Saved" else "Save", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SavedRecipeCard(
    recipe: SavedRecipe,
    onOpen: () -> Unit,
    onAddMissing: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.5.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = recipe.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Saved by ${recipe.savedByName.substringBefore(" ")} · ${(recipe.prepTimeMinutes + recipe.cookTimeMinutes)} min",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_recipe_${recipe.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${recipe.title}",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = recipe.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (recipe.missingIngredients.isNotEmpty()) {
                OutlinedButton(onClick = onAddMissing) {
                    Icon(
                        imageVector = Icons.Rounded.AddShoppingCart,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add ${recipe.missingIngredients.size} missing items to list")
                }
            }
        }
    }
}

@Composable
private fun MetaTag(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecipeDetailSheet(
    recipe: RecipeSuggestion,
    onDismiss: () -> Unit,
    onAddMissing: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = recipe.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = recipe.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MetaTag(Icons.Rounded.Schedule, "Prep ${recipe.prepTimeMinutes}m · Cook ${recipe.cookTimeMinutes}m")
                MetaTag(Icons.Rounded.PeopleOutline, "Serves ${recipe.servings}")
            }

            HorizontalDivider()

            Text(
                text = "Ingredients",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            recipe.ingredients.forEach { ing ->
                Text(
                    text = "• $ing",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (recipe.missingIngredients.isNotEmpty()) {
                Button(
                    onClick = onAddMissing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add ${recipe.missingIngredients.size} Missing to Shopping List")
                }
            }

            HorizontalDivider()

            Text(
                text = "Steps",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            recipe.steps.forEachIndexed { index, step ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(26.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DEFAULT_LIST_NAMES
import com.example.model.Family
import com.example.model.GroceryCategory
import com.example.model.GroceryItem
import com.example.model.QUICK_STAPLES
import com.example.model.QuickStaple
import com.example.model.UiState
import com.example.ui.components.CategoryDotBadge
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.InlineCountChip
import com.example.ui.components.MarketDrawableImage
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.categoryAccent
import com.example.ui.components.categoryIcon

@Composable
fun ShoppingListScreen(
    activeFamily: Family?,
    itemsState: UiState<List<GroceryItem>>,
    selectedListFilter: String,
    selectedCategoryFilter: GroceryCategory?,
    searchQuery: String,
    onSelectListFilter: (String) -> Unit,
    onSelectCategoryFilter: (GroceryCategory?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleChecked: (GroceryItem) -> Unit,
    onEditItem: (GroceryItem) -> Unit,
    onDeleteItem: (GroceryItem) -> Unit,
    onQuickAddStaple: (QuickStaple) -> Unit,
    onClearChecked: () -> Unit,
    onOpenAddItem: () -> Unit,
    onNavigateToRecipes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allItems = (itemsState as? UiState.Success)?.data.orEmpty()
    val filteredItems = remember(allItems, selectedListFilter, selectedCategoryFilter, searchQuery) {
        allItems.filter { item ->
            val matchesList = selectedListFilter == "All" || item.listName == selectedListFilter
            val matchesCat = selectedCategoryFilter == null || item.categoryEnum == selectedCategoryFilter
            val matchesQuery = searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.note.orEmpty().contains(searchQuery, ignoreCase = true)
            matchesList && matchesCat && matchesQuery
        }
    }

    val uncheckedItems = remember(filteredItems) { filteredItems.filter { !it.checked } }
    val checkedItems = remember(filteredItems) { filteredItems.filter { it.checked } }
    val totalCount = allItems.size
    val doneCount = allItems.count { it.checked }
    val progress = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Coastal Market Hero Banner
            item(key = "hero_banner") {
                MarketHeroHeader(
                    familyName = activeFamily?.name ?: "Fish Market",
                    memberCount = activeFamily?.memberUids?.size ?: 1,
                    totalCount = totalCount,
                    doneCount = doneCount,
                    progress = progress,
                    onSuggestClick = onNavigateToRecipes,
                )
            }

            // List Switcher Pills
            item(key = "list_tabs") {
                val listTabs = remember(allItems) {
                    (listOf("All") + DEFAULT_LIST_NAMES + allItems.map { it.listName }).distinct()
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listTabs) { tab ->
                        val selected = selectedListFilter == tab
                        val count = if (tab == "All") allItems.count { !it.checked }
                        else allItems.count { it.listName == tab && !it.checked }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectListFilter(tab) },
                            label = {
                                Text(if (count > 0) "$tab · $count" else tab)
                            },
                            modifier = Modifier.testTag("list_filter_${tab.lowercase().replace(" ", "_")}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
            }

            // Search Bar
            item(key = "search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search fish, produce, pantry…") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grocery_search_input"),
                )
            }

            // Category Filter Strip
            item(key = "category_strip") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GroceryCategory.entries) { cat ->
                        val selected = selectedCategoryFilter == cat
                        val accent = categoryAccent(cat)
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategoryFilter(cat) },
                            leadingIcon = {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(cat.shortLabel) },
                            modifier = Modifier.testTag("cat_chip_${cat.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }

            // State handling
            when (itemsState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "error") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Text(
                                text = itemsState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (allItems.isEmpty()) {
                        item(key = "empty_list") {
                            EmptyStatePanel(
                                icon = Icons.Rounded.ShoppingBasket,
                                title = stringResource(R.string.empty_list_title),
                                subtitle = stringResource(R.string.empty_list_subtitle),
                                action = {
                                    Button(
                                        onClick = onOpenAddItem,
                                        modifier = Modifier.testTag("empty_add_item_button"),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_add_item))
                                    }
                                },
                            )
                        }

                        item(key = "quick_staples_empty") {
                            QuickStaplesSection(onQuickAdd = onQuickAddStaple)
                        }
                    } else if (filteredItems.isEmpty()) {
                        item(key = "no_matches") {
                            EmptyStatePanel(
                                icon = Icons.Rounded.Search,
                                title = "No matching items",
                                subtitle = "Try clearing your search or category filter.",
                                action = {
                                    TextButton(
                                        onClick = {
                                            onSelectListFilter("All")
                                            onSelectCategoryFilter(null)
                                            onSearchQueryChange("")
                                        }
                                    ) {
                                        Text("Reset Filters")
                                    }
                                },
                            )
                        }
                    } else {
                        // Quick add strip right above items
                        item(key = "quick_staples_compact") {
                            QuickStaplesStrip(
                                existingNames = allItems.map { it.name.lowercase() }.toSet(),
                                onQuickAdd = onQuickAddStaple,
                            )
                        }

                        // Grouped unchecked items by category
                        val grouped = uncheckedItems.groupBy { it.categoryEnum }
                        grouped.entries.sortedBy { it.key.ordinal }.forEach { (category, groupItems) ->
                            item(key = "header_${category.name}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = category.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = categoryAccent(category),
                                    )
                                    InlineCountChip(
                                        label = if (groupItems.size == 1) "item" else "items",
                                        value = "${groupItems.size}",
                                        accent = categoryAccent(category),
                                    )
                                }
                            }
                            items(groupItems, key = { it.id }) { item ->
                                GroceryItemRow(
                                    item = item,
                                    onToggleChecked = { onToggleChecked(item) },
                                    onEdit = { onEditItem(item) },
                                    onDelete = { onDeleteItem(item) },
                                )
                            }
                        }

                        // Checked / In Basket Section
                        if (checkedItems.isNotEmpty()) {
                            item(key = "checked_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DoneAll,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "In Basket (${checkedItems.size})",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(
                                        onClick = onClearChecked,
                                        modifier = Modifier.testTag("clear_checked_button"),
                                    ) {
                                        Text(stringResource(R.string.action_clear_checked))
                                    }
                                }
                            }
                            items(checkedItems, key = { "checked_${it.id}" }) { item ->
                                GroceryItemRow(
                                    item = item,
                                    onToggleChecked = { onToggleChecked(item) },
                                    onEdit = { onEditItem(item) },
                                    onDelete = { onDeleteItem(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketHeroHeader(
    familyName: String,
    memberCount: Int,
    totalCount: Int,
    doneCount: Int,
    progress: Float,
    onSuggestClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = 2.dp,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 7.5f),
            ) {
                MarketDrawableImage(
                    resId = R.drawable.img_market_banner_clean_1798617450699,
                    contentDescription = stringResource(R.string.cd_market_banner),
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.14f),
                                    Color.Black.copy(alpha = 0.62f),
                                )
                            )
                        )
                )
                SyncStatusPill(
                    memberCount = memberCount,
                    onDarkSurface = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                ) {
                    Text(
                        text = familyName,
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (totalCount == 0) {
                            "Shared grocery list ready for your market run"
                        } else {
                            "$doneCount of $totalCount items in basket"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (totalCount > 0) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Turn your list into dinner ideas",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onSuggestClick,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("hero_suggest_recipes_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Recipes", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroceryItemRow(
    item: GroceryItem,
    onToggleChecked: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (item.checked) {
            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = spring(),
        label = "item_container",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("grocery_item_card_${item.id}"),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        tonalElevation = if (item.checked) 0.dp else 1.5.dp,
        shadowElevation = if (item.checked) 0.dp else 0.5.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleChecked)
                .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Accessible 48dp checkbox target
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleChecked)
                    .testTag("toggle_item_${item.id}"),
                contentAlignment = Alignment.Center,
            ) {
                val accent = categoryAccent(item.categoryEnum)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            if (item.checked) MaterialTheme.colorScheme.tertiary
                            else accent.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.checked) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Mark unpurchased",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (item.checked) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = item.quantity,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(item.listName)
                        if (item.addedByName.isNotBlank()) {
                            append(" · ")
                            append(item.addedByName.substringBefore(" "))
                        }
                        if (!item.note.isNullOrBlank()) {
                            append(" · ")
                            append(item.note)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_item_${item.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit ${item.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_item_${item.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove ${item.name}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickStaplesSection(onQuickAdd: (QuickStaple) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Quick coastal staples",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QUICK_STAPLES.forEach { staple ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onQuickAdd(staple) }
                        .testTag("quick_staple_${staple.name.lowercase().replace(" ", "_")}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = categoryAccent(staple.category),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = staple.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickStaplesStrip(
    existingNames: Set<String>,
    onQuickAdd: (QuickStaple) -> Unit,
) {
    val suggestions = remember(existingNames) {
        QUICK_STAPLES.filter { it.name.lowercase() !in existingNames }.take(6)
    }
    if (suggestions.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Quick add",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(suggestions, key = { it.name }) { staple ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onQuickAdd(staple) }
                        .testTag("strip_staple_${staple.name.lowercase().replace(" ", "_")}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = staple.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditGroceryItemSheet(
    editingItem: GroceryItem?,
    defaultListName: String,
    onDismiss: () -> Unit,
    onSave: (name: String, quantity: String, category: GroceryCategory, listName: String, note: String?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(editingItem) { mutableStateOf(editingItem?.name.orEmpty()) }
    var quantity by remember(editingItem) { mutableStateOf(editingItem?.quantity ?: "1") }
    var category by remember(editingItem) {
        mutableStateOf(editingItem?.categoryEnum ?: GroceryCategory.SEAFOOD)
    }
    var listName by remember(editingItem, defaultListName) {
        mutableStateOf(editingItem?.listName ?: defaultListName.takeIf { it != "All" } ?: "Weekly Market")
    }
    var note by remember(editingItem) { mutableStateOf(editingItem?.note.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CategoryDotBadge(category = category)
                Text(
                    text = if (editingItem == null) "Add Grocery Item" else "Edit Item",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text("Item name") },
                placeholder = { Text("e.g., Wild King Salmon") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_name_input"),
            )

            OutlinedTextField(
                value = quantity,
                onValueChange = { quantity = it.take(30) },
                label = { Text("Quantity") },
                placeholder = { Text("e.g., 2 fillets, 1 lb") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_quantity_input"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Aisle",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GroceryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = categoryAccent(cat),
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "List",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DEFAULT_LIST_NAMES.forEach { option ->
                        FilterChip(
                            selected = listName == option,
                            onClick = { listName = option },
                            label = { Text(option) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text("Note (optional)") },
                placeholder = { Text("e.g., skin-on, center cut") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_note_input"),
            )

            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name.trim(), quantity.trim().ifBlank { "1" }, category, listName, note.trim().ifBlank { null })
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_item_button"),
                shape = MaterialTheme.shapes.large,
            ) {
                Text(
                    text = if (editingItem == null) "Add to Shared List" else "Save Changes",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

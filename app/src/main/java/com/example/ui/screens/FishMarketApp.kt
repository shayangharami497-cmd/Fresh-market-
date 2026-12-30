package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.MarketRepository
import com.example.firebase.signOut
import com.example.model.GroceryItem
import com.example.model.UiState
import com.example.ui.components.MarketDrawableImage
import com.example.viewmodel.FishMarketViewModel
import kotlinx.coroutines.launch

enum class FishMarketTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    LIST("list", R.string.nav_list, Icons.Rounded.ShoppingBasket, Icons.Outlined.ShoppingBasket, "nav_list"),
    RECIPES("recipes", R.string.nav_recipes, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_recipes"),
    FAMILY("family", R.string.nav_family, Icons.Rounded.Groups, Icons.Outlined.Groups, "nav_family"),
}

@Composable
fun FishMarketApp(
    currentUserId: String,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val repository = remember(context) { MarketRepository(context.applicationContext) }
    val viewModel: FishMarketViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                FishMarketViewModel(
                    currentUserId = currentUserId,
                    repository = repository,
                )
            }
        },
    )

    val isBootstrapping by viewModel.isBootstrapping.collectAsStateWithLifecycle()
    val bootstrapError by viewModel.bootstrapError.collectAsStateWithLifecycle()
    val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val familiesState by viewModel.familiesState.collectAsStateWithLifecycle()
    val activeFamily by viewModel.activeFamily.collectAsStateWithLifecycle()
    val itemsState by viewModel.itemsState.collectAsStateWithLifecycle()
    val savedRecipesState by viewModel.savedRecipesState.collectAsStateWithLifecycle()
    val selectedListFilter by viewModel.selectedListFilter.collectAsStateWithLifecycle()
    val selectedCategoryFilter by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedRecipePrefs by viewModel.selectedRecipePrefs.collectAsStateWithLifecycle()
    val cravingNote by viewModel.cravingNote.collectAsStateWithLifecycle()
    val aiRecipeState by viewModel.aiRecipeState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentTab by remember { mutableStateOf(FishMarketTab.LIST) }
    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<GroceryItem?>(null) }

    // Return to primary Shopping List tab when pressing Back on secondary tabs
    if (currentTab != FishMarketTab.LIST) {
        BackHandler { currentTab = FishMarketTab.LIST }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (isBootstrapping) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    MarketDrawableImage(
                        resId = R.drawable.fish_market_icon_solid,
                        contentDescription = stringResource(R.string.cd_app_logo),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Opening your Fish Market list…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    if (bootstrapError != null && activeFamily == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Connection issue",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = bootstrapError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { viewModel.bootstrap() }) {
                        Text("Retry")
                    }
                    Button(
                        onClick = { signOut(credentialManager, scope, onSignedOut) },
                    ) {
                        Text(stringResource(R.string.action_sign_out))
                    }
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentTab == FishMarketTab.LIST && activeFamily != null) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingItem = null
                            showAddEditSheet = true
                        },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_add_item)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_item"),
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        FishMarketTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        header = {
                            Surface(
                                modifier = Modifier
                                    .padding(top = 12.dp)
                                    .size(44.dp),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primary,
                            ) {
                                MarketDrawableImage(
                                    resId = R.drawable.fish_market_icon_solid,
                                    contentDescription = stringResource(R.string.cd_app_logo),
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        },
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        FishMarketTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        FishMarketTab.LIST -> ShoppingListScreen(
                            activeFamily = activeFamily,
                            itemsState = itemsState,
                            selectedListFilter = selectedListFilter,
                            selectedCategoryFilter = selectedCategoryFilter,
                            searchQuery = searchQuery,
                            onSelectListFilter = viewModel::selectListFilter,
                            onSelectCategoryFilter = viewModel::selectCategoryFilter,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onToggleChecked = viewModel::toggleItemChecked,
                            onEditItem = { item ->
                                editingItem = item
                                showAddEditSheet = true
                            },
                            onDeleteItem = viewModel::deleteItem,
                            onQuickAddStaple = { staple ->
                                viewModel.addItem(
                                    name = staple.name,
                                    quantity = staple.quantity,
                                    category = staple.category,
                                    listName = staple.listName,
                                )
                            },
                            onClearChecked = viewModel::clearCheckedItems,
                            onOpenAddItem = {
                                editingItem = null
                                showAddEditSheet = true
                            },
                            onNavigateToRecipes = { currentTab = FishMarketTab.RECIPES },
                        )

                        FishMarketTab.RECIPES -> RecipesScreen(
                            groceryItems = (itemsState as? UiState.Success)?.data.orEmpty(),
                            selectedPrefs = selectedRecipePrefs,
                            cravingNote = cravingNote,
                            aiState = aiRecipeState,
                            savedRecipesState = savedRecipesState,
                            onTogglePref = viewModel::toggleRecipePreference,
                            onCravingNoteChange = viewModel::updateCravingNote,
                            onGenerateRecipes = viewModel::generateRecipeSuggestions,
                            onAddMissingToList = viewModel::addMissingIngredientsToList,
                            onSaveRecipe = viewModel::saveRecipeToFamily,
                            onDeleteSavedRecipe = viewModel::deleteSavedRecipe,
                        )

                        FishMarketTab.FAMILY -> FamilyScreen(
                            currentUserId = currentUserId,
                            userProfile = (userProfileState as? UiState.Success)?.data,
                            familiesState = familiesState,
                            activeFamily = activeFamily,
                            isBusy = isBusy,
                            onSwitchFamily = viewModel::switchFamily,
                            onCreateFamily = viewModel::createFamily,
                            onJoinFamily = viewModel::joinFamily,
                            onRenameFamily = viewModel::renameFamily,
                            onLeaveFamily = viewModel::leaveFamily,
                            onRemoveMember = viewModel::removeMember,
                            onCopyFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                            onSignOut = {
                                signOut(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = onSignedOut,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (showAddEditSheet) {
        AddEditGroceryItemSheet(
            editingItem = editingItem,
            defaultListName = selectedListFilter,
            onDismiss = {
                showAddEditSheet = false
                editingItem = null
            },
            onSave = { name, quantity, category, listName, note ->
                val current = editingItem
                if (current == null) {
                    viewModel.addItem(name, quantity, category, listName, note)
                } else {
                    viewModel.updateItem(current, name, quantity, category, listName, note)
                }
            },
        )
    }
}

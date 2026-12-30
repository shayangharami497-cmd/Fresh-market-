package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MarketRepository
import com.example.data.RecipeAiService
import com.example.firebase.extractUserFriendlyFirestoreMessage
import com.example.model.AiRecipeUiState
import com.example.model.Family
import com.example.model.GroceryCategory
import com.example.model.GroceryItem
import com.example.model.RecipeSuggestion
import com.example.model.SavedRecipe
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val VM_TAG = "FishMarketVM"

@OptIn(ExperimentalCoroutinesApi::class)
class FishMarketViewModel(
    private val currentUserId: String,
    private val repository: MarketRepository,
    private val recipeAiService: RecipeAiService = RecipeAiService(),
) : ViewModel() {

    private val _bootstrapError = MutableStateFlow<String?>(null)
    val bootstrapError: StateFlow<String?> = _bootstrapError.asStateFlow()

    private val _isBootstrapping = MutableStateFlow(true)
    val isBootstrapping: StateFlow<Boolean> = _isBootstrapping.asStateFlow()

    private val _selectedFamilyIdOverride = MutableStateFlow<String?>(null)

    private val _selectedListFilter = MutableStateFlow("All")
    val selectedListFilter: StateFlow<String> = _selectedListFilter.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<GroceryCategory?>(null)
    val selectedCategoryFilter: StateFlow<GroceryCategory?> = _selectedCategoryFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedRecipePrefs = MutableStateFlow<Set<String>>(setOf("Seafood Focus"))
    val selectedRecipePrefs: StateFlow<Set<String>> = _selectedRecipePrefs.asStateFlow()

    private val _cravingNote = MutableStateFlow("")
    val cravingNote: StateFlow<String> = _cravingNote.asStateFlow()

    private val _aiRecipeState = MutableStateFlow<AiRecipeUiState>(AiRecipeUiState.Idle)
    val aiRecipeState: StateFlow<AiRecipeUiState> = _aiRecipeState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile()
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(extractUserFriendlyFirestoreMessage(error, "Unable to load profile.")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val familiesState: StateFlow<UiState<List<Family>>> =
        repository.observeUserFamilies()
            .map<List<Family>, UiState<List<Family>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(extractUserFriendlyFirestoreMessage(error, "Unable to load family households.")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeFamily: StateFlow<Family?> = combine(
        familiesState,
        userProfileState,
        _selectedFamilyIdOverride,
    ) { famState, profileState, overrideId ->
        val families = (famState as? UiState.Success)?.data.orEmpty()
        if (families.isEmpty()) return@combine null
        val profileActive = (profileState as? UiState.Success)?.data?.activeFamilyId
        val candidateId = overrideId ?: profileActive
        families.firstOrNull { it.id == candidateId } ?: families.first()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val itemsState: StateFlow<UiState<List<GroceryItem>>> =
        activeFamily.flatMapLatest { family ->
            if (family == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeFamilyItems(family.id)
                    .map<List<GroceryItem>, UiState<List<GroceryItem>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(UiState.Error(extractUserFriendlyFirestoreMessage(error, "Unable to sync shopping list.")))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val savedRecipesState: StateFlow<UiState<List<SavedRecipe>>> =
        activeFamily.flatMapLatest { family ->
            if (family == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeSavedRecipes(family.id)
                    .map<List<SavedRecipe>, UiState<List<SavedRecipe>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(UiState.Error(extractUserFriendlyFirestoreMessage(error, "Unable to sync family cookbook.")))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private var lastSyncedSignature: String = ""

    init {
        bootstrap()
        observeRosterSync()
    }

    fun bootstrap() {
        viewModelScope.launch {
            _isBootstrapping.value = true
            _bootstrapError.value = null
            val result = repository.ensureUserAndDefaultFamily()
            result.onSuccess { familyId ->
                _selectedFamilyIdOverride.value = familyId
            }.onFailure { error ->
                _bootstrapError.value = extractUserFriendlyFirestoreMessage(
                    error,
                    "Unable to initialize your Fish Market household."
                )
            }
            _isBootstrapping.value = false
        }
    }

    private fun observeRosterSync() {
        viewModelScope.launch {
            combine(activeFamily, itemsState, savedRecipesState) { family, itemsUi, recipesUi ->
                Triple(
                    family,
                    (itemsUi as? UiState.Success)?.data.orEmpty(),
                    (recipesUi as? UiState.Success)?.data.orEmpty(),
                )
            }.collect { (family, items, recipes) ->
                if (family == null) return@collect
                val targetSet = family.memberUids.toSet()
                val hasStale = items.any { it.memberUids.toSet() != targetSet } ||
                    recipes.any { it.memberUids.toSet() != targetSet }
                if (!hasStale) return@collect
                val signature = "${family.id}:${family.memberUids.sorted().joinToString(",")}:${items.size}:${recipes.size}"
                if (signature == lastSyncedSignature) return@collect
                lastSyncedSignature = signature
                repository.syncMemberRosterIfNeeded(family, items, recipes)
            }
        }
    }

    // --- Filters ---

    fun selectListFilter(listName: String) {
        _selectedListFilter.value = listName
    }

    fun selectCategoryFilter(category: GroceryCategory?) {
        _selectedCategoryFilter.value = if (_selectedCategoryFilter.value == category) null else category
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleRecipePreference(pref: String) {
        val current = _selectedRecipePrefs.value
        _selectedRecipePrefs.value = if (pref in current) current - pref else current + pref
    }

    fun updateCravingNote(note: String) {
        _cravingNote.value = note.take(160)
    }

    // --- Grocery Item Actions ---

    fun addItem(
        name: String,
        quantity: String,
        category: GroceryCategory,
        listName: String,
        note: String? = null,
    ) {
        val family = activeFamily.value
        if (family == null) {
            emitMessage("Still connecting to your household. Please wait a moment.")
            return
        }
        viewModelScope.launch {
            repository.addGroceryItem(family, name, quantity, category, listName, note)
                .onSuccess { emitMessage("Added $name to $listName") }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not add item.")) }
        }
    }

    fun toggleItemChecked(item: GroceryItem) {
        val familyId = item.familyId.ifBlank { activeFamily.value?.id.orEmpty() }
        if (familyId.isBlank() || item.id.isBlank()) return
        viewModelScope.launch {
            repository.toggleItemChecked(familyId, item.id, !item.checked)
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not update item.")) }
        }
    }

    fun updateItem(
        item: GroceryItem,
        name: String,
        quantity: String,
        category: GroceryCategory,
        listName: String,
        note: String?,
    ) {
        val familyId = item.familyId.ifBlank { activeFamily.value?.id.orEmpty() }
        if (familyId.isBlank() || item.id.isBlank()) return
        viewModelScope.launch {
            repository.updateGroceryItem(familyId, item.id, name, quantity, category, listName, note)
                .onSuccess { emitMessage("Updated $name") }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not update item.")) }
        }
    }

    fun deleteItem(item: GroceryItem) {
        val familyId = item.familyId.ifBlank { activeFamily.value?.id.orEmpty() }
        if (familyId.isBlank() || item.id.isBlank()) return
        viewModelScope.launch {
            repository.deleteGroceryItem(familyId, item.id)
                .onSuccess { emitMessage("Removed ${item.name}") }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not remove item.")) }
        }
    }

    fun clearCheckedItems() {
        val family = activeFamily.value ?: return
        val checked = (itemsState.value as? UiState.Success)?.data?.filter { it.checked }.orEmpty()
        if (checked.isEmpty()) return
        viewModelScope.launch {
            repository.clearCheckedItems(family.id, checked)
                .onSuccess { count -> emitMessage("Cleared $count checked item${if (count == 1) "" else "s"}") }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not clear checked items.")) }
        }
    }

    fun addMissingIngredientsToList(missing: List<String>) {
        val family = activeFamily.value
        if (family == null) {
            emitMessage("Please wait for your household to finish loading.")
            return
        }
        val currentNames = (itemsState.value as? UiState.Success)?.data
            ?.map { it.name.lowercase() }
            ?.toSet()
            .orEmpty()
        val deduped = missing.filter { it.trim().lowercase() !in currentNames }
        if (deduped.isEmpty()) {
            emitMessage("Everything is already on your shopping list!")
            return
        }
        viewModelScope.launch {
            repository.addMissingIngredientsBatch(family, deduped, listName = "Weekly Market")
                .onSuccess { count ->
                    emitMessage("Added $count ingredient${if (count == 1) "" else "s"} to Weekly Market")
                }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not add ingredients.")) }
        }
    }

    // --- AI Recipe Suggestions ---

    fun generateRecipeSuggestions() {
        val items = (itemsState.value as? UiState.Success)?.data.orEmpty()
        val activeNames = items.filter { !it.checked }.map { it.name }
            .ifEmpty { items.map { it.name } }
        viewModelScope.launch {
            _aiRecipeState.value = AiRecipeUiState.Loading
            try {
                val suggestions = recipeAiService.suggestRecipes(
                    groceryNames = activeNames,
                    preferences = _selectedRecipePrefs.value,
                    cravingNote = _cravingNote.value,
                )
                _aiRecipeState.value = AiRecipeUiState.Success(suggestions)
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_TAG, "Recipe suggestion timed out after fallback", e)
                _aiRecipeState.value = AiRecipeUiState.Error(
                    "Recipe generation timed out. Please check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Failed to generate recipes", e)
                _aiRecipeState.value = AiRecipeUiState.Error(
                    e.localizedMessage ?: "Could not generate recipe suggestions right now."
                )
            }
        }
    }

    fun saveRecipeToFamily(recipe: RecipeSuggestion) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            repository.saveRecipe(family, recipe)
                .onSuccess { emitMessage("Saved \"${recipe.title}\" to ${family.name}") }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not save recipe.")) }
        }
    }

    fun deleteSavedRecipe(recipe: SavedRecipe) {
        val familyId = recipe.familyId.ifBlank { activeFamily.value?.id.orEmpty() }
        if (familyId.isBlank() || recipe.id.isBlank()) return
        viewModelScope.launch {
            repository.deleteRecipe(familyId, recipe.id)
                .onSuccess { emitMessage("Removed \"${recipe.title}\" from cookbook") }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not remove recipe.")) }
        }
    }

    // --- Family Sync Actions ---

    fun switchFamily(familyId: String) {
        _selectedFamilyIdOverride.value = familyId
        viewModelScope.launch {
            repository.setActiveFamily(familyId)
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not switch household.")) }
        }
    }

    fun createFamily(name: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createFamily(name)
                .onSuccess { familyId ->
                    _selectedFamilyIdOverride.value = familyId
                    emitMessage("Created \"$name\"! Share the code to invite family.")
                    onDone(true)
                }
                .onFailure {
                    emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not create household."))
                    onDone(false)
                }
            _isBusy.value = false
        }
    }

    fun joinFamily(inviteCode: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinFamilyByCode(inviteCode)
                .onSuccess { familyId ->
                    _selectedFamilyIdOverride.value = familyId
                    emitMessage("Joined household! Shopping list is now syncing in real time.")
                    onDone(true)
                }
                .onFailure {
                    emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not join household with that code."))
                    onDone(false)
                }
            _isBusy.value = false
        }
    }

    fun renameFamily(familyId: String, newName: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.renameFamily(familyId, newName)
                .onSuccess {
                    emitMessage("Renamed household to \"$newName\"")
                    onDone(true)
                }
                .onFailure {
                    emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not rename household."))
                    onDone(false)
                }
            _isBusy.value = false
        }
    }

    fun leaveFamily(family: Family) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.leaveFamily(family)
                .onSuccess {
                    _selectedFamilyIdOverride.value = null
                    emitMessage("Left ${family.name}")
                }
                .onFailure {
                    emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not leave household."))
                }
            _isBusy.value = false
        }
    }

    fun removeMember(family: Family, memberUid: String, memberName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.removeMember(family, memberUid)
                .onSuccess { emitMessage("Removed $memberName from ${family.name}") }
                .onFailure { emitMessage(extractUserFriendlyFirestoreMessage(it, "Could not remove member.")) }
            _isBusy.value = false
        }
    }

    fun currentUserId(): String = currentUserId

    private fun emitMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }
}

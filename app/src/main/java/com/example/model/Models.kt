package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GroceryCategory(
    val displayName: String,
    val shortLabel: String,
) {
    SEAFOOD("Fish & Seafood", "Seafood"),
    PRODUCE("Fresh Produce", "Produce"),
    PANTRY("Pantry Staples", "Pantry"),
    DAIRY("Dairy & Eggs", "Dairy"),
    BAKERY("Artisan Bakery", "Bakery"),
    SPICES("Herbs & Spices", "Spices"),
    OTHER("Other Goods", "Other");

    companion object {
        fun fromRaw(raw: String?): GroceryCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

val DEFAULT_LIST_NAMES = listOf("Weekly Market", "Fish Counter", "Pantry")

data class QuickStaple(
    val name: String,
    val quantity: String,
    val category: GroceryCategory,
    val listName: String,
)

val QUICK_STAPLES = listOf(
    QuickStaple("Atlantic Salmon", "2 fillets", GroceryCategory.SEAFOOD, "Fish Counter"),
    QuickStaple("Wild Shrimp", "1 lb", GroceryCategory.SEAFOOD, "Fish Counter"),
    QuickStaple("Lemons", "3 whole", GroceryCategory.PRODUCE, "Weekly Market"),
    QuickStaple("Fresh Dill", "1 bunch", GroceryCategory.SPICES, "Weekly Market"),
    QuickStaple("Cherry Tomatoes", "1 pint", GroceryCategory.PRODUCE, "Weekly Market"),
    QuickStaple("Garlic", "1 bulb", GroceryCategory.PRODUCE, "Weekly Market"),
    QuickStaple("Olive Oil", "1 bottle", GroceryCategory.PANTRY, "Pantry"),
    QuickStaple("Sourdough Loaf", "1 loaf", GroceryCategory.BAKERY, "Weekly Market"),
    QuickStaple("Unsalted Butter", "1 stick", GroceryCategory.DAIRY, "Weekly Market"),
    QuickStaple("Sea Salt", "1 jar", GroceryCategory.SPICES, "Pantry"),
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val activeFamilyId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Family(
    @DocumentId val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FamilyInvite(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroceryItem(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val listName: String = "Weekly Market",
    val name: String = "",
    val quantity: String = "1",
    val category: String = GroceryCategory.OTHER.name,
    val checked: Boolean = false,
    val note: String? = null,
    val addedByUid: String = "",
    val addedByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val categoryEnum: GroceryCategory
        get() = GroceryCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class SavedRecipe(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val title: String = "",
    val summary: String = "",
    val prepTimeMinutes: Long = 15L,
    val cookTimeMinutes: Long = 20L,
    val servings: Long = 4L,
    val difficulty: String = "Easy",
    val matchedIngredients: List<String> = emptyList(),
    val missingIngredients: List<String> = emptyList(),
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val savedByUid: String = "",
    val savedByName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class RecipeSuggestion(
    val title: String,
    val summary: String,
    val prepTimeMinutes: Int,
    val cookTimeMinutes: Int,
    val servings: Int,
    val difficulty: String,
    val matchedIngredients: List<String>,
    val missingIngredients: List<String>,
    val ingredients: List<String>,
    val steps: List<String>,
) {
    val totalMinutes: Int get() = prepTimeMinutes + cookTimeMinutes
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiRecipeUiState {
    data object Idle : AiRecipeUiState
    data object Loading : AiRecipeUiState
    data class Success(val recipes: List<RecipeSuggestion>) : AiRecipeUiState
    data class Error(val message: String) : AiRecipeUiState
}

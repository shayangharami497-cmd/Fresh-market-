package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.Family
import com.example.model.GroceryCategory
import com.example.model.GroceryItem
import com.example.model.RecipeSuggestion
import com.example.model.SavedRecipe
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class MarketRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private val random = SecureRandom()

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access Fish Market.")
    }

    private fun currentDisplayName(): String {
        val user = auth.currentUser
        val raw = user?.displayName?.trim().takeUnless { it.isNullOrBlank() }
            ?: user?.email?.substringBefore("@")?.trim().takeUnless { it.isNullOrBlank() }
            ?: "Shopper"
        return raw.take(60)
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(8) {
            repeat(8) {
                append(chars[random.nextInt(chars.length)])
            }
        }
    }

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- Real-Time Observations ---

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { doc ->
                    doc.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeUserFamilies(): Flow<List<Family>> = flow {
        val uid = requireUserId()
        val path = "families"
        emitAll(
            db.collection("families")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Family::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeFamilyItems(familyId: String): Flow<List<GroceryItem>> = flow {
        val uid = requireUserId()
        val path = "families/$familyId/items"
        emitAll(
            db.collection("families").document(familyId).collection("items")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GroceryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<GroceryItem> { it.checked }
                                .thenBy { it.category }
                                .thenByDescending { it.updatedAt?.seconds ?: 0L }
                        )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeSavedRecipes(familyId: String): Flow<List<SavedRecipe>> = flow {
        val uid = requireUserId()
        val path = "families/$familyId/recipes"
        emitAll(
            db.collection("families").document(familyId).collection("recipes")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SavedRecipe::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    // --- Bootstrap & Profile ---

    suspend fun ensureUserAndDefaultFamily(): Result<String> {
        var currentPath = "users"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val displayName = currentDisplayName()
            val userRef = db.collection("users").document(uid)
            currentPath = userRef.path

            val existingUserSnap = userRef.get().await()
            if (!existingUserSnap.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to user?.email?.take(120),
                    "photoUrl" to user?.photoUrl?.toString()?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                userRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to displayName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                user?.email?.take(120)?.let { updates["email"] = it }
                user?.photoUrl?.toString()?.take(500)?.let { updates["photoUrl"] = it }
                userRef.update(updates).await()
            }

            // Ensure the user belongs to at least one household
            currentPath = "families"
            val existingFamilies = db.collection("families")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()

            val activeFamilyId = if (existingFamilies.isEmpty) {
                val firstName = displayName.substringBefore(" ").take(24)
                val createdId = createFamilyInternal("$firstName's Market", uid, displayName)
                createdId
            } else {
                val savedActive = existingUserSnap.getString("activeFamilyId")
                if (savedActive != null && existingFamilies.documents.any { it.id == savedActive }) {
                    savedActive
                } else {
                    existingFamilies.documents.first().id
                }
            }

            userRef.update(
                mapOf(
                    "activeFamilyId" to activeFamilyId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(activeFamilyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun setActiveFamily(familyId: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            require(familyId.isNotBlank()) { "Family ID cannot be blank" }
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            userRef.update(
                mapOf(
                    "activeFamilyId" to familyId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Family Management ---

    private suspend fun createFamilyInternal(
        rawName: String,
        uid: String,
        displayName: String,
    ): String {
        val cleanName = rawName.trim().ifBlank { "Family Market" }.take(60)
        val inviteCode = generateInviteCode()
        val familyRef = db.collection("families").document()
        val familyPayload = mapOf(
            "name" to cleanName,
            "inviteCode" to inviteCode,
            "ownerId" to uid,
            "memberUids" to listOf(uid),
            "memberNames" to mapOf(uid to displayName),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        familyRef.set(familyPayload).await()

        val inviteRef = db.collection("familyInvites").document(inviteCode)
        val invitePayload = mapOf(
            "familyId" to familyRef.id,
            "familyName" to cleanName,
            "ownerId" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
        )
        inviteRef.set(invitePayload).await()
        return familyRef.id
    }

    suspend fun createFamily(name: String): Result<String> {
        val docPath = "families"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Please enter a household name." }
            val familyId = createFamilyInternal(cleanName, uid, currentDisplayName())
            db.collection("users").document(uid).update(
                mapOf(
                    "activeFamilyId" to familyId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinFamilyByCode(rawCode: String): Result<String> {
        var docPath = "familyInvites"
        return try {
            val uid = requireUserId()
            val code = rawCode.trim().uppercase().filter { it.isLetterOrDigit() }
            if (code.length < 6 || code.length > 12) {
                return Result.failure(IllegalArgumentException("Enter a valid 6–12 character invite code."))
            }
            val inviteRef = db.collection("familyInvites").document(code)
            docPath = inviteRef.path
            val inviteSnap = inviteRef.get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No active household found for code $code."))
            }
            val familyId = inviteSnap.getString("familyId")
                ?: return Result.failure(IllegalStateException("Invite record is missing household reference."))

            val familyRef = db.collection("families").document(familyId)
            docPath = familyRef.path

            // Check if already a member (if so, simply switch active family)
            val alreadyMember = try {
                val existingFamily = familyRef.get().await()
                val members = (existingFamily.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                members.contains(uid)
            } catch (_: FirebaseFirestoreException) {
                false
            }

            if (!alreadyMember) {
                val displayName = currentDisplayName()
                familyRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "memberNames.$uid" to displayName,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "activeFamilyId" to familyId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameFamily(familyId: String, newName: String): Result<Unit> {
        val docPath = "families/$familyId"
        return try {
            requireUserId()
            val clean = newName.trim().take(60)
            require(clean.isNotEmpty()) { "Household name cannot be empty." }
            db.document(docPath).update(
                mapOf(
                    "name" to clean,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveFamily(family: Family): Result<Unit> {
        val docPath = "families/${family.id}"
        return try {
            val uid = requireUserId()
            if (family.ownerId == uid) {
                return Result.failure(IllegalArgumentException("The household creator cannot leave their own household."))
            }
            val updatedMembers = family.memberUids.filter { it != uid }
            val updatedNames = family.memberNames.filterKeys { it != uid }
            db.document(docPath).update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberNames" to updatedNames,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeMember(family: Family, memberUidToRemove: String): Result<Unit> {
        val docPath = "families/${family.id}"
        return try {
            val uid = requireUserId()
            if (family.ownerId != uid || memberUidToRemove == uid) {
                return Result.failure(IllegalArgumentException("Only the household creator can remove other members."))
            }
            val updatedMembers = family.memberUids.filter { it != memberUidToRemove }
            val updatedNames = family.memberNames.filterKeys { it != memberUidToRemove }
            db.document(docPath).update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberNames" to updatedNames,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // Automatically propagates updated family.memberUids onto existing items & recipes
    // so newly joined members see existing items instantaneously with flat zero-get() list rules.
    suspend fun syncMemberRosterIfNeeded(
        family: Family,
        items: List<GroceryItem>,
        recipes: List<SavedRecipe>,
    ): Result<Unit> {
        val basePath = "families/${family.id}"
        return try {
            val uid = requireUserId()
            if (!family.memberUids.contains(uid)) return Result.success(Unit)
            val targetSet = family.memberUids.toSet()

            val staleItems = items.filter { it.id.isNotBlank() && it.memberUids.toSet() != targetSet }
            val staleRecipes = recipes.filter { it.id.isNotBlank() && it.memberUids.toSet() != targetSet }
            if (staleItems.isEmpty() && staleRecipes.isEmpty()) return Result.success(Unit)

            val batch = db.batch()
            staleItems.take(200).forEach { item ->
                val ref = db.collection("families").document(family.id).collection("items").document(item.id)
                batch.update(
                    ref,
                    mapOf(
                        "memberUids" to family.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            staleRecipes.take(200).forEach { recipe ->
                val ref = db.collection("families").document(family.id).collection("recipes").document(recipe.id)
                batch.update(
                    ref,
                    mapOf(
                        "memberUids" to family.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, basePath)
            Result.failure(e)
        }
    }

    // --- Grocery Items ---

    suspend fun addGroceryItem(
        family: Family,
        name: String,
        quantity: String,
        category: GroceryCategory,
        listName: String,
        note: String? = null,
    ): Result<Unit> {
        var docPath = "families/${family.id}/items"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Item name cannot be empty." }
            val cleanQty = quantity.trim().ifBlank { "1" }.take(30)
            val cleanList = listName.trim().ifBlank { "Weekly Market" }.take(40)
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
            val roster = family.memberUids.ifEmpty { listOf(uid) }.take(20)

            val docRef = db.collection("families").document(family.id).collection("items").document()
            docPath = docRef.path

            val payload = mapOf<String, Any?>(
                "familyId" to family.id,
                "listName" to cleanList,
                "name" to cleanName,
                "quantity" to cleanQty,
                "category" to category.name,
                "checked" to false,
                "note" to cleanNote,
                "addedByUid" to uid,
                "addedByName" to currentDisplayName(),
                "memberUids" to roster,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMissingIngredientsBatch(
        family: Family,
        ingredients: List<String>,
        listName: String = "Weekly Market",
    ): Result<Int> {
        val basePath = "families/${family.id}/items"
        return try {
            val uid = requireUserId()
            val cleanItems = ingredients.map { it.trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(25)
            if (cleanItems.isEmpty()) return Result.success(0)

            val roster = family.memberUids.ifEmpty { listOf(uid) }.take(20)
            val cleanList = listName.trim().ifBlank { "Weekly Market" }.take(40)
            val adderName = currentDisplayName()

            val batch = db.batch()
            cleanItems.forEach { raw ->
                val guessedCategory = guessCategory(raw)
                val ref = db.collection("families").document(family.id).collection("items").document()
                val payload = mapOf(
                    "familyId" to family.id,
                    "listName" to cleanList,
                    "name" to raw,
                    "quantity" to "1",
                    "category" to guessedCategory.name,
                    "checked" to false,
                    "addedByUid" to uid,
                    "addedByName" to adderName,
                    "memberUids" to roster,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(ref, payload)
            }
            batch.commit().await()
            Result.success(cleanItems.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun toggleItemChecked(familyId: String, itemId: String, checked: Boolean): Result<Unit> {
        val docPath = "families/$familyId/items/$itemId"
        return try {
            requireUserId()
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }
            db.document(docPath).update(
                mapOf(
                    "checked" to checked,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateGroceryItem(
        familyId: String,
        itemId: String,
        name: String,
        quantity: String,
        category: GroceryCategory,
        listName: String,
        note: String?,
    ): Result<Unit> {
        val docPath = "families/$familyId/items/$itemId"
        return try {
            requireUserId()
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Item name cannot be empty." }
            val cleanQty = quantity.trim().ifBlank { "1" }.take(30)
            val cleanList = listName.trim().ifBlank { "Weekly Market" }.take(40)
            val cleanNote = note?.trim()?.take(200)

            val updates = mutableMapOf<String, Any>(
                "name" to cleanName,
                "quantity" to cleanQty,
                "category" to category.name,
                "listName" to cleanList,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanNote.isNullOrEmpty()) {
                updates["note"] = FieldValue.delete()
            } else {
                updates["note"] = cleanNote
            }

            db.document(docPath).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGroceryItem(familyId: String, itemId: String): Result<Unit> {
        val docPath = "families/$familyId/items/$itemId"
        return try {
            requireUserId()
            require(itemId.isNotBlank()) { "Item ID cannot be blank" }
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearCheckedItems(familyId: String, checkedItems: List<GroceryItem>): Result<Int> {
        val basePath = "families/$familyId/items"
        return try {
            requireUserId()
            val toDelete = checkedItems.filter { it.id.isNotBlank() }.take(200)
            if (toDelete.isEmpty()) return Result.success(0)
            val batch = db.batch()
            toDelete.forEach { item ->
                batch.delete(db.collection("families").document(familyId).collection("items").document(item.id))
            }
            batch.commit().await()
            Result.success(toDelete.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, basePath)
            Result.failure(e)
        }
    }

    // --- Saved Family Recipes ---

    suspend fun saveRecipe(family: Family, recipe: RecipeSuggestion): Result<Unit> {
        var docPath = "families/${family.id}/recipes"
        return try {
            val uid = requireUserId()
            val roster = family.memberUids.ifEmpty { listOf(uid) }.take(20)
            val difficulty = when (recipe.difficulty) {
                "Easy", "Medium", "Chef" -> recipe.difficulty
                else -> "Easy"
            }

            val docRef = db.collection("families").document(family.id).collection("recipes").document()
            docPath = docRef.path

            val payload = mapOf(
                "familyId" to family.id,
                "title" to recipe.title.trim().take(100).ifBlank { "Family Dish" },
                "summary" to recipe.summary.trim().take(300).ifBlank { "Fresh meal idea from your list." },
                "prepTimeMinutes" to recipe.prepTimeMinutes.coerceIn(1, 600),
                "cookTimeMinutes" to recipe.cookTimeMinutes.coerceIn(0, 600),
                "servings" to recipe.servings.coerceIn(1, 50),
                "difficulty" to difficulty,
                "matchedIngredients" to recipe.matchedIngredients.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(30),
                "missingIngredients" to recipe.missingIngredients.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(30),
                "ingredients" to recipe.ingredients.map { it.trim().take(120) }.filter { it.isNotEmpty() }.ifEmpty { listOf("Fresh ingredients") }.take(50),
                "steps" to recipe.steps.map { it.trim().take(400) }.filter { it.isNotEmpty() }.ifEmpty { listOf("Cook and serve warm.") }.take(40),
                "savedByUid" to uid,
                "savedByName" to currentDisplayName(),
                "memberUids" to roster,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecipe(familyId: String, recipeId: String): Result<Unit> {
        val docPath = "families/$familyId/recipes/$recipeId"
        return try {
            requireUserId()
            require(recipeId.isNotBlank()) { "Recipe ID cannot be blank" }
            db.document(docPath).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun guessCategory(raw: String): GroceryCategory {
        val lower = raw.lowercase()
        return when {
            listOf("salmon", "cod", "fish", "shrimp", "prawn", "tuna", "trout", "halibut", "clam", "mussel", "oyster", "crab", "scallop", "tilapia", "bass", "anchovy", "squid").any { it in lower } ->
                GroceryCategory.SEAFOOD
            listOf("lemon", "lime", "tomato", "onion", "garlic", "kale", "spinach", "lettuce", "cucumber", "avocado", "potato", "carrot", "celery", "pepper", "zucchini", "broccoli", "shallot", "cabbage", "apple", "berry").any { it in lower } ->
                GroceryCategory.PRODUCE
            listOf("dill", "parsley", "basil", "thyme", "rosemary", "cilantro", "mint", "paprika", "cumin", "oregano", "chili", "flake", "peppercorn", "salt", "bay leaf", "spice", "ginger", "cinnamon").any { it in lower } ->
                GroceryCategory.SPICES
            listOf("butter", "cream", "milk", "cheese", "parmesan", "yogurt", "egg", "feta", "ricotta", "sour cream").any { it in lower } ->
                GroceryCategory.DAIRY
            listOf("bread", "sourdough", "baguette", "roll", "bun", "tortilla", "pita", "brioche", "croissant").any { it in lower } ->
                GroceryCategory.BAKERY
            listOf("oil", "vinegar", "rice", "pasta", "broth", "stock", "sauce", "capers", "olive", "bean", "flour", "sugar", "soy", "wine", "honey", "mustard", "can").any { it in lower } ->
                GroceryCategory.PANTRY
            else -> GroceryCategory.OTHER
        }
    }
}

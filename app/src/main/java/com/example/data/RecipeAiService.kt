package com.example.data

import android.util.Log
import com.example.model.RecipeSuggestion
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val AI_TAG = "RecipeAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class RecipeAiService {

    private val recipesResponseSchema = Schema.obj(
        properties = mapOf(
            "recipes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Appetizing recipe title"),
                        "summary" to Schema.string(description = "One-sentence description of the dish"),
                        "prepTimeMinutes" to Schema.integer(description = "Prep time in minutes"),
                        "cookTimeMinutes" to Schema.integer(description = "Cook time in minutes"),
                        "servings" to Schema.integer(description = "Number of servings"),
                        "difficulty" to Schema.enumeration(
                            values = listOf("Easy", "Medium", "Chef"),
                            description = "Difficulty level"
                        ),
                        "matchedIngredients" to Schema.array(
                            items = Schema.string(),
                            description = "Ingredients from the user's shopping list used in this recipe"
                        ),
                        "missingIngredients" to Schema.array(
                            items = Schema.string(),
                            description = "Extra ingredients needed that are not on the user's shopping list"
                        ),
                        "ingredients" to Schema.array(
                            items = Schema.string(),
                            description = "Complete ingredient list with measurements"
                        ),
                        "steps" to Schema.array(
                            items = Schema.string(),
                            description = "Clear sequential cooking steps"
                        ),
                    )
                ),
                description = "Three distinct home-cooked recipe ideas"
            )
        )
    )

    private val systemPrompt = content {
        text(
            "You are the head coastal chef for Fish Market, a family grocery app. " +
                "Suggest 3 practical, delicious, family-friendly recipes that maximize the ingredients " +
                "from the user's shopping list. Clearly separate matchedIngredients (already on their list) " +
                "and missingIngredients (items they still need to buy, keep concise like 'Fresh thyme' or 'Capers'). " +
                "Keep ingredient counts reasonable and cooking steps crisp, warm, and easy to follow."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = recipesResponseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt,
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(AI_TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun suggestRecipes(
        groceryNames: List<String>,
        preferences: Set<String>,
        cravingNote: String,
    ): List<RecipeSuggestion> {
        val cleanedItems = groceryNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val pantryContext = if (cleanedItems.isEmpty()) {
            "The family shopping list is currently empty. Suggest 3 classic fresh fish-market family dinners."
        } else {
            "Family shopping list items: ${cleanedItems.joinToString(", ")}."
        }
        val prefContext = if (preferences.isEmpty()) {
            "Preferences: Balanced family dinners."
        } else {
            "Preferences: ${preferences.joinToString(", ")}."
        }
        val noteContext = cravingNote.trim().takeIf { it.isNotEmpty() }
            ?.let { "Extra family request: $it." }
            .orEmpty()

        val prompt = listOf(pantryContext, prefContext, noteContext, "Return exactly 3 distinct recipes.")
            .filter { it.isNotBlank() }
            .joinToString("\n")

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Recipe generator returned an empty response.")
        }

        return parseRecipesJson(jsonString)
    }

    private fun parseRecipesJson(rawJson: String): List<RecipeSuggestion> {
        val root = JSONObject(rawJson)
        val array = root.optJSONArray("recipes") ?: JSONArray()
        val results = mutableListOf<RecipeSuggestion>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val difficultyRaw = obj.optString("difficulty", "Easy")
            val difficulty = when (difficultyRaw) {
                "Easy", "Medium", "Chef" -> difficultyRaw
                else -> "Easy"
            }
            results.add(
                RecipeSuggestion(
                    title = obj.optString("title", "Fresh Market Catch").trim(),
                    summary = obj.optString("summary", "A bright coastal meal.").trim(),
                    prepTimeMinutes = obj.optInt("prepTimeMinutes", 15).coerceIn(1, 600),
                    cookTimeMinutes = obj.optInt("cookTimeMinutes", 20).coerceIn(0, 600),
                    servings = obj.optInt("servings", 4).coerceIn(1, 50),
                    difficulty = difficulty,
                    matchedIngredients = obj.optJSONArray("matchedIngredients").toStringList(),
                    missingIngredients = obj.optJSONArray("missingIngredients").toStringList(),
                    ingredients = obj.optJSONArray("ingredients").toStringList(),
                    steps = obj.optJSONArray("steps").toStringList(),
                )
            )
        }
        if (results.isEmpty()) {
            throw IllegalStateException("No recipes could be parsed from the response.")
        }
        return results
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length())
            .mapNotNull { idx -> optString(idx).trim().takeIf { it.isNotEmpty() } }
    }
}

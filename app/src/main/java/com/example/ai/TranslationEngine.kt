package com.example.ai

import android.util.Log
import com.example.model.DetectedTextBlock
import com.example.model.ScreenTranslationResult
import com.example.model.TranslatedBlock
import com.example.model.TranslationDirection
import com.example.model.TranslationStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "TranslationEngine"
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

sealed interface TranslationOutcome {
    data class Success(val result: ScreenTranslationResult) : TranslationOutcome
    data class Error(val message: String) : TranslationOutcome
}

class TranslationEngine {

    private val screenResultSchema = Schema.obj(
        properties = mapOf(
            "detectedSourceLanguage" to Schema.string(description = "Detected source language name, e.g. English or Hindi"),
            "targetLanguage" to Schema.string(description = "Target language name, e.g. Hindi or English"),
            "combinedTranslation" to Schema.string(description = "Full natural conversational translation of all text blocks combined"),
            "blocks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.integer(description = "Matching block ID from input"),
                        "translated" to Schema.string(description = "Natural conversational translation of this block")
                    )
                ),
                description = "Per-block translations matching the input block IDs"
            ),
            "note" to Schema.string(
                description = "Optional brief tone or slang tip (max 1 short sentence)",
                nullable = true
            )
        ),
        optionalProperties = listOf("note")
    )

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = screenResultSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun fastTextConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 1024
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryStructuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackStructuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val fastSubtitleModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = fastTextConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun translateText(
        text: String,
        direction: TranslationDirection,
        style: TranslationStyle,
        isReplyMode: Boolean = false
    ): TranslationOutcome {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return TranslationOutcome.Error("Enter or capture some text to translate.")
        }

        val block = DetectedTextBlock(
            id = 1,
            text = cleaned,
            bounds = com.example.model.NormalizedBounds(0f, 0f, 1f, 1f),
            isDevanagari = cleaned.any { it in '\u0900'..'\u097F' }
        )
        return translateBlocks(
            blocks = listOf(block),
            direction = direction,
            style = style,
            isReplyMode = isReplyMode
        )
    }

    suspend fun translateSubtitleFast(
        text: String,
        direction: TranslationDirection,
        style: TranslationStyle
    ): TranslationOutcome {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return TranslationOutcome.Error("No visible caption text detected.")
        }
        val targetHint = resolveTargetInstruction(direction, style, cleaned.any { it in '\u0900'..'\u097F' })
        val prompt = """
            You are ScreenLingo, a fast subtitle translator for short videos and Reels.
            Translate the following visible caption naturally and concisely.
            $targetHint
            Return ONLY the translated caption text with no quotes or preamble.

            Caption:
            $cleaned
        """.trimIndent()

        return try {
            val buffer = StringBuilder()
            withTimeout(15_000L) {
                fastSubtitleModel.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
            }
            val translated = buffer.toString().trim()
            if (translated.isBlank()) {
                TranslationOutcome.Error("Translation returned empty output.")
            } else {
                val isDevanagari = cleaned.any { it in '\u0900'..'\u097F' }
                val sourceLang = if (isDevanagari) "Hindi" else "English"
                val targetLang = when (direction) {
                    TranslationDirection.EN_TO_HI -> if (style == TranslationStyle.HINGLISH) "Hinglish" else "Hindi"
                    TranslationDirection.HI_TO_EN -> "English"
                    TranslationDirection.AUTO -> if (isDevanagari) "English" else if (style == TranslationStyle.HINGLISH) "Hinglish" else "Hindi"
                }
                TranslationOutcome.Success(
                    ScreenTranslationResult(
                        detectedSourceLanguage = sourceLang,
                        targetLanguage = targetLang,
                        combinedOriginal = cleaned,
                        combinedTranslation = translated,
                        blocks = listOf(TranslatedBlock(1, cleaned, translated))
                    )
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Fast subtitle translation timed out", e)
            TranslationOutcome.Error("Translation timed out. Check your connection and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Fast subtitle translation failed", e)
            TranslationOutcome.Error(friendlyErrorMessage(e))
        }
    }

    suspend fun translateBlocks(
        blocks: List<DetectedTextBlock>,
        direction: TranslationDirection,
        style: TranslationStyle,
        isReplyMode: Boolean = false
    ): TranslationOutcome {
        val validBlocks = blocks.filter { it.text.isNotBlank() }
        if (validBlocks.isEmpty()) {
            return TranslationOutcome.Error("No readable text found on screen.")
        }

        val combinedOriginal = validBlocks.joinToString("\n") { it.text.trim() }
        val mostlyDevanagari = validBlocks.count { it.isDevanagari } > validBlocks.size / 2
        val directionInstruction = if (isReplyMode) {
            "This is a chat reply drafted in Hindi, Hinglish, or mixed text. Translate it into natural, ready-to-send English matching a ${style.label.lowercase()} tone."
        } else {
            resolveTargetInstruction(direction, style, mostlyDevanagari)
        }

        val inputJson = JSONArray().apply {
            validBlocks.forEach { block ->
                put(JSONObject().apply {
                    put("id", block.id)
                    put("text", block.text.trim())
                })
            }
        }.toString()

        val prompt = """
            You are ScreenLingo, an expert bilingual translator specializing in natural, conversational Hindi and English.
            Avoid stiff literal word-for-word replacements. Preserve slang, emotion, emojis, and everyday chat context.
            Ignore UI clutter only if completely meaningless; translate every provided block accurately keeping its exact ID.

            Task:
            $directionInstruction

            Input blocks JSON:
            $inputJson
        """.trimIndent()

        return try {
            val jsonString = runWithFallback(
                primary = primaryStructuredModel,
                fallback = fallbackStructuredModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return TranslationOutcome.Error("Model returned an empty response.")
            }

            val parsed = parseStructuredResult(jsonString, validBlocks, combinedOriginal)
            TranslationOutcome.Success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Translation timed out after fallback attempt", e)
            TranslationOutcome.Error("Translation timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Translation failed", e)
            TranslationOutcome.Error(friendlyErrorMessage(e))
        }
    }

    private fun parseStructuredResult(
        jsonString: String,
        originalBlocks: List<DetectedTextBlock>,
        combinedOriginal: String
    ): ScreenTranslationResult {
        val json = JSONObject(jsonString)
        val sourceLang = json.optString("detectedSourceLanguage", "Auto").ifBlank { "Auto" }
        val targetLang = json.optString("targetLanguage", "Hindi").ifBlank { "Hindi" }
        val combinedTranslation = json.optString("combinedTranslation", "").trim()
        val note = if (json.isNull("note")) null else json.optString("note").takeIf { it.isNotBlank() }

        val originalById = originalBlocks.associateBy { it.id }
        val translatedBlocks = mutableListOf<TranslatedBlock>()
        val blocksArray = json.optJSONArray("blocks")
        if (blocksArray != null) {
            for (i in 0 until blocksArray.length()) {
                val item = blocksArray.optJSONObject(i) ?: continue
                val id = item.optInt("id", -1)
                val translated = item.optString("translated", "").trim()
                val original = originalById[id]
                if (original != null && translated.isNotEmpty()) {
                    translatedBlocks.add(
                        TranslatedBlock(
                            id = id,
                            original = original.text,
                            translated = translated,
                            bounds = original.bounds
                        )
                    )
                }
            }
        }

        val finalBlocks = if (translatedBlocks.isNotEmpty()) {
            translatedBlocks
        } else {
            listOf(
                TranslatedBlock(
                    id = originalBlocks.first().id,
                    original = combinedOriginal,
                    translated = combinedTranslation.ifBlank { combinedOriginal },
                    bounds = originalBlocks.first().bounds
                )
            )
        }

        val finalCombined = combinedTranslation.ifBlank {
            finalBlocks.joinToString("\n") { it.translated }
        }

        return ScreenTranslationResult(
            detectedSourceLanguage = sourceLang,
            targetLanguage = targetLang,
            combinedOriginal = combinedOriginal,
            combinedTranslation = finalCombined,
            blocks = finalBlocks,
            note = note
        )
    }

    private fun resolveTargetInstruction(
        direction: TranslationDirection,
        style: TranslationStyle,
        looksDevanagari: Boolean
    ): String {
        val styleRule = when (style) {
            TranslationStyle.CONVERSATIONAL -> "Use natural, warm, conversational everyday language."
            TranslationStyle.HINGLISH -> "When translating into Hindi, write natural Hinglish in Roman script (e.g., 'Kya haal hai, bro?') so it feels effortless for social chats."
            TranslationStyle.FORMAL -> "Use polite, clear, and respectful language suitable for work or formal replies."
        }
        val langRule = when (direction) {
            TranslationDirection.EN_TO_HI -> if (style == TranslationStyle.HINGLISH) {
                "Translate into natural Hinglish (Roman script Hindi)."
            } else {
                "Translate into natural Hindi (Devanagari script)."
            }
            TranslationDirection.HI_TO_EN -> "Translate from Hindi/Hinglish into natural, fluent English."
            TranslationDirection.AUTO -> if (looksDevanagari) {
                "Auto-detect the source language. Since it looks like Hindi/Devanagari, translate it into natural English."
            } else {
                val hiTarget = if (style == TranslationStyle.HINGLISH) "Hinglish (Roman script)" else "Hindi (Devanagari script)"
                "Auto-detect the source language. If it is Hindi or Hinglish, translate into English. Otherwise translate into natural $hiTarget."
            }
        }
        return "$langRule $styleRule"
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
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun friendlyErrorMessage(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            "app check" in raw.lowercase() || "403" in raw ->
                "AI verification failed (App Check 403). Verify Firebase setup and try again."
            "429" in raw || "quota" in raw.lowercase() ->
                "Translation limit reached briefly. Please wait a moment and retry."
            "network" in raw.lowercase() || "unable to resolve host" in raw.lowercase() ->
                "No internet connection. Connect to translate with natural AI."
            else -> raw.ifBlank { "Unable to translate right now. Please try again." }
        }
    }
}

package com.example.chess.review

import android.util.Log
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
import org.json.JSONObject

private const val TAG = "AiGameCoachService"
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

data class AiMoveNote(
    val plyIndex: Int,
    val classification: MoveClassification?,
    val feedback: String
)

data class AiGameReviewPayload(
    val summary: AiCoachingSummary,
    val moveNotes: Map<Int, AiMoveNote>
)

class AiGameCoachService {

    private val classificationValues = MoveClassification.entries.map { it.apiKey }

    private val reviewSchema = Schema.obj(
        properties = mapOf(
            "openingName" to Schema.string(description = "Recognized chess opening name, or 'Unusual Opening'"),
            "headline" to Schema.string(description = "Short punchy 4-8 word summary title of the game"),
            "overallSummary" to Schema.string(description = "2-3 sentence friendly grandmaster-style overview highlighting the turning points"),
            "whiteTakeaway" to Schema.string(description = "One concrete, actionable coaching tip for White"),
            "blackTakeaway" to Schema.string(description = "One concrete, actionable coaching tip for Black"),
            "moveReviews" to Schema.array(
                description = "Per-move coaching notes for key moves (all blunders, mistakes, inaccuracies, brilliant, great moves, plus notable turning points)",
                items = Schema.obj(
                    properties = mapOf(
                        "plyIndex" to Schema.integer(description = "0-based ply index matching the input list"),
                        "classification" to Schema.enumeration(
                            values = classificationValues,
                            description = "Move label matching the tactical analysis; only upgrade to BRILLIANT if truly sacrificial/strong"
                        ),
                        "feedback" to Schema.string(description = "Clear 1-2 sentence explanation of why the move was strong or flawed and what plan/alternative matters")
                    )
                )
            )
        )
    )

    private val coachSystemInstruction = content {
        text(
            "You are PomChess Coach, an encouraging, razor-sharp chess grandmaster reviewing a player's game. " +
                "Base your analysis strictly on the provided move list and engine evaluations (do NOT invent pieces or illegal moves). " +
                "Keep classifications faithful to the engine centipawn loss and tags; only use BRILLIANT for genuinely strong sacrifices. " +
                "Explain threats, tactics, development, king safety, and better alternatives clearly in plain chess language."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = coachSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = reviewSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateReview(report: GameReviewReport): AiGameReviewPayload {
        val prompt = buildPrompt(report)

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI coach returned an empty review.")
        }

        return parseReviewJson(jsonText)
    }

    private fun buildPrompt(report: GameReviewReport): String {
        val annotated = ChessReviewAnalyzer.buildAnnotatedPgn(report)
        // Prioritize key moments + opening/closing moves if game is very long so JSON stays concise & under token budget
        val total = report.moves.size
        val scopeNote = if (total > 32) {
            "This is a long game ($total plies). Return moveReviews for all BLUNDER, MISTAKE, BRILLIANT, GREAT, and the most instructive INACCURACY or BEST moves (max 24 entries)."
        } else {
            "Return moveReviews covering every key moment (all BRILLIANT, GREAT, INACCURACY, MISTAKE, BLUNDER moves) plus brief notes for notable BEST/BOOK moves."
        }
        return """
            Review this completed or in-progress chess game and return structured coaching JSON.
            $scopeNote
            
            $annotated
        """.trimIndent()
    }

    private fun parseReviewJson(rawJson: String): AiGameReviewPayload {
        val root = JSONObject(rawJson)
        val summary = AiCoachingSummary(
            openingName = root.optString("openingName", "Chess Game").ifBlank { "Chess Game" },
            headline = root.optString("headline", "Game Review Complete").ifBlank { "Game Review Complete" },
            overallSummary = root.optString("overallSummary", ""),
            whiteTakeaway = root.optString("whiteTakeaway", ""),
            blackTakeaway = root.optString("blackTakeaway", "")
        )

        val notes = mutableMapOf<Int, AiMoveNote>()
        val moveArray = root.optJSONArray("moveReviews")
        if (moveArray != null) {
            for (i in 0 until moveArray.length()) {
                val item = moveArray.optJSONObject(i) ?: continue
                val ply = item.optInt("plyIndex", -1)
                if (ply < 0) continue
                val feedback = item.optString("feedback", "").trim()
                if (feedback.isEmpty()) continue
                val cls = MoveClassification.fromApiKey(item.optString("classification", ""))
                notes[ply] = AiMoveNote(
                    plyIndex = ply,
                    classification = cls,
                    feedback = feedback
                )
            }
        }
        return AiGameReviewPayload(summary = summary, moveNotes = notes)
    }
}

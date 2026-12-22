package com.example.chess.review

import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPosition
import com.example.chess.model.PieceColor

enum class MoveClassification(
    val label: String,
    val symbol: String,
    val apiKey: String,
    val isKeyMoment: Boolean
) {
    BRILLIANT("Brilliant", "!!", "BRILLIANT", isKeyMoment = true),
    GREAT("Great", "!", "GREAT", isKeyMoment = true),
    BEST("Best", "★", "BEST", isKeyMoment = false),
    EXCELLENT("Excellent", "✓", "EXCELLENT", isKeyMoment = false),
    GOOD("Good", "○", "GOOD", isKeyMoment = false),
    BOOK("Book", "B", "BOOK", isKeyMoment = false),
    INACCURACY("Inaccuracy", "?!", "INACCURACY", isKeyMoment = true),
    MISTAKE("Mistake", "?", "MISTAKE", isKeyMoment = true),
    BLUNDER("Blunder", "??", "BLUNDER", isKeyMoment = true);

    companion object {
        fun fromApiKey(value: String?): MoveClassification? {
            if (value.isNullOrBlank()) return null
            val normalized = value.trim().uppercase()
            return entries.firstOrNull { it.apiKey == normalized || it.name == normalized }
        }
    }
}

data class GameReviewRequest(
    val title: String,
    val whitePlayerName: String,
    val blackPlayerName: String,
    val resultSummary: String,
    val movesUci: List<String>,
    val startFlipped: Boolean = false
)

data class ReviewedMove(
    val plyIndex: Int, // 0-based index into moves list
    val moveNumber: Int,
    val mover: PieceColor,
    val san: String,
    val uci: String,
    val playedMove: ChessMove,
    val positionBefore: ChessPosition,
    val positionAfter: ChessPosition,
    val evalBeforeWhiteCp: Int,
    val evalAfterWhiteCp: Int,
    val bestMoveSan: String,
    val bestMoveUci: String,
    val bestMove: ChessMove?,
    val bestEvalWhiteCp: Int,
    val centipawnLoss: Int,
    val accuracy: Double,
    val isSacrificeCandidate: Boolean,
    val classification: MoveClassification,
    val aiFeedback: String? = null
) {
    val isPlayedBest: Boolean
        get() = bestMoveUci.isNotEmpty() && uci.equals(bestMoveUci, ignoreCase = true)
}

data class PlayerReviewStats(
    val playerName: String,
    val accuracyPercent: Double,
    val counts: Map<MoveClassification, Int>
) {
    fun countOf(classification: MoveClassification): Int = counts[classification] ?: 0
}

data class AiCoachingSummary(
    val openingName: String,
    val headline: String,
    val overallSummary: String,
    val whiteTakeaway: String,
    val blackTakeaway: String
)

data class GameReviewReport(
    val request: GameReviewRequest,
    val initialPosition: ChessPosition,
    val moves: List<ReviewedMove>,
    val whiteStats: PlayerReviewStats,
    val blackStats: PlayerReviewStats,
    val aiSummary: AiCoachingSummary? = null
) {
    fun positionAtStep(step: Int): ChessPosition {
        if (step <= 0 || moves.isEmpty()) return initialPosition
        return moves[(step - 1).coerceIn(0, moves.lastIndex)].positionAfter
    }

    fun reviewedMoveAtStep(step: Int): ReviewedMove? {
        if (step <= 0 || step > moves.size) return null
        return moves[step - 1]
    }
}

sealed interface AiCoachStatus {
    data object Idle : AiCoachStatus
    data object Generating : AiCoachStatus
    data object Ready : AiCoachStatus
    data class Error(val message: String) : AiCoachStatus
}

data class GameReviewUiState(
    val isAnalyzingEngine: Boolean = true,
    val analyzedPlies: Int = 0,
    val totalPlies: Int = 0,
    val engineError: String? = null,
    val report: GameReviewReport? = null,
    val aiStatus: AiCoachStatus = AiCoachStatus.Idle,
    val currentStep: Int = 0, // 0 = starting position, 1..moves.size = after ply
    val isBoardFlipped: Boolean = false
)

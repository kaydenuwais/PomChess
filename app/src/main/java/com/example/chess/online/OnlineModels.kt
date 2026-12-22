package com.example.chess.online

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MatchStatus {
    WAITING,
    ACTIVE,
    FINISHED,
    ABANDONED;

    companion object {
        fun fromRaw(raw: String): MatchStatus =
            entries.firstOrNull { it.name == raw } ?: WAITING
    }
}

enum class MatchOutcome {
    NONE,
    CHECKMATE,
    STALEMATE,
    INSUFFICIENT_MATERIAL,
    RESIGNATION,
    DRAW;

    companion object {
        fun fromRaw(raw: String): MatchOutcome = when (raw) {
            "" -> NONE
            else -> entries.firstOrNull { it.name == raw } ?: NONE
        }
    }
}

@Keep
@IgnoreExtraProperties
data class OnlineMatch(
    @DocumentId val id: String = "",
    val joinCode: String = "",
    val status: String = MatchStatus.WAITING.name,
    val hostUid: String = "",
    val whiteUid: String = "",
    val whiteName: String = "",
    val blackUid: String = "",
    val blackName: String = "",
    val memberUids: List<String> = emptyList(),
    val fen: String = "",
    val turn: String = "WHITE",
    val moveCount: Long = 0L,
    val lastMoveUci: String = "",
    val lastMoveSan: String = "",
    val movesUci: List<String> = emptyList(),
    val outcome: String = "",
    val winnerUid: String = "",
    val drawOfferedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): MatchStatus = MatchStatus.fromRaw(status)
    fun parsedOutcome(): MatchOutcome = MatchOutcome.fromRaw(outcome)
}

sealed interface OnlineListState<out T> {
    data object Loading : OnlineListState<Nothing>
    data class Success<T>(val data: T) : OnlineListState<T>
    data class Error(val message: String) : OnlineListState<Nothing>
}

package com.example.chess.review

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "GameReviewViewModel"

class GameReviewViewModel(
    private val request: GameReviewRequest,
    private val coachService: AiGameCoachService = AiGameCoachService()
) : ViewModel() {

    private var reviewJob: Job? = null

    private val _uiState = MutableStateFlow(
        GameReviewUiState(
            isAnalyzingEngine = true,
            totalPlies = request.movesUci.size,
            isBoardFlipped = request.startFlipped
        )
    )
    val uiState: StateFlow<GameReviewUiState> = _uiState.asStateFlow()

    init {
        startFullReview()
    }

    fun startFullReview() {
        reviewJob?.cancel()
        if (request.movesUci.isEmpty()) {
            _uiState.update {
                it.copy(
                    isAnalyzingEngine = false,
                    engineError = "Play at least one move before starting a game review.",
                    aiStatus = AiCoachStatus.Idle
                )
            }
            return
        }

        reviewJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzingEngine = true,
                    analyzedPlies = 0,
                    totalPlies = request.movesUci.size,
                    engineError = null,
                    aiStatus = AiCoachStatus.Idle
                )
            }

            val engineReport = try {
                withContext(Dispatchers.Default) {
                    ChessReviewAnalyzer.analyzeGame(request) { done, total ->
                        _uiState.update {
                            it.copy(analyzedPlies = done, totalPlies = total)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Local engine review failed", e)
                _uiState.update {
                    it.copy(
                        isAnalyzingEngine = false,
                        engineError = e.localizedMessage ?: "Failed to evaluate game moves."
                    )
                }
                return@launch
            }

            val initialFocusStep = findFirstKeyMomentStep(engineReport) ?: engineReport.moves.size
            _uiState.update {
                it.copy(
                    isAnalyzingEngine = false,
                    report = engineReport,
                    currentStep = initialFocusStep,
                    aiStatus = AiCoachStatus.Generating
                )
            }

            fetchAiCoaching(engineReport)
        }
    }

    fun retryAiCoaching() {
        val currentReport = _uiState.value.report ?: run {
            startFullReview()
            return
        }
        reviewJob?.cancel()
        reviewJob = viewModelScope.launch {
            _uiState.update { it.copy(aiStatus = AiCoachStatus.Generating) }
            fetchAiCoaching(currentReport)
        }
    }

    private suspend fun fetchAiCoaching(baseReport: GameReviewReport) {
        try {
            val payload = coachService.generateReview(baseReport)
            val mergedMoves = baseReport.moves.map { move ->
                val note = payload.moveNotes[move.plyIndex]
                if (note == null) {
                    move
                } else {
                    // Only let Gemini refine non-extreme nuances (e.g., Brilliant vs Best), never mask a huge blunder
                    val mergedClass = refineClassification(move, note.classification)
                    move.copy(
                        classification = mergedClass,
                        aiFeedback = note.feedback
                    )
                }
            }

            val whiteMoves = mergedMoves.filter { it.mover == com.example.chess.model.PieceColor.WHITE }
            val blackMoves = mergedMoves.filter { it.mover == com.example.chess.model.PieceColor.BLACK }

            val mergedReport = baseReport.copy(
                moves = mergedMoves,
                whiteStats = baseReport.whiteStats.copy(
                    counts = whiteMoves.groupingBy { it.classification }.eachCount()
                ),
                blackStats = baseReport.blackStats.copy(
                    counts = blackMoves.groupingBy { it.classification }.eachCount()
                ),
                aiSummary = payload.summary
            )

            _uiState.update {
                it.copy(
                    report = mergedReport,
                    aiStatus = AiCoachStatus.Ready
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI game review timed out", e)
            _uiState.update {
                it.copy(aiStatus = AiCoachStatus.Error("AI review timed out. Tap Retry to try again."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI game review failed", e)
            val rawMessage = e.localizedMessage ?: "Unable to generate AI coaching feedback."
            val displayMessage = if ("app check" in rawMessage.lowercase()) {
                "$rawMessage Restart the app so the latest security token is loaded, then tap Retry."
            } else {
                rawMessage
            }
            _uiState.update {
                it.copy(aiStatus = AiCoachStatus.Error(displayMessage))
            }
        }
    }

    private fun refineClassification(
        move: ReviewedMove,
        suggested: MoveClassification?
    ): MoveClassification {
        if (suggested == null) return move.classification
        // Protect objective engine verdicts for major blunders/mistakes and brilliant sacrifices
        if (move.classification == MoveClassification.BLUNDER && suggested != MoveClassification.BLUNDER) {
            return move.classification
        }
        if (suggested == MoveClassification.BRILLIANT && (!move.isSacrificeCandidate || move.centipawnLoss > 35)) {
            return move.classification
        }
        if (suggested == MoveClassification.BLUNDER && move.centipawnLoss < 180) {
            return move.classification
        }
        return suggested
    }

    private fun findFirstKeyMomentStep(report: GameReviewReport): Int? {
        val priority = report.moves.firstOrNull {
            it.classification == MoveClassification.BLUNDER ||
                it.classification == MoveClassification.BRILLIANT
        } ?: report.moves.firstOrNull { it.classification.isKeyMoment }
        return priority?.let { it.plyIndex + 1 }
    }

    fun jumpToStep(step: Int) {
        val maxStep = _uiState.value.report?.moves?.size ?: 0
        _uiState.update { it.copy(currentStep = step.coerceIn(0, maxStep)) }
    }

    fun stepFirst() = jumpToStep(0)

    fun stepPrevious() = jumpToStep(_uiState.value.currentStep - 1)

    fun stepNext() = jumpToStep(_uiState.value.currentStep + 1)

    fun stepLast() {
        val maxStep = _uiState.value.report?.moves?.size ?: 0
        jumpToStep(maxStep)
    }

    fun jumpToNextKeyMoment() {
        val report = _uiState.value.report ?: return
        if (report.moves.isEmpty()) return
        val currentIdx = _uiState.value.currentStep - 1
        val after = report.moves.firstOrNull { it.plyIndex > currentIdx && it.classification.isKeyMoment }
        val target = after ?: report.moves.firstOrNull { it.classification.isKeyMoment }
        if (target != null) {
            jumpToStep(target.plyIndex + 1)
        } else {
            stepNext()
        }
    }

    fun jumpToFirstClassification(color: com.example.chess.model.PieceColor, classification: MoveClassification) {
        val report = _uiState.value.report ?: return
        val currentIdx = _uiState.value.currentStep - 1
        val candidates = report.moves.filter { it.mover == color && it.classification == classification }
        if (candidates.isEmpty()) return
        val next = candidates.firstOrNull { it.plyIndex > currentIdx } ?: candidates.first()
        jumpToStep(next.plyIndex + 1)
    }

    fun flipBoard() {
        _uiState.update { it.copy(isBoardFlipped = !it.isBoardFlipped) }
    }

    override fun onCleared() {
        super.onCleared()
        reviewJob?.cancel()
    }
}

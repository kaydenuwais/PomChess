package com.example.chess.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.engine.ChessAiEngine
import com.example.chess.engine.ChessRules
import com.example.chess.model.AiDifficulty
import com.example.chess.model.BoardPalette
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPosition
import com.example.chess.model.GameMode
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.Square
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ChessSoundCue {
    MOVE,
    CAPTURE,
    CHECK,
    GAME_OVER
}

data class ChessUiState(
    val position: ChessPosition = ChessRules.createInitialPosition(),
    val gameStatus: GameStatus = GameStatus.ONGOING,
    val gameMode: GameMode = GameMode.VS_AI,
    val aiDifficulty: AiDifficulty = AiDifficulty.CLUB,
    val boardPalette: BoardPalette = BoardPalette.SLATE_GREEN,
    val isBoardFlipped: Boolean = false,
    val selectedSquare: Square? = null,
    val legalMovesForSelected: List<ChessMove> = emptyList(),
    val pendingPromotionMoves: List<ChessMove>? = null,
    val isAiThinking: Boolean = false,
    val showGameOverDialog: Boolean = false,
    val canUndo: Boolean = false,
    val checkedKingSquare: Square? = null
)

class ChessViewModel : ViewModel() {

    private val undoStack = ArrayDeque<ChessPosition>()
    private var aiJob: Job? = null

    private val _uiState = MutableStateFlow(ChessUiState())
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    private val _cues = MutableSharedFlow<ChessSoundCue>(extraBufferCapacity = 4)
    val cues: SharedFlow<ChessSoundCue> = _cues.asSharedFlow()

    fun onSquareTapped(square: Square) {
        val state = _uiState.value
        if (state.gameStatus.isGameOver || state.isAiThinking || state.pendingPromotionMoves != null) {
            return
        }
        if (state.gameMode == GameMode.VS_AI && state.position.turn != PieceColor.WHITE) {
            return
        }

        val currentSelected = state.selectedSquare
        if (currentSelected != null) {
            if (currentSelected == square) {
                clearSelection()
                return
            }

            val matchingMoves = state.legalMovesForSelected.filter { it.to == square }
            if (matchingMoves.isNotEmpty()) {
                if (matchingMoves.size > 1) {
                    _uiState.update { it.copy(pendingPromotionMoves = matchingMoves) }
                } else {
                    commitHumanMove(matchingMoves.first())
                }
                return
            }
        }

        val tappedPiece = state.position.pieceAt(square)
        if (tappedPiece != null && tappedPiece.color == state.position.turn) {
            val legalMoves = ChessRules.generateLegalMovesForSquare(state.position, square)
            _uiState.update {
                it.copy(
                    selectedSquare = square,
                    legalMovesForSelected = legalMoves
                )
            }
        } else {
            clearSelection()
        }
    }

    fun onPromotionSelected(pieceType: PieceType) {
        val pending = _uiState.value.pendingPromotionMoves ?: return
        val chosenMove = pending.firstOrNull { it.promotion == pieceType } ?: return
        commitHumanMove(chosenMove)
    }

    fun onPromotionDismissed() {
        _uiState.update { it.copy(pendingPromotionMoves = null) }
    }

    fun setGameMode(mode: GameMode) {
        val current = _uiState.value
        if (current.gameMode == mode) return

        aiJob?.cancel()
        _uiState.update {
            it.copy(
                gameMode = mode,
                isAiThinking = false,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = null
            )
        }

        val updated = _uiState.value
        if (mode == GameMode.VS_AI &&
            !updated.gameStatus.isGameOver &&
            updated.position.turn == PieceColor.BLACK
        ) {
            triggerAiTurn(updated.position, updated.aiDifficulty)
        }
    }

    fun setAiDifficulty(difficulty: AiDifficulty) {
        _uiState.update { it.copy(aiDifficulty = difficulty) }
    }

    fun toggleBoardPalette() {
        _uiState.update {
            val next = if (it.boardPalette == BoardPalette.SLATE_GREEN) {
                BoardPalette.WARM_WALNUT
            } else {
                BoardPalette.SLATE_GREEN
            }
            it.copy(boardPalette = next)
        }
    }

    fun flipBoard() {
        _uiState.update { it.copy(isBoardFlipped = !it.isBoardFlipped) }
    }

    fun newGame() {
        aiJob?.cancel()
        undoStack.clear()
        val initial = ChessRules.createInitialPosition()
        _uiState.update {
            it.copy(
                position = initial,
                gameStatus = GameStatus.ONGOING,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = null,
                isAiThinking = false,
                showGameOverDialog = false,
                canUndo = false,
                checkedKingSquare = null
            )
        }
    }

    fun undoMove() {
        if (undoStack.isEmpty()) return
        aiJob?.cancel()

        val state = _uiState.value
        val popsRequired = when {
            state.gameMode == GameMode.PASS_AND_PLAY -> 1
            state.position.turn == PieceColor.BLACK -> 1
            undoStack.size >= 2 -> 2
            else -> 1
        }

        var restored = state.position
        repeat(popsRequired) {
            if (undoStack.isNotEmpty()) {
                restored = undoStack.removeLast()
            }
        }

        val status = ChessRules.evaluateGameStatus(restored)
        val checkedSq = computeCheckedKingSquare(restored, status)

        _uiState.update {
            it.copy(
                position = restored,
                gameStatus = status,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = null,
                isAiThinking = false,
                showGameOverDialog = false,
                canUndo = undoStack.isNotEmpty(),
                checkedKingSquare = checkedSq
            )
        }
    }

    fun dismissGameOverDialog() {
        _uiState.update { it.copy(showGameOverDialog = false) }
    }

    fun showGameOverDialogAgain() {
        if (_uiState.value.gameStatus.isGameOver) {
            _uiState.update { it.copy(showGameOverDialog = true) }
        }
    }

    private fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = null
            )
        }
    }

    private fun commitHumanMove(move: ChessMove) {
        val currentState = _uiState.value
        undoStack.addLast(currentState.position)

        val nextPosition = ChessRules.applyMove(currentState.position, move)
        val nextStatus = ChessRules.evaluateGameStatus(nextPosition)
        val checkedSq = computeCheckedKingSquare(nextPosition, nextStatus)

        emitCue(move, nextStatus)

        _uiState.update {
            it.copy(
                position = nextPosition,
                gameStatus = nextStatus,
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = null,
                showGameOverDialog = nextStatus.isGameOver,
                canUndo = undoStack.isNotEmpty(),
                checkedKingSquare = checkedSq
            )
        }

        if (!nextStatus.isGameOver &&
            currentState.gameMode == GameMode.VS_AI &&
            nextPosition.turn == PieceColor.BLACK
        ) {
            triggerAiTurn(nextPosition, currentState.aiDifficulty)
        }
    }

    private fun triggerAiTurn(position: ChessPosition, difficulty: AiDifficulty) {
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(isAiThinking = true) }
            delay(180L)

            val aiMove = withContext(Dispatchers.Default) {
                ChessAiEngine.findBestMove(position, difficulty.depth)
            }

            if (aiMove == null) {
                _uiState.update { it.copy(isAiThinking = false) }
                return@launch
            }

            undoStack.addLast(position)
            val nextPosition = ChessRules.applyMove(position, aiMove)
            val nextStatus = ChessRules.evaluateGameStatus(nextPosition)
            val checkedSq = computeCheckedKingSquare(nextPosition, nextStatus)

            emitCue(aiMove, nextStatus)

            _uiState.update {
                it.copy(
                    position = nextPosition,
                    gameStatus = nextStatus,
                    isAiThinking = false,
                    showGameOverDialog = nextStatus.isGameOver,
                    canUndo = undoStack.isNotEmpty(),
                    checkedKingSquare = checkedSq
                )
            }
        }
    }

    private fun computeCheckedKingSquare(position: ChessPosition, status: GameStatus): Square? {
        return if (status == GameStatus.CHECK || status == GameStatus.CHECKMATE) {
            ChessRules.findKingSquare(position.squares, position.turn)
        } else {
            null
        }
    }

    private fun emitCue(move: ChessMove, status: GameStatus) {
        val cue = when {
            status.isGameOver -> ChessSoundCue.GAME_OVER
            status == GameStatus.CHECK -> ChessSoundCue.CHECK
            move.capturedPiece != null -> ChessSoundCue.CAPTURE
            else -> ChessSoundCue.MOVE
        }
        _cues.tryEmit(cue)
    }

    override fun onCleared() {
        super.onCleared()
        aiJob?.cancel()
    }
}

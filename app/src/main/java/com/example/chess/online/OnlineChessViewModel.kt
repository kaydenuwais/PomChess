package com.example.chess.online

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.engine.ChessNotation
import com.example.chess.engine.ChessRules
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPosition
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.Square
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnlineMatchUiState(
    val activeMatchId: String? = null,
    val match: OnlineMatch? = null,
    val position: ChessPosition = ChessRules.createInitialPosition(),
    val gameStatus: GameStatus = GameStatus.ONGOING,
    val checkedKingSquare: Square? = null,
    val myColor: PieceColor? = null,
    val isBoardFlipped: Boolean = false,
    val selectedSquare: Square? = null,
    val legalMovesForSelected: List<ChessMove> = emptyList(),
    val pendingPromotionMoves: List<ChessMove>? = null,
    val isSubmitting: Boolean = false,
    val isBusyLobby: Boolean = false,
    val showResignConfirm: Boolean = false,
    val showResultDialog: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

class OnlineChessViewModel(
    private val repository: OnlineMatchRepository,
    val currentUserId: String,
    val currentUserName: String
) : ViewModel() {

    private var activeMatchJob: Job? = null
    private var lastObservedMoveCount: Long = -1L
    private var lastObservedStatus: MatchStatus? = null

    val myMatches: StateFlow<OnlineListState<List<OnlineMatch>>> =
        repository.observeMyMatches(currentUserId)
            .map<List<OnlineMatch>, OnlineListState<List<OnlineMatch>>> { OnlineListState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing user matches", rootError)
                emit(OnlineListState.Error(rootError.message ?: "Failed to load your matches."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = OnlineListState.Loading
            )

    val openMatches: StateFlow<OnlineListState<List<OnlineMatch>>> =
        repository.observeOpenMatches()
            .map<List<OnlineMatch>, OnlineListState<List<OnlineMatch>>> { OnlineListState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing open matches", rootError)
                emit(OnlineListState.Error(rootError.message ?: "Failed to load open tables."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = OnlineListState.Loading
            )

    private val _matchState = MutableStateFlow(OnlineMatchUiState())
    val matchState: StateFlow<OnlineMatchUiState> = _matchState.asStateFlow()

    fun createMatch() {
        if (_matchState.value.isBusyLobby) return
        viewModelScope.launch {
            _matchState.update { it.copy(isBusyLobby = true, errorMessage = null, infoMessage = null) }
            repository.createMatch(currentUserName)
                .onSuccess { match ->
                    _matchState.update { it.copy(isBusyLobby = false) }
                    openMatch(match.id)
                }
                .onFailure { err ->
                    _matchState.update {
                        it.copy(
                            isBusyLobby = false,
                            errorMessage = err.message ?: "Unable to create match."
                        )
                    }
                }
        }
    }

    fun joinMatch(code: String) {
        if (_matchState.value.isBusyLobby) return
        viewModelScope.launch {
            _matchState.update { it.copy(isBusyLobby = true, errorMessage = null, infoMessage = null) }
            repository.joinMatch(code, currentUserName)
                .onSuccess { match ->
                    _matchState.update { it.copy(isBusyLobby = false) }
                    openMatch(match.id)
                }
                .onFailure { err ->
                    _matchState.update {
                        it.copy(
                            isBusyLobby = false,
                            errorMessage = err.message ?: "Unable to join match."
                        )
                    }
                }
        }
    }

    fun openMatch(matchId: String) {
        if (_matchState.value.activeMatchId == matchId && activeMatchJob != null) return
        activeMatchJob?.cancel()
        lastObservedMoveCount = -1L
        lastObservedStatus = null

        _matchState.update {
            OnlineMatchUiState(
                activeMatchId = matchId,
                errorMessage = null,
                infoMessage = null
            )
        }

        activeMatchJob = viewModelScope.launch {
            repository.observeMatch(matchId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing match $matchId", rootError)
                    _matchState.update {
                        it.copy(errorMessage = rootError.message ?: "Connection to match lost.")
                    }
                }
                .collect { match ->
                    if (match == null) {
                        _matchState.update {
                            it.copy(
                                activeMatchId = null,
                                match = null,
                                infoMessage = "This room is no longer available."
                            )
                        }
                        return@collect
                    }

                    val myColor = when (currentUserId) {
                        match.whiteUid -> PieceColor.WHITE
                        match.blackUid -> PieceColor.BLACK
                        else -> null
                    }
                    val statusEnum = match.parsedStatus()
                    val reconstructed = ChessNotation.reconstructPosition(match.movesUci)
                        ?: ChessRules.createInitialPosition()
                    val chessStatus = ChessRules.evaluateGameStatus(reconstructed)
                    val checkedSq = if (chessStatus == GameStatus.CHECK || chessStatus == GameStatus.CHECKMATE) {
                        ChessRules.findKingSquare(reconstructed.squares, reconstructed.turn)
                    } else {
                        null
                    }

                    val isInitialLoad = lastObservedMoveCount == -1L
                    val positionChanged = match.moveCount != lastObservedMoveCount
                    val justFinished = lastObservedStatus != null &&
                        lastObservedStatus != MatchStatus.FINISHED &&
                        statusEnum == MatchStatus.FINISHED

                    lastObservedMoveCount = match.moveCount
                    lastObservedStatus = statusEnum

                    _matchState.update { prev ->
                        val autoFlip = if (isInitialLoad && myColor != null) {
                            myColor == PieceColor.BLACK
                        } else {
                            prev.isBoardFlipped
                        }
                        prev.copy(
                            match = match,
                            position = reconstructed,
                            gameStatus = chessStatus,
                            checkedKingSquare = checkedSq,
                            myColor = myColor,
                            isBoardFlipped = autoFlip,
                            selectedSquare = if (positionChanged) null else prev.selectedSquare,
                            legalMovesForSelected = if (positionChanged) emptyList() else prev.legalMovesForSelected,
                            pendingPromotionMoves = if (positionChanged) null else prev.pendingPromotionMoves,
                            showResultDialog = if (justFinished || (isInitialLoad && statusEnum == MatchStatus.FINISHED)) {
                                true
                            } else {
                                prev.showResultDialog
                            }
                        )
                    }
                }
        }
    }

    fun leaveToLobby() {
        activeMatchJob?.cancel()
        activeMatchJob = null
        lastObservedMoveCount = -1L
        lastObservedStatus = null
        _matchState.update {
            OnlineMatchUiState(errorMessage = null, infoMessage = null)
        }
    }

    fun flipBoard() {
        _matchState.update { it.copy(isBoardFlipped = !it.isBoardFlipped) }
    }

    fun onSquareTapped(square: Square) {
        val state = _matchState.value
        val match = state.match ?: return
        if (match.parsedStatus() != MatchStatus.ACTIVE || state.isSubmitting || state.pendingPromotionMoves != null) {
            return
        }
        val myColor = state.myColor ?: return
        if (state.position.turn != myColor) {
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
                    _matchState.update { it.copy(pendingPromotionMoves = matchingMoves) }
                } else {
                    commitMove(match.id, state.position, matchingMoves.first())
                }
                return
            }
        }

        val tappedPiece = state.position.pieceAt(square)
        if (tappedPiece != null && tappedPiece.color == myColor) {
            val legalMoves = ChessRules.generateLegalMovesForSquare(state.position, square)
            _matchState.update {
                it.copy(selectedSquare = square, legalMovesForSelected = legalMoves)
            }
        } else {
            clearSelection()
        }
    }

    fun onPromotionSelected(pieceType: PieceType) {
        val state = _matchState.value
        val matchId = state.match?.id ?: return
        val pending = state.pendingPromotionMoves ?: return
        val chosen = pending.firstOrNull { it.promotion == pieceType } ?: return
        commitMove(matchId, state.position, chosen)
    }

    fun onPromotionDismissed() {
        _matchState.update { it.copy(pendingPromotionMoves = null) }
    }

    fun requestResign() {
        _matchState.update { it.copy(showResignConfirm = true) }
    }

    fun dismissResignConfirm() {
        _matchState.update { it.copy(showResignConfirm = false) }
    }

    fun confirmResign() {
        val match = _matchState.value.match ?: return
        val opponentUid = if (currentUserId == match.whiteUid) match.blackUid else match.whiteUid
        if (opponentUid.isBlank()) return
        _matchState.update { it.copy(showResignConfirm = false, isSubmitting = true, errorMessage = null) }
        viewModelScope.launch {
            repository.resignMatch(match.id, opponentUid)
                .onFailure { err ->
                    _matchState.update { it.copy(errorMessage = err.message ?: "Unable to resign.") }
                }
            _matchState.update { it.copy(isSubmitting = false) }
        }
    }

    fun offerDraw() {
        val match = _matchState.value.match ?: return
        viewModelScope.launch {
            repository.offerDraw(match.id)
                .onFailure { err ->
                    _matchState.update { it.copy(errorMessage = err.message ?: "Unable to send draw offer.") }
                }
        }
    }

    fun acceptDraw() {
        val match = _matchState.value.match ?: return
        viewModelScope.launch {
            repository.acceptDraw(match.id)
                .onFailure { err ->
                    _matchState.update { it.copy(errorMessage = err.message ?: "Unable to accept draw.") }
                }
        }
    }

    fun clearDrawOffer() {
        val match = _matchState.value.match ?: return
        viewModelScope.launch {
            repository.clearDrawOffer(match.id)
                .onFailure { err ->
                    _matchState.update { it.copy(errorMessage = err.message ?: "Unable to update draw offer.") }
                }
        }
    }

    fun cancelWaitingRoom() {
        val match = _matchState.value.match ?: return
        viewModelScope.launch {
            repository.cancelWaitingMatch(match.id)
                .onSuccess { leaveToLobby() }
                .onFailure { err ->
                    _matchState.update { it.copy(errorMessage = err.message ?: "Unable to cancel room.") }
                }
        }
    }

    fun dismissResultDialog() {
        _matchState.update { it.copy(showResultDialog = false) }
    }

    fun showResultDialog() {
        _matchState.update { it.copy(showResultDialog = true) }
    }

    fun clearMessages() {
        _matchState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    private fun clearSelection() {
        _matchState.update {
            it.copy(
                selectedSquare = null,
                legalMovesForSelected = emptyList(),
                pendingPromotionMoves = null
            )
        }
    }

    private fun commitMove(matchId: String, position: ChessPosition, move: ChessMove) {
        viewModelScope.launch {
            _matchState.update {
                it.copy(
                    isSubmitting = true,
                    selectedSquare = null,
                    legalMovesForSelected = emptyList(),
                    pendingPromotionMoves = null,
                    errorMessage = null
                )
            }
            repository.submitMove(matchId, position, move)
                .onFailure { err ->
                    _matchState.update {
                        it.copy(errorMessage = err.message ?: "Move could not be submitted.")
                    }
                }
            _matchState.update { it.copy(isSubmitting = false) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeMatchJob?.cancel()
    }

    private companion object {
        const val TAG = "OnlineChessVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}

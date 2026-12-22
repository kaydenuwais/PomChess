package com.example.chess.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.chess.engine.ChessNotation
import com.example.chess.model.AiDifficulty
import com.example.chess.model.BoardPalette
import com.example.chess.model.GameMode
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.online.OnlineChessHost
import com.example.chess.review.GameReviewRequest
import com.example.chess.review.GameReviewScreen
import com.example.chess.ui.components.ChessBoard
import com.example.chess.ui.components.GameOverDialog
import com.example.chess.ui.components.MoveHistoryStrip
import com.example.chess.ui.components.PlayerHudCard
import com.example.chess.ui.components.PromotionDialog
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated

@Composable
fun ChessScreen(
    viewModel: ChessViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var activeReviewRequest by remember { mutableStateOf<GameReviewRequest?>(null) }

    val launchLocalReview: () -> Unit = {
        val movesUci = uiState.position.moveHistory.map { ChessNotation.toUci(it.move) }
        if (movesUci.isNotEmpty()) {
            val whiteName = "White"
            val blackName = if (uiState.gameMode == GameMode.VS_AI) {
                "PomChess AI (${uiState.aiDifficulty.label})"
            } else {
                "Black"
            }
            val resultSummary = when (uiState.gameStatus) {
                GameStatus.CHECKMATE -> if (uiState.position.turn == PieceColor.WHITE) {
                    "Black won by checkmate"
                } else {
                    "White won by checkmate"
                }
                GameStatus.STALEMATE -> "Draw by stalemate"
                GameStatus.INSUFFICIENT_MATERIAL -> "Draw by insufficient material"
                else -> "In progress (${movesUci.size} plies)"
            }
            viewModel.dismissGameOverDialog()
            activeReviewRequest = GameReviewRequest(
                title = if (uiState.gameMode == GameMode.VS_AI) "vs Engine (${uiState.aiDifficulty.label})" else "Local Match",
                whitePlayerName = whiteName,
                blackPlayerName = blackName,
                resultSummary = resultSummary,
                movesUci = movesUci,
                startFlipped = uiState.isBoardFlipped
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.cues.collect { cue ->
            when (cue) {
                ChessSoundCue.MOVE -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                ChessSoundCue.CAPTURE,
                ChessSoundCue.CHECK,
                ChessSoundCue.GAME_OVER -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            val isWideLayout = maxWidth > 680.dp && maxWidth > maxHeight

            val reviewRequest = activeReviewRequest
            if (reviewRequest != null) {
                GameReviewScreen(
                    request = reviewRequest,
                    boardPalette = uiState.boardPalette,
                    onClose = { activeReviewRequest = null },
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = if (isWideLayout) 980.dp else 560.dp)
                        .align(Alignment.Center)
                )
            } else if (uiState.gameMode == GameMode.ONLINE) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = if (isWideLayout) 880.dp else 560.dp)
                        .align(Alignment.Center)
                ) {
                    TopHeaderBar(
                        gameMode = uiState.gameMode,
                        aiDifficulty = uiState.aiDifficulty,
                        boardPalette = uiState.boardPalette,
                        canReview = false,
                        onModeSelected = viewModel::setGameMode,
                        onDifficultySelected = viewModel::setAiDifficulty,
                        onTogglePalette = viewModel::toggleBoardPalette,
                        onOpenReview = launchLocalReview
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OnlineChessHost(
                        boardPalette = uiState.boardPalette,
                        onOpenReview = { req -> activeReviewRequest = req },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChessBoard(
                        position = uiState.position,
                        boardPalette = uiState.boardPalette,
                        isFlipped = uiState.isBoardFlipped,
                        selectedSquare = uiState.selectedSquare,
                        legalMovesForSelected = uiState.legalMovesForSelected,
                        checkedKingSquare = uiState.checkedKingSquare,
                        onSquareTap = viewModel::onSquareTapped,
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = 4.dp)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        TopHeaderBar(
                            gameMode = uiState.gameMode,
                            aiDifficulty = uiState.aiDifficulty,
                            boardPalette = uiState.boardPalette,
                            canReview = uiState.position.moveHistory.size >= 2,
                            onModeSelected = viewModel::setGameMode,
                            onDifficultySelected = viewModel::setAiDifficulty,
                            onTogglePalette = viewModel::toggleBoardPalette,
                            onOpenReview = launchLocalReview
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TopAndBottomPlayerCards(uiState = uiState, topOnly = true)
                            MoveHistoryStrip(
                                moveHistory = uiState.position.moveHistory,
                                turn = uiState.position.turn,
                                gameStatus = uiState.gameStatus
                            )
                            TopAndBottomPlayerCards(uiState = uiState, topOnly = false)
                        }

                        ActionButtonBar(
                            canUndo = uiState.canUndo,
                            isGameOver = uiState.gameStatus.isGameOver,
                            onNewGame = viewModel::newGame,
                            onUndo = viewModel::undoMove,
                            onFlip = viewModel::flipBoard,
                            onShowResult = viewModel::showGameOverDialogAgain
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 560.dp)
                        .align(Alignment.Center),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    TopHeaderBar(
                        gameMode = uiState.gameMode,
                        aiDifficulty = uiState.aiDifficulty,
                        boardPalette = uiState.boardPalette,
                        canReview = uiState.position.moveHistory.size >= 2,
                        onModeSelected = viewModel::setGameMode,
                        onDifficultySelected = viewModel::setAiDifficulty,
                        onTogglePalette = viewModel::toggleBoardPalette,
                        onOpenReview = launchLocalReview
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    TopAndBottomPlayerCards(uiState = uiState, topOnly = true)

                    ChessBoard(
                        position = uiState.position,
                        boardPalette = uiState.boardPalette,
                        isFlipped = uiState.isBoardFlipped,
                        selectedSquare = uiState.selectedSquare,
                        legalMovesForSelected = uiState.legalMovesForSelected,
                        checkedKingSquare = uiState.checkedKingSquare,
                        onSquareTap = viewModel::onSquareTapped,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(vertical = 4.dp)
                    )

                    TopAndBottomPlayerCards(uiState = uiState, topOnly = false)

                    Spacer(modifier = Modifier.height(6.dp))

                    MoveHistoryStrip(
                        moveHistory = uiState.position.moveHistory,
                        turn = uiState.position.turn,
                        gameStatus = uiState.gameStatus
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    ActionButtonBar(
                        canUndo = uiState.canUndo,
                        isGameOver = uiState.gameStatus.isGameOver,
                        onNewGame = viewModel::newGame,
                        onUndo = viewModel::undoMove,
                        onFlip = viewModel::flipBoard,
                        onShowResult = viewModel::showGameOverDialogAgain
                    )
                }
            }
        }
    }

    if (activeReviewRequest == null && uiState.gameMode != GameMode.ONLINE) {
        val pendingPromotions = uiState.pendingPromotionMoves
        if (pendingPromotions != null && pendingPromotions.isNotEmpty()) {
            PromotionDialog(
                promotingColor = pendingPromotions.first().piece.color,
                onPieceSelected = viewModel::onPromotionSelected,
                onDismiss = viewModel::onPromotionDismissed
            )
        }

        if (uiState.showGameOverDialog && uiState.gameStatus.isGameOver) {
            GameOverDialog(
                gameStatus = uiState.gameStatus,
                turn = uiState.position.turn,
                totalMoves = uiState.position.moveHistory.size,
                onPlayAgain = viewModel::newGame,
                onReviewBoard = viewModel::dismissGameOverDialog,
                onAiReview = if (uiState.position.moveHistory.isNotEmpty()) launchLocalReview else null
            )
        }
    }
}

@Composable
private fun TopHeaderBar(
    gameMode: GameMode,
    aiDifficulty: AiDifficulty,
    boardPalette: BoardPalette,
    canReview: Boolean,
    onModeSelected: (GameMode) -> Unit,
    onDifficultySelected: (AiDifficulty) -> Unit,
    onTogglePalette: () -> Unit,
    onOpenReview: () -> Unit
) {
    var difficultyMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (gameMode == GameMode.VS_AI) {
                    Surface(
                        onClick = { difficultyMenuExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        color = SlateSurfaceElevated,
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("difficulty_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = aiDifficulty.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = ChampagneGold
                            )
                        }
                        DropdownMenu(
                            expanded = difficultyMenuExpanded,
                            onDismissRequest = { difficultyMenuExpanded = false }
                        ) {
                            AiDifficulty.entries.forEach { diff ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${diff.label} (Depth ${diff.depth})",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    onClick = {
                                        difficultyMenuExpanded = false
                                        onDifficultySelected(diff)
                                    }
                                )
                            }
                        }
                    }
                }

                if (canReview) {
                    IconButton(
                        onClick = onOpenReview,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_ai_review_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.action_ai_review),
                            tint = ChampagneGold
                        )
                    }
                }

                IconButton(
                    onClick = onTogglePalette,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("board_theme_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = if (boardPalette == BoardPalette.SLATE_GREEN) {
                            "Switch to Walnut board"
                        } else {
                            "Switch to Slate board"
                        },
                        tint = ChampagneGold
                    )
                }
            }
        }

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mode_selector")
        ) {
            SegmentedButton(
                selected = gameMode == GameMode.VS_AI,
                onClick = { onModeSelected(GameMode.VS_AI) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = SlateSurfaceElevated,
                    activeContentColor = ChampagneGold,
                    inactiveContainerColor = SlateSurface,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    activeBorderColor = ChampagneGold,
                    inactiveBorderColor = SlateBorder
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.SmartToy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("mode_vs_ai")
            ) {
                Text(stringResource(R.string.mode_vs_ai), maxLines = 1)
            }

            SegmentedButton(
                selected = gameMode == GameMode.PASS_AND_PLAY,
                onClick = { onModeSelected(GameMode.PASS_AND_PLAY) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = SlateSurfaceElevated,
                    activeContentColor = ChampagneGold,
                    inactiveContainerColor = SlateSurface,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    activeBorderColor = ChampagneGold,
                    inactiveBorderColor = SlateBorder
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.People,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("mode_pass_and_play")
            ) {
                Text(stringResource(R.string.mode_pass_and_play), maxLines = 1)
            }

            SegmentedButton(
                selected = gameMode == GameMode.ONLINE,
                onClick = { onModeSelected(GameMode.ONLINE) },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = SlateSurfaceElevated,
                    activeContentColor = ChampagneGold,
                    inactiveContainerColor = SlateSurface,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    activeBorderColor = ChampagneGold,
                    inactiveBorderColor = SlateBorder
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("mode_online")
            ) {
                Text(stringResource(R.string.mode_online), maxLines = 1)
            }
        }
    }
}

@Composable
private fun TopAndBottomPlayerCards(
    uiState: ChessUiState,
    topOnly: Boolean
) {
    val whiteAdv = uiState.position.materialAdvantageWhite()
    val blackAdv = -whiteAdv

    val topColor = if (uiState.isBoardFlipped) PieceColor.WHITE else PieceColor.BLACK
    val bottomColor = if (uiState.isBoardFlipped) PieceColor.BLACK else PieceColor.WHITE
    val colorToShow = if (topOnly) topColor else bottomColor

    val isAiPlayer = uiState.gameMode == GameMode.VS_AI && colorToShow == PieceColor.BLACK
    val name = when {
        isAiPlayer -> "${stringResource(R.string.player_ai)} · ${uiState.aiDifficulty.label}"
        colorToShow == PieceColor.WHITE -> stringResource(R.string.player_white)
        else -> stringResource(R.string.player_black)
    }

    val isTurn = !uiState.gameStatus.isGameOver && uiState.position.turn == colorToShow
    val inCheck = (uiState.gameStatus == GameStatus.CHECK || uiState.gameStatus == GameStatus.CHECKMATE) &&
        uiState.position.turn == colorToShow

    // Pieces captured BY this player are opponent's pieces in the captured list
    val capturesByPlayer = if (colorToShow == PieceColor.WHITE) {
        uiState.position.capturedBlack
    } else {
        uiState.position.capturedWhite
    }
    val advantage = if (colorToShow == PieceColor.WHITE) whiteAdv else blackAdv

    PlayerHudCard(
        playerName = name,
        pieceColor = colorToShow,
        isAi = isAiPlayer,
        isActiveTurn = isTurn,
        isThinking = isAiPlayer && uiState.isAiThinking,
        isInCheck = inCheck,
        capturedPieces = capturesByPlayer,
        materialAdvantage = advantage
    )
}

@Composable
private fun ActionButtonBar(
    canUndo: Boolean,
    isGameOver: Boolean,
    onNewGame: () -> Unit,
    onUndo: () -> Unit,
    onFlip: () -> Unit,
    onShowResult: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = if (isGameOver) onShowResult else onNewGame,
            colors = ButtonDefaults.buttonColors(
                containerColor = ChampagneGold,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1.1f)
                .heightIn(min = 48.dp)
                .testTag("new_game_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isGameOver) "Result" else stringResource(R.string.action_new_game),
                maxLines = 1
            )
        }

        FilledTonalButton(
            onClick = onUndo,
            enabled = canUndo,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("undo_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_undo), maxLines = 1)
        }

        FilledTonalButton(
            onClick = onFlip,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("flip_board_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapVert,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_flip), maxLines = 1)
        }
    }
}

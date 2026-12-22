package com.example.chess.review

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.chess.model.BoardPalette
import com.example.chess.model.PieceColor
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CheckCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated

@Composable
fun GameReviewScreen(
    request: GameReviewRequest,
    boardPalette: BoardPalette,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val viewModelKey = "review_${request.movesUci.size}_${request.movesUci.hashCode()}_${request.title}"
    val viewModel: GameReviewViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer { GameReviewViewModel(request = request) }
        }
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("game_review_screen")
    ) {
        ReviewTopBar(
            title = request.title,
            onClose = onClose,
            onFlip = viewModel::flipBoard,
            onRefresh = viewModel::startFullReview
        )

        when {
            state.isAnalyzingEngine -> {
                AnalyzingPlaceholder(
                    analyzed = state.analyzedPlies,
                    total = state.totalPlies,
                    modifier = Modifier.weight(1f)
                )
            }
            state.engineError != null -> {
                ReviewErrorState(
                    message = state.engineError.orEmpty(),
                    onRetry = viewModel::startFullReview,
                    modifier = Modifier.weight(1f)
                )
            }
            state.report != null -> {
                val report = state.report!!
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val isWide = maxWidth > 680.dp && maxWidth > maxHeight
                    if (isWide) {
                        WideReviewLayout(
                            report = report,
                            state = state,
                            boardPalette = boardPalette,
                            viewModel = viewModel
                        )
                    } else {
                        PortraitReviewLayout(
                            report = report,
                            state = state,
                            boardPalette = boardPalette,
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewTopBar(
    title: String,
    onClose: () -> Unit,
    onFlip: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("review_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Close game review",
                tint = MaterialTheme.colorScheme.onBackground
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.review_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = ChampagneGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onFlip,
            modifier = Modifier.testTag("review_flip_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapVert,
                contentDescription = "Flip board",
                tint = ChampagneGold
            )
        }

        IconButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("review_rerun_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Re-run review",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PortraitReviewLayout(
    report: GameReviewReport,
    state: GameReviewUiState,
    boardPalette: BoardPalette,
    viewModel: GameReviewViewModel
) {
    val activeMove = report.reviewedMoveAtStep(state.currentStep)
    val evalNow = if (state.currentStep <= 0) 20 else activeMove?.evalAfterWhiteCp ?: 0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            HorizontalEvalBar(whiteEvalCp = evalNow)
        }

        item {
            ReviewBoardWithOverlay(
                position = report.positionAtStep(state.currentStep),
                reviewedMove = activeMove,
                boardPalette = boardPalette,
                isFlipped = state.isBoardFlipped,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            ReviewPlaybackBar(
                currentStep = state.currentStep,
                totalSteps = report.moves.size,
                hasKeyMoments = report.moves.any { it.classification.isKeyMoment },
                onFirst = viewModel::stepFirst,
                onPrevious = viewModel::stepPrevious,
                onNextKey = viewModel::jumpToNextKeyMoment,
                onNext = viewModel::stepNext,
                onLast = viewModel::stepLast
            )
        }

        item {
            ReviewedMoveStrip(
                moves = report.moves,
                currentStep = state.currentStep,
                onSelectStep = viewModel::jumpToStep
            )
        }

        item {
            SelectedMoveCoachCard(
                move = activeMove,
                aiStatus = state.aiStatus,
                onRetryAi = viewModel::retryAiCoaching
            )
        }

        item {
            EvalGraphCard(
                report = report,
                currentStep = state.currentStep,
                onSelectStep = viewModel::jumpToStep
            )
        }

        item {
            AccuracySummaryCard(
                report = report,
                aiStatus = state.aiStatus,
                onRetryAi = viewModel::retryAiCoaching,
                onJumpToClassification = viewModel::jumpToFirstClassification
            )
        }
    }
}

@Composable
private fun WideReviewLayout(
    report: GameReviewReport,
    state: GameReviewUiState,
    boardPalette: BoardPalette,
    viewModel: GameReviewViewModel
) {
    val activeMove = report.reviewedMoveAtStep(state.currentStep)
    val evalNow = if (state.currentStep <= 0) 20 else activeMove?.evalAfterWhiteCp ?: 0

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(0.95f),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalEvalBar(whiteEvalCp = evalNow)
            ReviewBoardWithOverlay(
                position = report.positionAtStep(state.currentStep),
                reviewedMove = activeMove,
                boardPalette = boardPalette,
                isFlipped = state.isBoardFlipped,
                modifier = Modifier.weight(1f, fill = false)
            )
            ReviewPlaybackBar(
                currentStep = state.currentStep,
                totalSteps = report.moves.size,
                hasKeyMoments = report.moves.any { it.classification.isKeyMoment },
                onFirst = viewModel::stepFirst,
                onPrevious = viewModel::stepPrevious,
                onNextKey = viewModel::jumpToNextKeyMoment,
                onNext = viewModel::stepNext,
                onLast = viewModel::stepLast
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ReviewedMoveStrip(
                    moves = report.moves,
                    currentStep = state.currentStep,
                    onSelectStep = viewModel::jumpToStep
                )
            }
            item {
                SelectedMoveCoachCard(
                    move = activeMove,
                    aiStatus = state.aiStatus,
                    onRetryAi = viewModel::retryAiCoaching
                )
            }
            item {
                EvalGraphCard(
                    report = report,
                    currentStep = state.currentStep,
                    onSelectStep = viewModel::jumpToStep
                )
            }
            item {
                AccuracySummaryCard(
                    report = report,
                    aiStatus = state.aiStatus,
                    onRetryAi = viewModel::retryAiCoaching,
                    onJumpToClassification = viewModel::jumpToFirstClassification
                )
            }
        }
    }
}

@Composable
private fun ReviewPlaybackBar(
    currentStep: Int,
    totalSteps: Int,
    hasKeyMoments: Boolean,
    onFirst: () -> Unit,
    onPrevious: () -> Unit,
    onNextKey: () -> Unit,
    onNext: () -> Unit,
    onLast: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onFirst,
                enabled = currentStep > 0,
                modifier = Modifier.testTag("review_first_button")
            ) {
                Icon(Icons.Rounded.FirstPage, contentDescription = "Start of game")
            }
            IconButton(
                onClick = onPrevious,
                enabled = currentStep > 0,
                modifier = Modifier.testTag("review_prev_button")
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous move")
            }

            FilledTonalButton(
                onClick = onNextKey,
                enabled = hasKeyMoments,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("review_next_key_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = ChampagneGold,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.review_next_key), maxLines = 1)
            }

            IconButton(
                onClick = onNext,
                enabled = currentStep < totalSteps,
                modifier = Modifier.testTag("review_next_button")
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next move")
            }
            IconButton(
                onClick = onLast,
                enabled = currentStep < totalSteps,
                modifier = Modifier.testTag("review_last_button")
            ) {
                Icon(Icons.Rounded.LastPage, contentDescription = "End of game")
            }
        }
    }
}

@Composable
private fun ReviewedMoveStrip(
    moves: List<ReviewedMove>,
    currentStep: Int,
    onSelectStep: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(currentStep) {
        if (currentStep > 0 && moves.isNotEmpty()) {
            val targetIdx = (currentStep - 1).coerceIn(0, moves.lastIndex)
            listState.animateScrollToItem(targetIdx)
        }
    }

    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_move_strip"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(moves, key = { it.plyIndex }) { move ->
            val selected = currentStep == move.plyIndex + 1
            val clsColor = move.classification.color()
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) SlateSurfaceElevated else SlateSurface,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) ChampagneGold else SlateBorder
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable { onSelectStep(move.plyIndex + 1) }
                    .testTag("review_move_${move.plyIndex}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val label = if (move.mover == PieceColor.WHITE) {
                        "${move.moveNumber}. ${move.san}"
                    } else {
                        "${move.moveNumber}... ${move.san}"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (move.classification.isKeyMoment || move.classification == MoveClassification.BEST) {
                        Text(
                            text = move.classification.symbol,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = clsColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyzingPlaceholder(
    analyzed: Int,
    total: Int,
    modifier: Modifier = Modifier
) {
    val progress = if (total > 0) (analyzed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    color = ChampagneGold,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = stringResource(R.string.review_analyzing_moves),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LinearProgressIndicator(
                    progress = { progress },
                    color = ChampagneGold,
                    trackColor = SlateSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
                Text(
                    text = "$analyzed / $total plies evaluated",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReviewErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SlateSurface,
            border = BorderStroke(1.dp, CheckCrimson),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CheckCrimson,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.review_retry))
                }
            }
        }
    }
}

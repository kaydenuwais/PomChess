package com.example.chess.review

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.chess.model.BoardPalette
import com.example.chess.model.ChessPosition
import com.example.chess.model.PieceColor
import com.example.chess.model.Square
import com.example.chess.ui.components.ChessBoard
import com.example.ui.theme.AlabasterText
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CheckCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ReviewBest
import com.example.ui.theme.ReviewBestArrow
import com.example.ui.theme.ReviewBlunder
import com.example.ui.theme.ReviewBook
import com.example.ui.theme.ReviewBrilliant
import com.example.ui.theme.ReviewExcellent
import com.example.ui.theme.ReviewGood
import com.example.ui.theme.ReviewGraphBlackFill
import com.example.ui.theme.ReviewGraphWhiteFill
import com.example.ui.theme.ReviewGreat
import com.example.ui.theme.ReviewInaccuracy
import com.example.ui.theme.ReviewMistake
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun MoveClassification.color(): Color = when (this) {
    MoveClassification.BRILLIANT -> ReviewBrilliant
    MoveClassification.GREAT -> ReviewGreat
    MoveClassification.BEST -> ReviewBest
    MoveClassification.EXCELLENT -> ReviewExcellent
    MoveClassification.GOOD -> ReviewGood
    MoveClassification.BOOK -> ReviewBook
    MoveClassification.INACCURACY -> ReviewInaccuracy
    MoveClassification.MISTAKE -> ReviewMistake
    MoveClassification.BLUNDER -> ReviewBlunder
}

fun MoveClassification.onColor(): Color = when (this) {
    MoveClassification.BLUNDER -> AlabasterText
    else -> ObsidianBg
}

@Composable
fun ClassificationBadge(
    classification: MoveClassification,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = classification.color()
    val fg = classification.onColor()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(if (compact) 6.dp else 8.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = classification.symbol,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (compact) 10.sp else 11.sp
                ),
                color = fg
            )
            if (!compact) {
                Text(
                    text = classification.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun HorizontalEvalBar(
    whiteEvalCp: Int,
    modifier: Modifier = Modifier
) {
    val targetFraction = ChessReviewAnalyzer.whiteAdvantageFraction(whiteEvalCp)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = 220f, dampingRatio = 0.85f),
        label = "eval_bar_fraction"
    )
    val label = ChessReviewAnalyzer.formatEvalCp(whiteEvalCp)
    val whiteAhead = whiteEvalCp >= 0

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp),
        shape = RoundedCornerShape(8.dp),
        color = ReviewGraphBlackFill,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedFraction)
                    .background(ReviewGraphWhiteFill)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                color = if (whiteAhead) ObsidianBg else AlabasterText,
                modifier = Modifier
                    .align(if (whiteAhead) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
fun ReviewBoardWithOverlay(
    position: ChessPosition,
    reviewedMove: ReviewedMove?,
    boardPalette: BoardPalette,
    isFlipped: Boolean,
    modifier: Modifier = Modifier
) {
    val showBestArrow = reviewedMove != null &&
        reviewedMove.bestMove != null &&
        !reviewedMove.isPlayedBest &&
        (reviewedMove.classification == MoveClassification.INACCURACY ||
            reviewedMove.classification == MoveClassification.MISTAKE ||
            reviewedMove.classification == MoveClassification.BLUNDER)

    Box(modifier = modifier.aspectRatio(1f)) {
        ChessBoard(
            position = position,
            boardPalette = boardPalette,
            isFlipped = isFlipped,
            selectedSquare = null,
            legalMovesForSelected = emptyList(),
            checkedKingSquare = null,
            onSquareTap = {},
            modifier = Modifier.fillMaxSize()
        )

        // Overlay aligned inside the ChessBoard's 4.dp bezel padding
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val boardSide = maxWidth
            val cellSize = boardSide / 8f

            if (showBestArrow && reviewedMove?.bestMove != null) {
                val fromSq = reviewedMove.bestMove.from
                val toSq = reviewedMove.bestMove.to
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cellPx = size.width / 8f
                    val start = squareCenter(fromSq, isFlipped, cellPx)
                    val end = squareCenter(toSq, isFlipped, cellPx)
                    drawBestMoveArrow(start, end, cellPx, ReviewBestArrow)
                }
            }

            if (reviewedMove != null) {
                val destSq = reviewedMove.playedMove.to
                val displayRow = if (isFlipped) 7 - destSq.row else destSq.row
                val displayCol = if (isFlipped) 7 - destSq.col else destSq.col
                val badgeColor = reviewedMove.classification.color()
                val badgeFg = reviewedMove.classification.onColor()
                val badgeSize = (cellSize * 0.44f).coerceIn(18.dp, 24.dp)

                Box(
                    modifier = Modifier
                        .offset {
                            val xPx = ((displayCol + 1) * cellSize.toPx() - badgeSize.toPx() * 0.85f).roundToInt()
                            val yPx = (displayRow * cellSize.toPx() - badgeSize.toPx() * 0.15f).roundToInt()
                            IntOffset(xPx, yPx)
                        }
                        .size(badgeSize)
                        .clip(CircleShape)
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = reviewedMove.classification.symbol,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 9.sp,
                            lineHeight = 9.sp
                        ),
                        color = badgeFg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun squareCenter(square: Square, isFlipped: Boolean, cellPx: Float): Offset {
    val displayRow = if (isFlipped) 7 - square.row else square.row
    val displayCol = if (isFlipped) 7 - square.col else square.col
    return Offset(
        x = (displayCol + 0.5f) * cellPx,
        y = (displayRow + 0.5f) * cellPx
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBestMoveArrow(
    start: Offset,
    end: Offset,
    cellPx: Float,
    color: Color
) {
    val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
    val headLen = cellPx * 0.34f
    val shaftEnd = Offset(
        x = end.x - (headLen * 0.72f * cos(angle)).toFloat(),
        y = end.y - (headLen * 0.72f * sin(angle)).toFloat()
    )
    drawLine(
        color = color,
        start = start,
        end = shaftEnd,
        strokeWidth = cellPx * 0.13f,
        cap = StrokeCap.Round
    )
    val leftWing = Offset(
        x = end.x - (headLen * cos(angle - 0.55)).toFloat(),
        y = end.y - (headLen * sin(angle - 0.55)).toFloat()
    )
    val rightWing = Offset(
        x = end.x - (headLen * cos(angle + 0.55)).toFloat(),
        y = end.y - (headLen * sin(angle + 0.55)).toFloat()
    )
    val arrowPath = Path().apply {
        moveTo(end.x, end.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(arrowPath, color = color)
}

@Composable
fun EvalGraphCard(
    report: GameReviewReport,
    currentStep: Int,
    onSelectStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val pointsCount = report.moves.size + 1
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("eval_graph_card"),
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.review_eval_curve),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val evalNow = if (currentStep <= 0) 20
                else report.reviewedMoveAtStep(currentStep)?.evalAfterWhiteCp ?: 0
                Text(
                    text = ChessReviewAnalyzer.formatEvalCp(evalNow),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = ChampagneGold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ReviewGraphBlackFill)
                    .pointerInput(pointsCount) {
                        detectTapGestures { offset ->
                            if (pointsCount > 1 && size.width > 0) {
                                val frac = (offset.x / size.width).coerceIn(0f, 1f)
                                val step = (frac * (pointsCount - 1)).roundToInt()
                                onSelectStep(step)
                            }
                        }
                    }
                    .pointerInput(pointsCount) {
                        detectHorizontalDragGestures { change, _ ->
                            if (pointsCount > 1 && size.width > 0) {
                                change.consume()
                                val frac = (change.position.x / size.width).coerceIn(0f, 1f)
                                val step = (frac * (pointsCount - 1)).roundToInt()
                                onSelectStep(step)
                            }
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // White advantage area path
                val areaPath = Path()
                val linePath = Path()
                val totalSteps = (pointsCount - 1).coerceAtLeast(1)

                for (step in 0 until pointsCount) {
                    val evalCp = if (step == 0) 20 else report.moves[step - 1].evalAfterWhiteCp
                    val frac = ChessReviewAnalyzer.whiteAdvantageFraction(evalCp)
                    val x = w * (step.toFloat() / totalSteps.toFloat())
                    val y = h * (1f - frac)
                    if (step == 0) {
                        areaPath.moveTo(x, h)
                        areaPath.lineTo(x, y)
                        linePath.moveTo(x, y)
                    } else {
                        areaPath.lineTo(x, y)
                        linePath.lineTo(x, y)
                    }
                }
                areaPath.lineTo(w, h)
                areaPath.close()

                drawPath(path = areaPath, color = ReviewGraphWhiteFill.copy(alpha = 0.85f))
                drawLine(
                    color = SlateBorder.copy(alpha = 0.9f),
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1.dp.toPx()
                )
                drawPath(
                    path = linePath,
                    color = ChampagneGold,
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // Key moment dots
                for (move in report.moves) {
                    if (!move.classification.isKeyMoment) continue
                    val step = move.plyIndex + 1
                    val x = w * (step.toFloat() / totalSteps.toFloat())
                    val y = h * (1f - ChessReviewAnalyzer.whiteAdvantageFraction(move.evalAfterWhiteCp))
                    drawCircle(
                        color = ObsidianBg,
                        radius = 4.6.dp.toPx(),
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = move.classification.color(),
                        radius = 3.2.dp.toPx(),
                        center = Offset(x, y)
                    )
                }

                // Current cursor
                val cursorX = w * (currentStep.coerceIn(0, totalSteps).toFloat() / totalSteps.toFloat())
                drawLine(
                    color = ChampagneGold,
                    start = Offset(cursorX, 0f),
                    end = Offset(cursorX, h),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
    }
}

@Composable
fun SelectedMoveCoachCard(
    move: ReviewedMove?,
    aiStatus: AiCoachStatus,
    onJumpToBestHint: (() -> Unit)? = null,
    onRetryAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("selected_move_coach_card"),
        shape = RoundedCornerShape(14.dp),
        color = SlateSurfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = move?.classification?.color()?.copy(alpha = 0.65f) ?: SlateBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (move == null) {
                Text(
                    text = "Starting Position",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.review_start_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val prefix = if (move.mover == PieceColor.WHITE) "${move.moveNumber}." else "${move.moveNumber}..."
                        Text(
                            text = "$prefix ${move.san}",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ClassificationBadge(classification = move.classification)
                    }

                    Text(
                        text = "${ChessReviewAnalyzer.formatEvalCp(move.evalBeforeWhiteCp)} → ${
                            ChessReviewAnalyzer.formatEvalCp(move.evalAfterWhiteCp)
                        }",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!move.isPlayedBest && move.bestMoveSan.isNotEmpty() &&
                    (move.classification == MoveClassification.INACCURACY ||
                        move.classification == MoveClassification.MISTAKE ||
                        move.classification == MoveClassification.BLUNDER)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SlateSurface,
                        border = BorderStroke(1.dp, ReviewGreat.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = ReviewGreat,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${stringResource(R.string.review_better_was)} ${move.bestMoveSan}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = MonoFontFamily
                                ),
                                color = ReviewGreat
                            )
                        }
                    }
                }

                when {
                    !move.aiFeedback.isNullOrBlank() -> {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = ChampagneGold,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = move.aiFeedback,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    aiStatus is AiCoachStatus.Generating -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = ChampagneGold
                            )
                            Text(
                                text = stringResource(R.string.review_coach_writing),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    aiStatus is AiCoachStatus.Error -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = aiStatus.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = CheckCrimson
                            )
                            TextButton(
                                onClick = onRetryAi,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("retry_ai_review_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = ChampagneGold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.review_retry),
                                    color = ChampagneGold
                                )
                            }
                        }
                    }
                    else -> {
                        val cpHint = if (move.isPlayedBest) {
                            "Engine's top choice in this position."
                        } else {
                            "Lost ${"%.1f".format(move.centipawnLoss / 100.0)} pawns compared to ${move.bestMoveSan}."
                        }
                        Text(
                            text = cpHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccuracySummaryCard(
    report: GameReviewReport,
    aiStatus: AiCoachStatus,
    onRetryAi: () -> Unit,
    onJumpToClassification: (PieceColor, MoveClassification) -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeOrder = listOf(
        MoveClassification.BRILLIANT,
        MoveClassification.GREAT,
        MoveClassification.BEST,
        MoveClassification.INACCURACY,
        MoveClassification.MISTAKE,
        MoveClassification.BLUNDER
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("accuracy_summary_card"),
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // AI Coach Headline + Summary
            val summary = report.aiSummary
            if (summary != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = ChampagneGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = summary.headline,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = summary.openingName,
                            style = MaterialTheme.typography.labelSmall,
                            color = ChampagneGold
                        )
                    }
                }
                if (summary.overallSummary.isNotBlank()) {
                    Text(
                        text = summary.overallSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (aiStatus is AiCoachStatus.Generating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = ChampagneGold
                    )
                    Text(
                        text = stringResource(R.string.review_coach_writing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ChampagneGold
                    )
                }
            } else if (aiStatus is AiCoachStatus.Error) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = aiStatus.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = CheckCrimson,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRetryAi,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.review_retry), color = ChampagneGold)
                        }
                    }
                }
            }

            // White vs Black Accuracy comparison
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlayerAccuracyTile(
                    stats = report.whiteStats,
                    isWhite = true,
                    badgeOrder = badgeOrder,
                    onTapBadge = { onJumpToClassification(PieceColor.WHITE, it) },
                    modifier = Modifier.weight(1f)
                )
                PlayerAccuracyTile(
                    stats = report.blackStats,
                    isWhite = false,
                    badgeOrder = badgeOrder,
                    onTapBadge = { onJumpToClassification(PieceColor.BLACK, it) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Concrete coaching takeaways
            if (summary != null && (summary.whiteTakeaway.isNotBlank() || summary.blackTakeaway.isNotBlank())) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.review_takeaways),
                        style = MaterialTheme.typography.labelLarge,
                        color = ChampagneGold
                    )
                    if (summary.whiteTakeaway.isNotBlank()) {
                        Text(
                            text = "White: ${summary.whiteTakeaway}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (summary.blackTakeaway.isNotBlank()) {
                        Text(
                            text = "Black: ${summary.blackTakeaway}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerAccuracyTile(
    stats: PlayerReviewStats,
    isWhite: Boolean,
    badgeOrder: List<MoveClassification>,
    onTapBadge: (MoveClassification) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = SlateSurfaceElevated,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isWhite) ReviewGraphWhiteFill else ObsidianBg)
                )
                Text(
                    text = stats.playerName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "${"%.1f".format(stats.accuracyPercent)}%",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (stats.accuracyPercent >= 80.0) ReviewBest else ChampagneGold
            )

            val nonZeroBadges = badgeOrder.filter { stats.countOf(it) > 0 }
            if (nonZeroBadges.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    nonZeroBadges.forEach { cls ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = cls.color().copy(alpha = 0.2f),
                            border = BorderStroke(0.5.dp, cls.color().copy(alpha = 0.6f)),
                            modifier = Modifier.clickable { onTapBadge(cls) }
                        ) {
                            Text(
                                text = "${cls.symbol} ${stats.countOf(cls)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = cls.color(),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

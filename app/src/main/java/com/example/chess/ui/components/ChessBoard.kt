package com.example.chess.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.model.BoardPalette
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPosition
import com.example.chess.model.Square
import com.example.ui.theme.CheckCrimson
import com.example.ui.theme.LastMoveSquareOverlay
import com.example.ui.theme.LegalCaptureRingColor
import com.example.ui.theme.LegalMoveDotColor
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SelectedSquareOverlay
import com.example.ui.theme.SlateBoardBezel
import com.example.ui.theme.SlateDarkSquare
import com.example.ui.theme.SlateLightSquare
import com.example.ui.theme.WalnutBoardBezel
import com.example.ui.theme.WalnutDarkSquare
import com.example.ui.theme.WalnutLightSquare

@Composable
fun ChessBoard(
    position: ChessPosition,
    boardPalette: BoardPalette,
    isFlipped: Boolean,
    selectedSquare: Square?,
    legalMovesForSelected: List<ChessMove>,
    checkedKingSquare: Square?,
    onSquareTap: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    val lightColor = if (boardPalette == BoardPalette.SLATE_GREEN) {
        SlateLightSquare
    } else {
        WalnutLightSquare
    }
    val darkColor = if (boardPalette == BoardPalette.SLATE_GREEN) {
        SlateDarkSquare
    } else {
        WalnutDarkSquare
    }
    val bezelColor = if (boardPalette == BoardPalette.SLATE_GREEN) {
        SlateBoardBezel
    } else {
        WalnutBoardBezel
    }

    val legalTargetsMap = remember(legalMovesForSelected) {
        legalMovesForSelected.associateBy { it.to }
    }

    Surface(
        modifier = modifier
            .aspectRatio(1f)
            .testTag("chess_board"),
        shape = RoundedCornerShape(12.dp),
        color = bezelColor,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            for (displayRow in 0..7) {
                val boardRow = if (isFlipped) 7 - displayRow else displayRow
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    for (displayCol in 0..7) {
                        val boardCol = if (isFlipped) 7 - displayCol else displayCol
                        val square = Square(boardRow, boardCol)
                        val piece = position.pieceAt(square)
                        val isLight = square.isLightSquare()
                        val baseColor = if (isLight) lightColor else darkColor
                        val coordColor = if (isLight) darkColor else lightColor

                        val isSelected = selectedSquare == square
                        val isLastMoveSquare = position.lastMove?.let {
                            it.from == square || it.to == square
                        } == true
                        val legalMove = legalTargetsMap[square]
                        val isLegalTarget = legalMove != null
                        val isCaptureTarget = legalMove != null &&
                            (piece != null || legalMove.isEnPassant)
                        val isKingInCheck = checkedKingSquare == square

                        val rankLabel = if (displayCol == 0) (8 - boardRow).toString() else null
                        val fileLabel = if (displayRow == 7) ('a' + boardCol).toString() else null

                        val squareDesc = buildString {
                            append(square.algebraic())
                            if (piece != null) {
                                append(", ")
                                append(piece.accessibilityName())
                            } else {
                                append(", empty")
                            }
                            if (isSelected) append(", selected")
                            if (isLegalTarget) append(", legal move")
                            if (isKingInCheck) append(", in check")
                        }

                        BoardSquareCell(
                            square = square,
                            baseColor = baseColor,
                            coordColor = coordColor,
                            rankLabel = rankLabel,
                            fileLabel = fileLabel,
                            isSelected = isSelected,
                            isLastMove = isLastMoveSquare,
                            isLegalTarget = isLegalTarget,
                            isCaptureTarget = isCaptureTarget,
                            isKingInCheck = isKingInCheck,
                            pieceRes = piece?.drawableRes(),
                            contentDesc = squareDesc,
                            onTap = { onSquareTap(square) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardSquareCell(
    square: Square,
    baseColor: Color,
    coordColor: Color,
    rankLabel: String?,
    fileLabel: String?,
    isSelected: Boolean,
    isLastMove: Boolean,
    isLegalTarget: Boolean,
    isCaptureTarget: Boolean,
    isKingInCheck: Boolean,
    pieceRes: Int?,
    contentDesc: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pieceScale by animateFloatAsState(
        targetValue = if (isSelected) 1.09f else 1f,
        animationSpec = spring(stiffness = 650f, dampingRatio = 0.7f),
        label = "piece_scale"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .background(baseColor)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = onTap
            )
            .semantics { contentDescription = contentDesc }
            .testTag("square_${square.algebraic()}"),
        contentAlignment = Alignment.Center
    ) {
        if (isLastMove) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(LastMoveSquareOverlay)
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SelectedSquareOverlay)
            )
        }

        if (isKingInCheck) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CheckCrimson.copy(alpha = 0.9f),
                            CheckCrimson.copy(alpha = 0.5f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.58f
                    )
                )
            }
        }

        if (pieceRes != null) {
            Image(
                painter = painterResource(id = pieceRes),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize(0.84f)
                    .scale(pieceScale)
            )
        }

        if (isLegalTarget) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (isCaptureTarget) {
                    val strokeWidth = size.minDimension * 0.09f
                    drawCircle(
                        color = LegalCaptureRingColor,
                        radius = size.minDimension * 0.43f,
                        style = Stroke(width = strokeWidth)
                    )
                } else {
                    drawCircle(
                        color = LegalMoveDotColor,
                        radius = size.minDimension * 0.145f
                    )
                }
            }
        }

        if (rankLabel != null) {
            Text(
                text = rankLabel,
                color = coordColor,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                lineHeight = 10.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 3.dp, top = 2.dp)
            )
        }

        if (fileLabel != null) {
            Text(
                text = fileLabel,
                color = coordColor,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                lineHeight = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 3.dp, bottom = 1.dp)
            )
        }
    }
}

package com.example.chess.ui.components

import androidx.annotation.DrawableRes
import com.example.R
import com.example.chess.model.ChessPiece
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType

@DrawableRes
fun ChessPiece.drawableRes(): Int = pieceDrawableRes(color, type)

@DrawableRes
fun pieceDrawableRes(color: PieceColor, type: PieceType): Int = when (color) {
    PieceColor.WHITE -> when (type) {
        PieceType.KING -> R.drawable.ic_piece_w_king
        PieceType.QUEEN -> R.drawable.ic_piece_w_queen
        PieceType.ROOK -> R.drawable.ic_piece_w_rook
        PieceType.BISHOP -> R.drawable.ic_piece_w_bishop
        PieceType.KNIGHT -> R.drawable.ic_piece_w_knight
        PieceType.PAWN -> R.drawable.ic_piece_w_pawn
    }
    PieceColor.BLACK -> when (type) {
        PieceType.KING -> R.drawable.ic_piece_b_king
        PieceType.QUEEN -> R.drawable.ic_piece_b_queen
        PieceType.ROOK -> R.drawable.ic_piece_b_rook
        PieceType.BISHOP -> R.drawable.ic_piece_b_bishop
        PieceType.KNIGHT -> R.drawable.ic_piece_b_knight
        PieceType.PAWN -> R.drawable.ic_piece_b_pawn
    }
}

fun ChessPiece.accessibilityName(): String {
    val colorLabel = if (color == PieceColor.WHITE) "White" else "Black"
    val typeLabel = when (type) {
        PieceType.KING -> "King"
        PieceType.QUEEN -> "Queen"
        PieceType.ROOK -> "Rook"
        PieceType.BISHOP -> "Bishop"
        PieceType.KNIGHT -> "Knight"
        PieceType.PAWN -> "Pawn"
    }
    return "$colorLabel $typeLabel"
}

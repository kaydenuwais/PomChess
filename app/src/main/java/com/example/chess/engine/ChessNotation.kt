package com.example.chess.engine

import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPiece
import com.example.chess.model.ChessPosition
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.Square

object ChessNotation {

    const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    fun toUci(move: ChessMove): String {
        val promo = when (move.promotion) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            else -> ""
        }
        return "${move.from.algebraic()}${move.to.algebraic()}$promo"
    }

    fun toFen(position: ChessPosition): String {
        val sb = StringBuilder(80)
        for (row in 0..7) {
            var emptyCount = 0
            for (col in 0..7) {
                val piece = position.pieceAt(row, col)
                if (piece == null) {
                    emptyCount++
                } else {
                    if (emptyCount > 0) {
                        sb.append(emptyCount)
                        emptyCount = 0
                    }
                    sb.append(pieceToFenChar(piece))
                }
            }
            if (emptyCount > 0) sb.append(emptyCount)
            if (row < 7) sb.append('/')
        }

        sb.append(' ')
        sb.append(if (position.turn == PieceColor.WHITE) 'w' else 'b')
        sb.append(' ')

        val castling = buildString {
            if (position.castlingRights.whiteKingSide) append('K')
            if (position.castlingRights.whiteQueenSide) append('Q')
            if (position.castlingRights.blackKingSide) append('k')
            if (position.castlingRights.blackQueenSide) append('q')
        }
        sb.append(castling.ifEmpty { "-" })
        sb.append(' ')
        sb.append(position.enPassantTarget?.algebraic() ?: "-")
        sb.append(' ')
        sb.append(position.halfMoveClock)
        sb.append(' ')
        sb.append(position.fullMoveNumber)

        return sb.toString()
    }

    fun reconstructPosition(movesUci: List<String>): ChessPosition? {
        var position = ChessRules.createInitialPosition()
        for (uci in movesUci) {
            val next = parseAndApplyUci(position, uci) ?: return null
            position = next
        }
        return position
    }

    fun parseAndApplyUci(position: ChessPosition, rawUci: String): ChessPosition? {
        val uci = rawUci.trim().lowercase()
        if (uci.length !in 4..5) return null
        val from = runCatching { Square.fromAlgebraic(uci.substring(0, 2)) }.getOrNull() ?: return null
        val to = runCatching { Square.fromAlgebraic(uci.substring(2, 4)) }.getOrNull() ?: return null
        val promo = if (uci.length == 5) {
            when (uci[4]) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> return null
            }
        } else {
            null
        }

        val matchingMove = ChessRules.generateLegalMovesForSquare(position, from).firstOrNull { move ->
            move.to == to && move.promotion == promo
        } ?: return null

        return ChessRules.applyMove(position, matchingMove, generateSan = true)
    }

    private fun pieceToFenChar(piece: ChessPiece): Char {
        val lower = when (piece.type) {
            PieceType.PAWN -> 'p'
            PieceType.KNIGHT -> 'n'
            PieceType.BISHOP -> 'b'
            PieceType.ROOK -> 'r'
            PieceType.QUEEN -> 'q'
            PieceType.KING -> 'k'
        }
        return if (piece.color == PieceColor.WHITE) lower.uppercaseChar() else lower
    }
}

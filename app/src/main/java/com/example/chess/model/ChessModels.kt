package com.example.chess.model

enum class PieceColor {
    WHITE,
    BLACK;

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(
    val materialValue: Int,
    val sanPrefix: String
) {
    PAWN(1, ""),
    KNIGHT(3, "N"),
    BISHOP(3, "B"),
    ROOK(5, "R"),
    QUEEN(9, "Q"),
    KING(0, "K")
}

data class ChessPiece(
    val color: PieceColor,
    val type: PieceType
)

data class Square(val row: Int, val col: Int) {
    fun isValid(): Boolean = row in 0..7 && col in 0..7

    fun algebraic(): String {
        val file = ('a' + col)
        val rank = (8 - row)
        return "$file$rank"
    }

    fun isLightSquare(): Boolean = (row + col) % 2 == 0

    companion object {
        fun fromAlgebraic(notation: String): Square {
            require(notation.length == 2) { "Invalid square notation: $notation" }
            val col = notation[0] - 'a'
            val row = 8 - (notation[1] - '0')
            return Square(row, col).also { require(it.isValid()) }
        }
    }
}

data class CastlingRights(
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true
)

data class ChessMove(
    val from: Square,
    val to: Square,
    val piece: ChessPiece,
    val capturedPiece: ChessPiece? = null,
    val promotion: PieceType? = null,
    val isEnPassant: Boolean = false,
    val isCastlingKingSide: Boolean = false,
    val isCastlingQueenSide: Boolean = false
)

enum class GameStatus {
    ONGOING,
    CHECK,
    CHECKMATE,
    STALEMATE,
    INSUFFICIENT_MATERIAL;

    val isGameOver: Boolean
        get() = this == CHECKMATE || this == STALEMATE || this == INSUFFICIENT_MATERIAL
}

enum class GameMode {
    VS_AI,
    PASS_AND_PLAY,
    ONLINE
}

enum class AiDifficulty(val depth: Int, val label: String) {
    CASUAL(depth = 2, label = "Casual"),
    CLUB(depth = 3, label = "Club"),
    MASTER(depth = 4, label = "Master")
}

enum class BoardPalette {
    SLATE_GREEN,
    WARM_WALNUT
}

data class MoveRecord(
    val moveNumber: Int,
    val mover: PieceColor,
    val san: String,
    val move: ChessMove
)

data class ChessPosition(
    val squares: List<ChessPiece?>,
    val turn: PieceColor = PieceColor.WHITE,
    val castlingRights: CastlingRights = CastlingRights(),
    val enPassantTarget: Square? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val lastMove: ChessMove? = null,
    val capturedWhite: List<ChessPiece> = emptyList(),
    val capturedBlack: List<ChessPiece> = emptyList(),
    val moveHistory: List<MoveRecord> = emptyList()
) {
    fun pieceAt(square: Square): ChessPiece? =
        if (square.isValid()) squares[square.row * 8 + square.col] else null

    fun pieceAt(row: Int, col: Int): ChessPiece? =
        if (row in 0..7 && col in 0..7) squares[row * 8 + col] else null

    fun materialAdvantageWhite(): Int {
        var whiteScore = 0
        var blackScore = 0
        for (piece in squares) {
            if (piece != null) {
                if (piece.color == PieceColor.WHITE) whiteScore += piece.type.materialValue
                else blackScore += piece.type.materialValue
            }
        }
        return whiteScore - blackScore
    }
}

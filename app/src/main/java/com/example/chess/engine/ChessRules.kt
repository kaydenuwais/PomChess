package com.example.chess.engine

import com.example.chess.model.CastlingRights
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPiece
import com.example.chess.model.ChessPosition
import com.example.chess.model.GameStatus
import com.example.chess.model.MoveRecord
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.Square
import kotlin.math.abs

object ChessRules {

    private val KNIGHT_OFFSETS = arrayOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )

    private val KING_OFFSETS = arrayOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1,           0 to 1,
        1 to -1,  1 to 0,  1 to 1
    )

    private val BISHOP_DIRS = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val ROOK_DIRS = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS

    private val PROMOTION_PIECES = listOf(
        PieceType.QUEEN,
        PieceType.ROOK,
        PieceType.BISHOP,
        PieceType.KNIGHT
    )

    fun createInitialPosition(): ChessPosition {
        val board = MutableList<ChessPiece?>(64) { null }
        val backRank = listOf(
            PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
            PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
        )
        for (col in 0..7) {
            board[0 * 8 + col] = ChessPiece(PieceColor.BLACK, backRank[col])
            board[1 * 8 + col] = ChessPiece(PieceColor.BLACK, PieceType.PAWN)
            board[6 * 8 + col] = ChessPiece(PieceColor.WHITE, PieceType.PAWN)
            board[7 * 8 + col] = ChessPiece(PieceColor.WHITE, backRank[col])
        }
        return ChessPosition(squares = board)
    }

    fun generateLegalMoves(position: ChessPosition, color: PieceColor = position.turn): List<ChessMove> {
        val pseudoMoves = mutableListOf<ChessMove>()
        for (row in 0..7) {
            for (col in 0..7) {
                val piece = position.squares[row * 8 + col] ?: continue
                if (piece.color == color) {
                    collectPseudoLegalMoves(position, Square(row, col), piece, pseudoMoves)
                }
            }
        }
        return pseudoMoves.filter { move -> isMoveLegal(position, move) }
    }

    fun generateLegalMovesForSquare(position: ChessPosition, square: Square): List<ChessMove> {
        val piece = position.pieceAt(square) ?: return emptyList()
        if (piece.color != position.turn) return emptyList()
        val pseudoMoves = mutableListOf<ChessMove>()
        collectPseudoLegalMoves(position, square, piece, pseudoMoves)
        return pseudoMoves.filter { move -> isMoveLegal(position, move) }
    }

    fun isMoveLegal(position: ChessPosition, move: ChessMove): Boolean {
        val nextSquares = applyMoveToArray(position.squares, move)
        return !isKingInCheck(nextSquares, move.piece.color)
    }

    fun applyMove(position: ChessPosition, move: ChessMove, generateSan: Boolean = true): ChessPosition {
        val newSquares = applyMoveToArray(position.squares, move)

        val newCastling = updateCastlingRights(position.castlingRights, move)

        val newEnPassant = if (
            move.piece.type == PieceType.PAWN &&
            abs(move.to.row - move.from.row) == 2
        ) {
            Square((move.from.row + move.to.row) / 2, move.from.col)
        } else {
            null
        }

        val capturedWhite = if (move.capturedPiece?.color == PieceColor.WHITE) {
            position.capturedWhite + move.capturedPiece
        } else {
            position.capturedWhite
        }
        val capturedBlack = if (move.capturedPiece?.color == PieceColor.BLACK) {
            position.capturedBlack + move.capturedPiece
        } else {
            position.capturedBlack
        }

        val newHalfMove = if (move.piece.type == PieceType.PAWN || move.capturedPiece != null) {
            0
        } else {
            position.halfMoveClock + 1
        }

        val newFullMove = if (position.turn == PieceColor.BLACK) {
            position.fullMoveNumber + 1
        } else {
            position.fullMoveNumber
        }

        val nextBasePosition = ChessPosition(
            squares = newSquares,
            turn = position.turn.opposite(),
            castlingRights = newCastling,
            enPassantTarget = newEnPassant,
            halfMoveClock = newHalfMove,
            fullMoveNumber = newFullMove,
            lastMove = move,
            capturedWhite = capturedWhite,
            capturedBlack = capturedBlack,
            moveHistory = position.moveHistory
        )

        if (!generateSan) return nextBasePosition

        val san = buildSanNotation(position, nextBasePosition, move)
        val record = MoveRecord(
            moveNumber = position.fullMoveNumber,
            mover = position.turn,
            san = san,
            move = move
        )
        return nextBasePosition.copy(moveHistory = position.moveHistory + record)
    }

    fun evaluateGameStatus(position: ChessPosition): GameStatus {
        val legalMoves = generateLegalMoves(position, position.turn)
        val inCheck = isKingInCheck(position.squares, position.turn)

        if (legalMoves.isEmpty()) {
            return if (inCheck) GameStatus.CHECKMATE else GameStatus.STALEMATE
        }

        if (isInsufficientMaterial(position.squares)) {
            return GameStatus.INSUFFICIENT_MATERIAL
        }

        return if (inCheck) GameStatus.CHECK else GameStatus.ONGOING
    }

    fun isKingInCheck(squares: List<ChessPiece?>, kingColor: PieceColor): Boolean {
        val kingSquare = findKingSquare(squares, kingColor) ?: return false
        return isSquareAttacked(squares, kingSquare, byColor = kingColor.opposite())
    }

    fun findKingSquare(squares: List<ChessPiece?>, color: PieceColor): Square? {
        for (i in 0 until 64) {
            val p = squares[i]
            if (p != null && p.color == color && p.type == PieceType.KING) {
                return Square(i / 8, i % 8)
            }
        }
        return null
    }

    fun isSquareAttacked(squares: List<ChessPiece?>, target: Square, byColor: PieceColor): Boolean {
        // Pawn attacks: if attacker is WHITE, attacker pawns sit on target.row + 1
        val pawnSourceRow = if (byColor == PieceColor.WHITE) target.row + 1 else target.row - 1
        if (pawnSourceRow in 0..7) {
            for (dc in intArrayOf(-1, 1)) {
                val c = target.col + dc
                if (c in 0..7) {
                    val p = squares[pawnSourceRow * 8 + c]
                    if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
                }
            }
        }

        // Knight attacks
        for ((dr, dc) in KNIGHT_OFFSETS) {
            val r = target.row + dr
            val c = target.col + dc
            if (r in 0..7 && c in 0..7) {
                val p = squares[r * 8 + c]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }

        // King attacks (needed to prevent adjacent kings and validate castling)
        for ((dr, dc) in KING_OFFSETS) {
            val r = target.row + dr
            val c = target.col + dc
            if (r in 0..7 && c in 0..7) {
                val p = squares[r * 8 + c]
                if (p != null && p.color == byColor && p.type == PieceType.KING) return true
            }
        }

        // Orthogonal rays (Rook / Queen)
        for ((dr, dc) in ROOK_DIRS) {
            var r = target.row + dr
            var c = target.col + dc
            while (r in 0..7 && c in 0..7) {
                val p = squares[r * 8 + c]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                c += dc
            }
        }

        // Diagonal rays (Bishop / Queen)
        for ((dr, dc) in BISHOP_DIRS) {
            var r = target.row + dr
            var c = target.col + dc
            while (r in 0..7 && c in 0..7) {
                val p = squares[r * 8 + c]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                c += dc
            }
        }

        return false
    }

    fun isInsufficientMaterial(squares: List<ChessPiece?>): Boolean {
        var whiteKnights = 0
        var blackKnights = 0
        val whiteBishops = mutableListOf<Square>()
        val blackBishops = mutableListOf<Square>()

        for (i in 0 until 64) {
            val piece = squares[i] ?: continue
            when (piece.type) {
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> return false
                PieceType.KNIGHT -> if (piece.color == PieceColor.WHITE) whiteKnights++ else blackKnights++
                PieceType.BISHOP -> {
                    val sq = Square(i / 8, i % 8)
                    if (piece.color == PieceColor.WHITE) whiteBishops.add(sq) else blackBishops.add(sq)
                }
                PieceType.KING -> Unit
            }
        }

        val totalMinors = whiteKnights + blackKnights + whiteBishops.size + blackBishops.size
        // K vs K, K+N vs K, K+B vs K
        if (totalMinors <= 1) return true

        // K+B vs K+B with both bishops on the same color complex
        if (whiteKnights == 0 && blackKnights == 0 &&
            whiteBishops.size == 1 && blackBishops.size == 1
        ) {
            return whiteBishops[0].isLightSquare() == blackBishops[0].isLightSquare()
        }

        return false
    }

    private fun collectPseudoLegalMoves(
        position: ChessPosition,
        from: Square,
        piece: ChessPiece,
        out: MutableList<ChessMove>
    ) {
        when (piece.type) {
            PieceType.PAWN -> collectPawnMoves(position, from, piece, out)
            PieceType.KNIGHT -> collectStepMoves(position, from, piece, KNIGHT_OFFSETS, out)
            PieceType.BISHOP -> collectSlidingMoves(position, from, piece, BISHOP_DIRS, out)
            PieceType.ROOK -> collectSlidingMoves(position, from, piece, ROOK_DIRS, out)
            PieceType.QUEEN -> collectSlidingMoves(position, from, piece, QUEEN_DIRS, out)
            PieceType.KING -> {
                collectStepMoves(position, from, piece, KING_OFFSETS, out)
                collectCastlingMoves(position, from, piece, out)
            }
        }
    }

    private fun collectPawnMoves(
        position: ChessPosition,
        from: Square,
        piece: ChessPiece,
        out: MutableList<ChessMove>
    ) {
        val dir = if (piece.color == PieceColor.WHITE) -1 else 1
        val startRow = if (piece.color == PieceColor.WHITE) 6 else 1
        val promoRow = if (piece.color == PieceColor.WHITE) 0 else 7

        // Single push
        val oneForward = Square(from.row + dir, from.col)
        if (oneForward.isValid() && position.pieceAt(oneForward) == null) {
            if (oneForward.row == promoRow) {
                for (promo in PROMOTION_PIECES) {
                    out.add(ChessMove(from, oneForward, piece, promotion = promo))
                }
            } else {
                out.add(ChessMove(from, oneForward, piece))
                // Double push from starting rank
                if (from.row == startRow) {
                    val twoForward = Square(from.row + dir * 2, from.col)
                    if (position.pieceAt(twoForward) == null) {
                        out.add(ChessMove(from, twoForward, piece))
                    }
                }
            }
        }

        // Diagonal captures and en passant
        for (dc in intArrayOf(-1, 1)) {
            val target = Square(from.row + dir, from.col + dc)
            if (!target.isValid()) continue

            val occupant = position.pieceAt(target)
            if (occupant != null && occupant.color != piece.color) {
                if (target.row == promoRow) {
                    for (promo in PROMOTION_PIECES) {
                        out.add(ChessMove(from, target, piece, capturedPiece = occupant, promotion = promo))
                    }
                } else {
                    out.add(ChessMove(from, target, piece, capturedPiece = occupant))
                }
            } else if (position.enPassantTarget == target) {
                val capturedPawnSquare = Square(from.row, target.col)
                val capturedPawn = position.pieceAt(capturedPawnSquare)
                if (capturedPawn != null &&
                    capturedPawn.color != piece.color &&
                    capturedPawn.type == PieceType.PAWN
                ) {
                    out.add(
                        ChessMove(
                            from = from,
                            to = target,
                            piece = piece,
                            capturedPiece = capturedPawn,
                            isEnPassant = true
                        )
                    )
                }
            }
        }
    }

    private fun collectStepMoves(
        position: ChessPosition,
        from: Square,
        piece: ChessPiece,
        offsets: Array<Pair<Int, Int>>,
        out: MutableList<ChessMove>
    ) {
        for ((dr, dc) in offsets) {
            val r = from.row + dr
            val c = from.col + dc
            if (r !in 0..7 || c !in 0..7) continue
            val target = Square(r, c)
            val occupant = position.squares[r * 8 + c]
            if (occupant == null || occupant.color != piece.color) {
                out.add(ChessMove(from, target, piece, capturedPiece = occupant))
            }
        }
    }

    private fun collectSlidingMoves(
        position: ChessPosition,
        from: Square,
        piece: ChessPiece,
        dirs: Array<Pair<Int, Int>>,
        out: MutableList<ChessMove>
    ) {
        for ((dr, dc) in dirs) {
            var r = from.row + dr
            var c = from.col + dc
            while (r in 0..7 && c in 0..7) {
                val occupant = position.squares[r * 8 + c]
                if (occupant == null) {
                    out.add(ChessMove(from, Square(r, c), piece))
                } else {
                    if (occupant.color != piece.color) {
                        out.add(ChessMove(from, Square(r, c), piece, capturedPiece = occupant))
                    }
                    break
                }
                r += dr
                c += dc
            }
        }
    }

    private fun collectCastlingMoves(
        position: ChessPosition,
        from: Square,
        piece: ChessPiece,
        out: MutableList<ChessMove>
    ) {
        val homeRow = if (piece.color == PieceColor.WHITE) 7 else 0
        if (from.row != homeRow || from.col != 4) return

        val opponent = piece.color.opposite()
        if (isSquareAttacked(position.squares, from, opponent)) return

        val canKingSide = if (piece.color == PieceColor.WHITE) {
            position.castlingRights.whiteKingSide
        } else {
            position.castlingRights.blackKingSide
        }

        if (canKingSide) {
            val rook = position.pieceAt(homeRow, 7)
            if (rook != null && rook.color == piece.color && rook.type == PieceType.ROOK &&
                position.pieceAt(homeRow, 5) == null &&
                position.pieceAt(homeRow, 6) == null &&
                !isSquareAttacked(position.squares, Square(homeRow, 5), opponent) &&
                !isSquareAttacked(position.squares, Square(homeRow, 6), opponent)
            ) {
                out.add(
                    ChessMove(
                        from = from,
                        to = Square(homeRow, 6),
                        piece = piece,
                        isCastlingKingSide = true
                    )
                )
            }
        }

        val canQueenSide = if (piece.color == PieceColor.WHITE) {
            position.castlingRights.whiteQueenSide
        } else {
            position.castlingRights.blackQueenSide
        }

        if (canQueenSide) {
            val rook = position.pieceAt(homeRow, 0)
            if (rook != null && rook.color == piece.color && rook.type == PieceType.ROOK &&
                position.pieceAt(homeRow, 1) == null &&
                position.pieceAt(homeRow, 2) == null &&
                position.pieceAt(homeRow, 3) == null &&
                !isSquareAttacked(position.squares, Square(homeRow, 3), opponent) &&
                !isSquareAttacked(position.squares, Square(homeRow, 2), opponent)
            ) {
                out.add(
                    ChessMove(
                        from = from,
                        to = Square(homeRow, 2),
                        piece = piece,
                        isCastlingQueenSide = true
                    )
                )
            }
        }
    }

    private fun applyMoveToArray(squares: List<ChessPiece?>, move: ChessMove): List<ChessPiece?> {
        val mutable = squares.toMutableList()
        val fromIdx = move.from.row * 8 + move.from.col
        val toIdx = move.to.row * 8 + move.to.col

        mutable[fromIdx] = null
        mutable[toIdx] = if (move.promotion != null) {
            ChessPiece(move.piece.color, move.promotion)
        } else {
            move.piece
        }

        if (move.isEnPassant) {
            mutable[move.from.row * 8 + move.to.col] = null
        } else if (move.isCastlingKingSide) {
            val row = move.from.row
            mutable[row * 8 + 5] = mutable[row * 8 + 7]
            mutable[row * 8 + 7] = null
        } else if (move.isCastlingQueenSide) {
            val row = move.from.row
            mutable[row * 8 + 3] = mutable[row * 8 + 0]
            mutable[row * 8 + 0] = null
        }

        return mutable
    }

    private fun updateCastlingRights(rights: CastlingRights, move: ChessMove): CastlingRights {
        var wk = rights.whiteKingSide
        var wq = rights.whiteQueenSide
        var bk = rights.blackKingSide
        var bq = rights.blackQueenSide

        if (move.piece.type == PieceType.KING) {
            if (move.piece.color == PieceColor.WHITE) {
                wk = false
                wq = false
            } else {
                bk = false
                bq = false
            }
        }

        // Rook moved from home square
        when (move.from) {
            Square(7, 7) -> wk = false
            Square(7, 0) -> wq = false
            Square(0, 7) -> bk = false
            Square(0, 0) -> bq = false
        }

        // Rook captured on home square
        when (move.to) {
            Square(7, 7) -> wk = false
            Square(7, 0) -> wq = false
            Square(0, 7) -> bk = false
            Square(0, 0) -> bq = false
        }

        return CastlingRights(wk, wq, bk, bq)
    }

    private fun buildSanNotation(
        prevPosition: ChessPosition,
        nextPosition: ChessPosition,
        move: ChessMove
    ): String {
        val base = when {
            move.isCastlingKingSide -> "O-O"
            move.isCastlingQueenSide -> "O-O-O"
            move.piece.type == PieceType.PAWN -> {
                val capturePrefix = if (move.capturedPiece != null) {
                    "${'a' + move.from.col}x"
                } else {
                    ""
                }
                val promoSuffix = if (move.promotion != null) {
                    "=${move.promotion.sanPrefix}"
                } else {
                    ""
                }
                "$capturePrefix${move.to.algebraic()}$promoSuffix"
            }
            else -> {
                val sameTypePeers = generateLegalMoves(prevPosition, move.piece.color).filter {
                    it.piece == move.piece && it.to == move.to && it.from != move.from
                }
                val disambig = when {
                    sameTypePeers.isEmpty() -> ""
                    sameTypePeers.none { it.from.col == move.from.col } -> "${'a' + move.from.col}"
                    sameTypePeers.none { it.from.row == move.from.row } -> "${8 - move.from.row}"
                    else -> move.from.algebraic()
                }
                val captureMarker = if (move.capturedPiece != null) "x" else ""
                "${move.piece.type.sanPrefix}$disambig$captureMarker${move.to.algebraic()}"
            }
        }

        val oppMoves = generateLegalMoves(nextPosition, nextPosition.turn)
        val inCheck = isKingInCheck(nextPosition.squares, nextPosition.turn)
        val checkSuffix = when {
            oppMoves.isEmpty() && inCheck -> "#"
            inCheck -> "+"
            else -> ""
        }
        return "$base$checkSuffix"
    }
}

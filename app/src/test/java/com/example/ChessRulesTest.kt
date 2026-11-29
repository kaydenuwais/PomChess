package com.example

import com.example.chess.engine.ChessAiEngine
import com.example.chess.engine.ChessRules
import com.example.chess.model.CastlingRights
import com.example.chess.model.ChessPiece
import com.example.chess.model.ChessPosition
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.Square
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessRulesTest {

    private fun emptyPosition(
        turn: PieceColor = PieceColor.WHITE,
        castlingRights: CastlingRights = CastlingRights(false, false, false, false),
        enPassantTarget: Square? = null,
        vararg placements: Pair<String, ChessPiece>
    ): ChessPosition {
        val board = MutableList<ChessPiece?>(64) { null }
        for ((sq, piece) in placements) {
            val square = Square.fromAlgebraic(sq)
            board[square.row * 8 + square.col] = piece
        }
        return ChessPosition(
            squares = board,
            turn = turn,
            castlingRights = castlingRights,
            enPassantTarget = enPassantTarget
        )
    }

    @Test
    fun `initial position has 20 legal moves for white`() {
        val pos = ChessRules.createInitialPosition()
        val moves = ChessRules.generateLegalMoves(pos)
        assertEquals(20, moves.size)
        assertEquals(GameStatus.ONGOING, ChessRules.evaluateGameStatus(pos))
    }

    @Test
    fun `fools mate triggers checkmate`() {
        var pos = ChessRules.createInitialPosition()
        val sequence = listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")
        for ((fromStr, toStr) in sequence) {
            val from = Square.fromAlgebraic(fromStr)
            val to = Square.fromAlgebraic(toStr)
            val move = ChessRules.generateLegalMovesForSquare(pos, from).first { it.to == to }
            pos = ChessRules.applyMove(pos, move)
        }
        assertEquals(GameStatus.CHECKMATE, ChessRules.evaluateGameStatus(pos))
        assertEquals(PieceColor.WHITE, pos.turn)
    }

    @Test
    fun `stalemate is detected accurately`() {
        val pos = emptyPosition(
            turn = PieceColor.BLACK,
            placements = arrayOf(
                "h8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "f7" to ChessPiece(PieceColor.WHITE, PieceType.QUEEN),
                "g6" to ChessPiece(PieceColor.WHITE, PieceType.KING)
            )
        )
        assertEquals(GameStatus.STALEMATE, ChessRules.evaluateGameStatus(pos))
    }

    @Test
    fun `insufficient material cases are detected accurately`() {
        val kVsK = emptyPosition(
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING)
            )
        )
        assertEquals(GameStatus.INSUFFICIENT_MATERIAL, ChessRules.evaluateGameStatus(kVsK))

        val kbVsK = emptyPosition(
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "c1" to ChessPiece(PieceColor.WHITE, PieceType.BISHOP),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING)
            )
        )
        assertEquals(GameStatus.INSUFFICIENT_MATERIAL, ChessRules.evaluateGameStatus(kbVsK))

        val sameColorBishops = emptyPosition(
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "c1" to ChessPiece(PieceColor.WHITE, PieceType.BISHOP), // dark square
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "f8" to ChessPiece(PieceColor.BLACK, PieceType.BISHOP)  // dark square
            )
        )
        assertEquals(GameStatus.INSUFFICIENT_MATERIAL, ChessRules.evaluateGameStatus(sameColorBishops))

        val oppColorBishops = emptyPosition(
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "c1" to ChessPiece(PieceColor.WHITE, PieceType.BISHOP), // dark square
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "c8" to ChessPiece(PieceColor.BLACK, PieceType.BISHOP)  // light square
            )
        )
        assertEquals(GameStatus.ONGOING, ChessRules.evaluateGameStatus(oppColorBishops))
    }

    @Test
    fun `castling validates clear path and attacked squares`() {
        val pos = emptyPosition(
            turn = PieceColor.WHITE,
            castlingRights = CastlingRights(true, true, false, false),
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "h1" to ChessPiece(PieceColor.WHITE, PieceType.ROOK),
                "a1" to ChessPiece(PieceColor.WHITE, PieceType.ROOK),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                // Black rook attacks b1 (allowed for queenside castling!)
                "b8" to ChessPiece(PieceColor.BLACK, PieceType.ROOK)
            )
        )

        val kingMoves = ChessRules.generateLegalMovesForSquare(pos, Square.fromAlgebraic("e1"))
        assertTrue(kingMoves.any { it.isCastlingKingSide && it.to == Square.fromAlgebraic("g1") })
        assertTrue(kingMoves.any { it.isCastlingQueenSide && it.to == Square.fromAlgebraic("c1") })

        // Now move black rook to f8 so f1 (castling transit square) is attacked
        val blockedPos = emptyPosition(
            turn = PieceColor.WHITE,
            castlingRights = CastlingRights(true, true, false, false),
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "h1" to ChessPiece(PieceColor.WHITE, PieceType.ROOK),
                "a1" to ChessPiece(PieceColor.WHITE, PieceType.ROOK),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "f8" to ChessPiece(PieceColor.BLACK, PieceType.ROOK)
            )
        )
        val blockedKingMoves = ChessRules.generateLegalMovesForSquare(blockedPos, Square.fromAlgebraic("e1"))
        assertFalse(blockedKingMoves.any { it.isCastlingKingSide })
        assertTrue(blockedKingMoves.any { it.isCastlingQueenSide })
    }

    @Test
    fun `en passant works and respects horizontal pin`() {
        // Standard en passant
        var pos = emptyPosition(
            turn = PieceColor.BLACK,
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "d7" to ChessPiece(PieceColor.BLACK, PieceType.PAWN),
                "e5" to ChessPiece(PieceColor.WHITE, PieceType.PAWN)
            )
        )
        val doublePush = ChessRules.generateLegalMovesForSquare(pos, Square.fromAlgebraic("d7"))
            .first { it.to == Square.fromAlgebraic("d5") }
        pos = ChessRules.applyMove(pos, doublePush)
        assertEquals(Square.fromAlgebraic("d6"), pos.enPassantTarget)

        val epMove = ChessRules.generateLegalMovesForSquare(pos, Square.fromAlgebraic("e5"))
            .firstOrNull { it.to == Square.fromAlgebraic("d6") }
        assertNotNull(epMove)
        assertTrue(epMove!!.isEnPassant)

        val afterEp = ChessRules.applyMove(pos, epMove)
        assertNull(afterEp.pieceAt(Square.fromAlgebraic("d5")))
        assertEquals(PieceType.PAWN, afterEp.pieceAt(Square.fromAlgebraic("d6"))?.type)

        // Horizontal pin: K on a5, black pawn d5, white pawn e5, black rook h5
        val pinnedPos = emptyPosition(
            turn = PieceColor.WHITE,
            enPassantTarget = Square.fromAlgebraic("d6"),
            placements = arrayOf(
                "a5" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "d5" to ChessPiece(PieceColor.BLACK, PieceType.PAWN),
                "e5" to ChessPiece(PieceColor.WHITE, PieceType.PAWN),
                "h5" to ChessPiece(PieceColor.BLACK, PieceType.ROOK),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING)
            )
        )
        val pinnedEpMoves = ChessRules.generateLegalMovesForSquare(pinnedPos, Square.fromAlgebraic("e5"))
        assertFalse(pinnedEpMoves.any { it.isEnPassant })
    }

    @Test
    fun `pawn promotion generates all four choices`() {
        val pos = emptyPosition(
            turn = PieceColor.WHITE,
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "h8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "a7" to ChessPiece(PieceColor.WHITE, PieceType.PAWN)
            )
        )
        val moves = ChessRules.generateLegalMovesForSquare(pos, Square.fromAlgebraic("a7"))
            .filter { it.to == Square.fromAlgebraic("a8") }
        assertEquals(4, moves.size)
        assertEquals(
            setOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT),
            moves.mapNotNull { it.promotion }.toSet()
        )
    }

    @Test
    fun `ai engine finds mate in one`() = runTest {
        val pos = emptyPosition(
            turn = PieceColor.BLACK,
            placements = arrayOf(
                "g1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "f2" to ChessPiece(PieceColor.WHITE, PieceType.PAWN),
                "g2" to ChessPiece(PieceColor.WHITE, PieceType.PAWN),
                "h2" to ChessPiece(PieceColor.WHITE, PieceType.PAWN),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "d5" to ChessPiece(PieceColor.BLACK, PieceType.ROOK)
            )
        )
        repeat(5) {
            val bestMove = ChessAiEngine.findBestMove(pos, depth = 2)
            assertNotNull(bestMove)
            assertEquals(Square.fromAlgebraic("d1"), bestMove!!.to)
        }
    }

    @Test
    fun `capturing unmoved rook revokes castling right`() {
        val pos = emptyPosition(
            turn = PieceColor.BLACK,
            castlingRights = CastlingRights(true, true, false, false),
            placements = arrayOf(
                "e1" to ChessPiece(PieceColor.WHITE, PieceType.KING),
                "h1" to ChessPiece(PieceColor.WHITE, PieceType.ROOK),
                "a1" to ChessPiece(PieceColor.WHITE, PieceType.ROOK),
                "e8" to ChessPiece(PieceColor.BLACK, PieceType.KING),
                "h5" to ChessPiece(PieceColor.BLACK, PieceType.ROOK)
            )
        )
        val captureRook = ChessRules.generateLegalMovesForSquare(pos, Square.fromAlgebraic("h5"))
            .first { it.to == Square.fromAlgebraic("h1") }
        val next = ChessRules.applyMove(pos, captureRook)
        assertFalse(next.castlingRights.whiteKingSide)
        assertTrue(next.castlingRights.whiteQueenSide)
    }
}

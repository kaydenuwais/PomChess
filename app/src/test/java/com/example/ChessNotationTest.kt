package com.example

import com.example.chess.engine.ChessNotation
import com.example.chess.engine.ChessRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ChessNotationTest {

    @Test
    fun `initial position produces standard starting FEN`() {
        val fen = ChessNotation.toFen(ChessRules.createInitialPosition())
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", fen)
    }

    @Test
    fun `reconstructPosition replays UCI sequence accurately with en passant and castling`() {
        val moves = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "e1g1")
        val pos = ChessNotation.reconstructPosition(moves)
        assertNotNull(pos)
        assertEquals(7, pos!!.moveHistory.size)
        assertEquals("O-O", pos.moveHistory.last().san)
        assertEquals(
            "r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQ1RK1 b kq - 5 4",
            ChessNotation.toFen(pos)
        )
    }

    @Test
    fun `illegal UCI move is rejected during reconstruction`() {
        val result = ChessNotation.reconstructPosition(listOf("e2e5"))
        assertNull(result)
    }
}

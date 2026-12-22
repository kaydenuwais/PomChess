package com.example

import com.example.chess.review.ChessReviewAnalyzer
import com.example.chess.review.GameReviewRequest
import com.example.chess.review.MoveClassification
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessReviewAnalyzerTest {

    @Test
    fun foolsMateFlagsG4AsBlunderAndQh4AsCheckmate() = runTest {
        val request = GameReviewRequest(
            title = "Fool's Mate",
            whitePlayerName = "White",
            blackPlayerName = "Black",
            resultSummary = "Black won by checkmate",
            movesUci = listOf("f2f3", "e7e5", "g2g4", "d8h4")
        )

        val report = ChessReviewAnalyzer.analyzeGame(request)
        assertEquals(4, report.moves.size)

        val g4 = report.moves[2]
        assertEquals("g4", g4.san)
        assertEquals(MoveClassification.BLUNDER, g4.classification)

        val qh4 = report.moves[3]
        assertEquals("Qh4#", qh4.san)
        assertTrue(qh4.classification == MoveClassification.BEST || qh4.classification == MoveClassification.BRILLIANT)

        assertTrue(report.blackStats.accuracyPercent > report.whiteStats.accuracyPercent)
    }

    @Test
    fun formatEvalCpFormatsPawnsAndMate() {
        assertEquals("+1.5", ChessReviewAnalyzer.formatEvalCp(150))
        assertEquals("-2.3", ChessReviewAnalyzer.formatEvalCp(-230))
        assertEquals("0.0", ChessReviewAnalyzer.formatEvalCp(2))
        assertEquals("M1", ChessReviewAnalyzer.formatEvalCp(99_999))
        assertEquals("-M2", ChessReviewAnalyzer.formatEvalCp(-99_997))
    }

    @Test
    fun annotatedPgnIncludesAllPliesAndTags() = runTest {
        val report = ChessReviewAnalyzer.analyzeGame(
            GameReviewRequest(
                title = "Opening",
                whitePlayerName = "Alice",
                blackPlayerName = "Bob",
                resultSummary = "In progress",
                movesUci = listOf("e2e4", "e7e5", "g1f3")
            )
        )
        val pgn = ChessReviewAnalyzer.buildAnnotatedPgn(report)
        assertTrue(pgn.contains("ply=0"))
        assertTrue(pgn.contains("ply=1"))
        assertTrue(pgn.contains("ply=2"))
        assertTrue(pgn.contains("Alice"))
        assertTrue(pgn.contains("Bob"))
    }
}

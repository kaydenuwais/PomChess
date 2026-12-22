package com.example.chess.engine

import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPiece
import com.example.chess.model.ChessPosition
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

object ChessAiEngine {

    const val MATE_SCORE = 100_000
    private const val INFINITY = 1_000_000

    private val PAWN_TABLE = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5,  5, 10, 25, 25, 10,  5,  5,
        0,  0,  0, 20, 20,  0,  0,  0,
        5, -5,-10,  0,  0,-10, -5,  5,
        5, 10, 10,-20,-20, 10, 10,  5,
        0,  0,  0,  0,  0,  0,  0,  0
    )

    private val KNIGHT_TABLE = intArrayOf(
        -50,-40,-30,-30,-30,-30,-40,-50,
        -40,-20,  0,  0,  0,  0,-20,-40,
        -30,  0, 10, 15, 15, 10,  0,-30,
        -30,  5, 15, 20, 20, 15,  5,-30,
        -30,  0, 15, 20, 20, 15,  0,-30,
        -30,  5, 10, 15, 15, 10,  5,-30,
        -40,-20,  0,  5,  5,  0,-20,-40,
        -50,-40,-30,-30,-30,-30,-40,-50
    )

    private val BISHOP_TABLE = intArrayOf(
        -20,-10,-10,-10,-10,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  5, 10, 10,  5,  0,-10,
        -10,  5,  5, 10, 10,  5,  5,-10,
        -10,  0, 10, 10, 10, 10,  0,-10,
        -10, 10, 10, 10, 10, 10, 10,-10,
        -10,  5,  0,  0,  0,  0,  5,-10,
        -20,-10,-10,-10,-10,-10,-10,-20
    )

    private val ROOK_TABLE = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        5, 10, 10, 10, 10, 10, 10,  5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        0,  0,  0,  5,  5,  0,  0,  0
    )

    private val QUEEN_TABLE = intArrayOf(
        -20,-10,-10, -5, -5,-10,-10,-20,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -10,  0,  5,  5,  5,  5,  0,-10,
        -5,  0,  5,  5,  5,  5,  0, -5,
        0,  0,  5,  5,  5,  5,  0, -5,
        -10,  5,  5,  5,  5,  5,  0,-10,
        -10,  0,  5,  0,  0,  0,  0,-10,
        -20,-10,-10, -5, -5,-10,-10,-20
    )

    private val KING_MID_TABLE = intArrayOf(
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -20,-30,-30,-40,-40,-30,-30,-20,
        -10,-20,-20,-20,-20,-20,-20,-10,
        20, 20,  0,  0,  0,  0, 20, 20,
        20, 30, 10,  0,  0, 10, 30, 20
    )

    suspend fun findBestMove(position: ChessPosition, depth: Int): ChessMove? {
        val legalMoves = orderMoves(ChessRules.generateLegalMoves(position, position.turn))
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        val maximizingPlayer = position.turn == PieceColor.WHITE
        var alpha = -INFINITY
        var beta = INFINITY
        var bestScore = if (maximizingPlayer) -INFINITY else INFINITY
        val bestCandidates = mutableListOf<ChessMove>()

        for (move in legalMoves) {
            currentCoroutineContext().ensureActive()
            val nextPos = ChessRules.applyMove(position, move, generateSan = false)
            val score = alphaBeta(
                position = nextPos,
                depth = depth - 1,
                ply = 1,
                alpha = alpha,
                beta = beta,
                maximizingWhite = !maximizingPlayer
            )

            if (maximizingPlayer) {
                if (score > bestScore) {
                    bestScore = score
                    bestCandidates.clear()
                    bestCandidates.add(move)
                } else if (score == bestScore) {
                    bestCandidates.add(move)
                }
                if (bestScore > alpha) alpha = bestScore
            } else {
                if (score < bestScore) {
                    bestScore = score
                    bestCandidates.clear()
                    bestCandidates.add(move)
                } else if (score == bestScore) {
                    bestCandidates.add(move)
                }
                if (bestScore < beta) beta = bestScore
            }
        }

        return bestCandidates.randomOrNull() ?: legalMoves.first()
    }

    data class EvaluatedCandidate(
        val move: ChessMove,
        val scoreWhiteCp: Int
    )

    suspend fun evaluateMoveCandidates(
        position: ChessPosition,
        depth: Int = 2
    ): List<EvaluatedCandidate> {
        val legalMoves = orderMoves(ChessRules.generateLegalMoves(position, position.turn))
        if (legalMoves.isEmpty()) return emptyList()

        val maximizingWhite = position.turn == PieceColor.WHITE
        val results = ArrayList<EvaluatedCandidate>(legalMoves.size)
        for (move in legalMoves) {
            currentCoroutineContext().ensureActive()
            val nextPos = ChessRules.applyMove(position, move, generateSan = false)
            val score = alphaBeta(
                position = nextPos,
                depth = (depth - 1).coerceAtLeast(0),
                ply = 1,
                alpha = -INFINITY,
                beta = INFINITY,
                maximizingWhite = !maximizingWhite
            )
            results.add(EvaluatedCandidate(move = move, scoreWhiteCp = score))
        }
        return if (maximizingWhite) {
            results.sortedByDescending { it.scoreWhiteCp }
        } else {
            results.sortedBy { it.scoreWhiteCp }
        }
    }

    private suspend fun alphaBeta(
        position: ChessPosition,
        depth: Int,
        ply: Int,
        alpha: Int,
        beta: Int,
        maximizingWhite: Boolean
    ): Int {
        currentCoroutineContext().ensureActive()

        if (ChessRules.isInsufficientMaterial(position.squares)) {
            return 0
        }

        val legalMoves = ChessRules.generateLegalMoves(position, position.turn)
        if (legalMoves.isEmpty()) {
            val inCheck = ChessRules.isKingInCheck(position.squares, position.turn)
            return if (inCheck) {
                // Prefer faster mates; avoid getting mated sooner
                if (position.turn == PieceColor.WHITE) -(MATE_SCORE - ply) else (MATE_SCORE - ply)
            } else {
                0 // Stalemate
            }
        }

        if (depth <= 0) {
            return quiescence(position, alpha, beta, maximizingWhite, qDepth = 2)
        }

        val ordered = orderMoves(legalMoves)
        var a = alpha
        var b = beta

        if (maximizingWhite) {
            var maxEval = -INFINITY
            for (move in ordered) {
                val nextPos = ChessRules.applyMove(position, move, generateSan = false)
                val eval = alphaBeta(nextPos, depth - 1, ply + 1, a, b, maximizingWhite = false)
                if (eval > maxEval) maxEval = eval
                if (maxEval > a) a = maxEval
                if (b <= a) break
            }
            return maxEval
        } else {
            var minEval = INFINITY
            for (move in ordered) {
                val nextPos = ChessRules.applyMove(position, move, generateSan = false)
                val eval = alphaBeta(nextPos, depth - 1, ply + 1, a, b, maximizingWhite = true)
                if (eval < minEval) minEval = eval
                if (minEval < b) b = minEval
                if (b <= a) break
            }
            return minEval
        }
    }

    private suspend fun quiescence(
        position: ChessPosition,
        alpha: Int,
        beta: Int,
        maximizingWhite: Boolean,
        qDepth: Int
    ): Int {
        currentCoroutineContext().ensureActive()
        val standPat = evaluateBoard(position.squares)
        if (qDepth <= 0) return standPat

        var a = alpha
        var b = beta
        var best = standPat

        if (maximizingWhite) {
            if (best >= b) return best
            if (best > a) a = best

            val captures = orderMoves(
                ChessRules.generateLegalMoves(position, position.turn)
                    .filter { it.capturedPiece != null || it.promotion != null }
            )
            for (move in captures) {
                val nextPos = ChessRules.applyMove(position, move, generateSan = false)
                val score = quiescence(nextPos, a, b, maximizingWhite = false, qDepth = qDepth - 1)
                if (score > best) best = score
                if (best >= b) return best
                if (best > a) a = best
            }
            return best
        } else {
            if (best <= a) return best
            if (best < b) b = best

            val captures = orderMoves(
                ChessRules.generateLegalMoves(position, position.turn)
                    .filter { it.capturedPiece != null || it.promotion != null }
            )
            for (move in captures) {
                val nextPos = ChessRules.applyMove(position, move, generateSan = false)
                val score = quiescence(nextPos, a, b, maximizingWhite = true, qDepth = qDepth - 1)
                if (score < best) best = score
                if (best <= a) return best
                if (best < b) b = best
            }
            return best
        }
    }

    fun evaluateBoard(squares: List<ChessPiece?>): Int {
        var score = 0
        for (idx in 0 until 64) {
            val piece = squares[idx] ?: continue
            val row = idx / 8
            val col = idx % 8
            val tableIdx = if (piece.color == PieceColor.WHITE) {
                row * 8 + col
            } else {
                (7 - row) * 8 + col
            }

            val value = when (piece.type) {
                PieceType.PAWN -> 100 + PAWN_TABLE[tableIdx]
                PieceType.KNIGHT -> 320 + KNIGHT_TABLE[tableIdx]
                PieceType.BISHOP -> 330 + BISHOP_TABLE[tableIdx]
                PieceType.ROOK -> 500 + ROOK_TABLE[tableIdx]
                PieceType.QUEEN -> 900 + QUEEN_TABLE[tableIdx]
                PieceType.KING -> 20000 + KING_MID_TABLE[tableIdx]
            }

            if (piece.color == PieceColor.WHITE) score += value else score -= value
        }
        return score
    }

    private fun orderMoves(moves: List<ChessMove>): List<ChessMove> {
        if (moves.size <= 1) return moves
        return moves.sortedByDescending { move ->
            var priority = 0
            if (move.capturedPiece != null) {
                val victim = pieceCentipawnValue(move.capturedPiece.type)
                val attacker = pieceCentipawnValue(move.piece.type)
                priority += 10_000 + (victim * 10 - attacker)
            }
            if (move.promotion != null) {
                priority += 8_000 + pieceCentipawnValue(move.promotion)
            }
            if (move.isCastlingKingSide || move.isCastlingQueenSide) {
                priority += 500
            }
            // Slight bonus for central squares
            val centerBonus = (3 - kotlin.math.abs(3.5 - move.to.row)).toInt() +
                (3 - kotlin.math.abs(3.5 - move.to.col)).toInt()
            priority + centerBonus
        }
    }

    private fun pieceCentipawnValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 20000
    }
}

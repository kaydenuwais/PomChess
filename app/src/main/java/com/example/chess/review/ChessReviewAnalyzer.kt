package com.example.chess.review

import com.example.chess.engine.ChessAiEngine
import com.example.chess.engine.ChessNotation
import com.example.chess.engine.ChessRules
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPosition
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

object ChessReviewAnalyzer {

    private const val ANALYSIS_DEPTH = 2
    private const val MATE_THRESHOLD = ChessAiEngine.MATE_SCORE - 5_000

    suspend fun analyzeGame(
        request: GameReviewRequest,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): GameReviewReport {
        val initial = ChessRules.createInitialPosition()
        var currentPos = initial
        val total = request.movesUci.size
        val reviewedMoves = mutableListOf<ReviewedMove>()

        onProgress(0, total)

        for ((plyIdx, rawUci) in request.movesUci.withIndex()) {
            currentCoroutineContext().ensureActive()
            val posBefore = currentPos
            val nextPos = ChessNotation.parseAndApplyUci(posBefore, rawUci)
                ?: break
            val record = nextPos.moveHistory.last()
            val playedMove = record.move
            val playedUci = ChessNotation.toUci(playedMove)
            val mover = posBefore.turn

            // Evaluate every legal move from posBefore at review depth.
            val candidates = ChessAiEngine.evaluateMoveCandidates(posBefore, depth = ANALYSIS_DEPTH)
            val bestCandidate = candidates.firstOrNull()
            val secondCandidate = candidates.getOrNull(1)
            val playedCandidate = candidates.firstOrNull {
                ChessNotation.toUci(it.move).equals(playedUci, ignoreCase = true)
            }

            val bestEvalWhite = bestCandidate?.scoreWhiteCp
                ?: ChessAiEngine.evaluateBoard(posBefore.squares)
            val evalAfterWhite = playedCandidate?.scoreWhiteCp
                ?: ChessAiEngine.evaluateBoard(nextPos.squares)

            val evalBeforeWhite = if (reviewedMoves.isEmpty()) {
                // Starting position baseline (~ +0.2)
                20
            } else {
                reviewedMoves.last().evalAfterWhiteCp
            }

            val bestMove = bestCandidate?.move
            val bestMoveUci = bestMove?.let(ChessNotation::toUci) ?: ""
            val bestMoveSan = bestMove?.let { move ->
                ChessRules.applyMove(posBefore, move, generateSan = true)
                    .moveHistory.lastOrNull()?.san ?: bestMoveUci
            } ?: ""

            val moverSign = if (mover == PieceColor.WHITE) 1 else -1
            val bestForMover = bestEvalWhite * moverSign
            val playedForMover = evalAfterWhite * moverSign
            val secondForMover = secondCandidate?.let { it.scoreWhiteCp * moverSign }

            val cpLoss = computeEffectiveCpLoss(bestForMover, playedForMover)
            val accuracy = centipawnLossToAccuracy(cpLoss)
            val isSacrifice = isMaterialSacrifice(posBefore, nextPos, playedMove)
            val gapOverSecond = if (secondForMover != null) bestForMover - secondForMover else 0
            val missedMate = bestForMover >= MATE_THRESHOLD && playedForMover < MATE_THRESHOLD
            val blunderedIntoMate = playedForMover <= -MATE_THRESHOLD && bestForMover > -MATE_THRESHOLD
            val isForcedOnlyMove = candidates.size == 1

            val classification = classifyMove(
                plyIndex = plyIdx,
                cpLoss = cpLoss,
                playedMatchesBest = playedUci.equals(bestMoveUci, ignoreCase = true),
                isSacrifice = isSacrifice,
                playedForMover = playedForMover,
                gapOverSecond = gapOverSecond,
                missedMate = missedMate,
                blunderedIntoMate = blunderedIntoMate,
                isForcedOnlyMove = isForcedOnlyMove,
                isCheckmate = ChessRules.isKingInCheck(nextPos.squares, nextPos.turn) &&
                    ChessRules.generateLegalMoves(nextPos, nextPos.turn).isEmpty()
            )

            reviewedMoves.add(
                ReviewedMove(
                    plyIndex = plyIdx,
                    moveNumber = record.moveNumber,
                    mover = mover,
                    san = record.san,
                    uci = playedUci,
                    playedMove = playedMove,
                    positionBefore = posBefore,
                    positionAfter = nextPos,
                    evalBeforeWhiteCp = evalBeforeWhite,
                    evalAfterWhiteCp = evalAfterWhite,
                    bestMoveSan = bestMoveSan,
                    bestMoveUci = bestMoveUci,
                    bestMove = bestMove,
                    bestEvalWhiteCp = bestEvalWhite,
                    centipawnLoss = cpLoss,
                    accuracy = accuracy,
                    isSacrificeCandidate = isSacrifice,
                    classification = classification
                )
            )

            currentPos = nextPos
            onProgress(plyIdx + 1, total)
        }

        val whiteMoves = reviewedMoves.filter { it.mover == PieceColor.WHITE }
        val blackMoves = reviewedMoves.filter { it.mover == PieceColor.BLACK }

        return GameReviewReport(
            request = request,
            initialPosition = initial,
            moves = reviewedMoves,
            whiteStats = buildStats(request.whitePlayerName, whiteMoves),
            blackStats = buildStats(request.blackPlayerName, blackMoves)
        )
    }

    private fun buildStats(name: String, moves: List<ReviewedMove>): PlayerReviewStats {
        val avgAccuracy = if (moves.isEmpty()) 100.0 else moves.map { it.accuracy }.average()
        val counts = moves.groupingBy { it.classification }.eachCount()
        return PlayerReviewStats(
            playerName = name,
            accuracyPercent = avgAccuracy.coerceIn(0.0, 100.0),
            counts = counts
        )
    }

    private fun computeEffectiveCpLoss(bestForMover: Int, playedForMover: Int): Int {
        // Clamp extreme mate scores so normal swings remain intuitive while missed mates still rate heavily
        val clampedBest = bestForMover.coerceIn(-1500, 1500)
        val clampedPlayed = playedForMover.coerceIn(-1500, 1500)
        if (bestForMover >= MATE_THRESHOLD && playedForMover < MATE_THRESHOLD) {
            return max(320, clampedBest - clampedPlayed)
        }
        if (playedForMover <= -MATE_THRESHOLD && bestForMover > -MATE_THRESHOLD) {
            return max(400, clampedBest - clampedPlayed)
        }
        return (clampedBest - clampedPlayed).coerceAtLeast(0)
    }

    private fun centipawnLossToAccuracy(cpLoss: Int): Double {
        // Smooth CAPS-style decay curve tuned for tactical depth-2/3 evaluations
        val raw = 103.1668 * exp(-0.0044 * cpLoss.toDouble()) - 3.1668
        return raw.coerceIn(0.0, 100.0)
    }

    private fun isMaterialSacrifice(
        before: ChessPosition,
        after: ChessPosition,
        move: ChessMove
    ): Boolean {
        if (move.piece.type == PieceType.PAWN || move.piece.type == PieceType.KING) return false
        val mover = move.piece.color
        val opponent = mover.opposite()
        val capturedVal = move.capturedPiece?.type?.materialValue ?: 0
        val movedVal = move.piece.type.materialValue

        // Check if opponent can immediately recapture the moved piece for net material gain
        val oppMoves = ChessRules.generateLegalMoves(after, opponent)
        val canCaptureMovedPiece = oppMoves.any { it.to == move.to }
        if (!canCaptureMovedPiece) return false

        val materialDeltaBefore = if (mover == PieceColor.WHITE) {
            before.materialAdvantageWhite()
        } else {
            -before.materialAdvantageWhite()
        }
        return movedVal - capturedVal >= 2 && materialDeltaBefore >= -4
    }

    private fun classifyMove(
        plyIndex: Int,
        cpLoss: Int,
        playedMatchesBest: Boolean,
        isSacrifice: Boolean,
        playedForMover: Int,
        gapOverSecond: Int,
        missedMate: Boolean,
        blunderedIntoMate: Boolean,
        isForcedOnlyMove: Boolean,
        isCheckmate: Boolean
    ): MoveClassification {
        if (isCheckmate) {
            return if (isSacrifice) MoveClassification.BRILLIANT else MoveClassification.BEST
        }
        if (blunderedIntoMate || missedMate) {
            return MoveClassification.BLUNDER
        }
        if (isForcedOnlyMove) {
            return MoveClassification.BEST
        }
        if (isSacrifice && cpLoss <= 30 && playedForMover >= 120) {
            return MoveClassification.BRILLIANT
        }
        if (plyIndex < 6 && cpLoss <= 45) {
            return MoveClassification.BOOK
        }
        if (playedMatchesBest && gapOverSecond >= 160 && playedForMover >= -40) {
            return MoveClassification.GREAT
        }
        return when {
            playedMatchesBest || cpLoss <= 12 -> MoveClassification.BEST
            cpLoss <= 35 -> MoveClassification.EXCELLENT
            cpLoss <= 70 -> MoveClassification.GOOD
            cpLoss <= 140 -> MoveClassification.INACCURACY
            cpLoss <= 280 -> MoveClassification.MISTAKE
            else -> MoveClassification.BLUNDER
        }
    }

    fun formatEvalCp(whiteCp: Int): String {
        return when {
            whiteCp >= MATE_THRESHOLD -> {
                val pliesToMate = (ChessAiEngine.MATE_SCORE - whiteCp).coerceAtLeast(1)
                "M${(pliesToMate + 1) / 2}"
            }
            whiteCp <= -MATE_THRESHOLD -> {
                val pliesToMate = (ChessAiEngine.MATE_SCORE + whiteCp).coerceAtLeast(1)
                "-M${(pliesToMate + 1) / 2}"
            }
            else -> {
                val pawns = whiteCp / 100.0
                val rounded = if (abs(pawns) < 0.05) 0.0 else pawns
                if (rounded > 0) String.format(java.util.Locale.US, "+%.1f", rounded)
                else String.format(java.util.Locale.US, "%.1f", rounded)
            }
        }
    }

    fun whiteAdvantageFraction(whiteCp: Int): Float {
        // Sigmoid-like mapping into 0..1 for eval bar & graph
        val pawns = (whiteCp.coerceIn(-1200, 1200)) / 100.0
        val winProb = 1.0 / (1.0 + exp(-0.42 * pawns))
        return winProb.toFloat().coerceIn(0.03f, 0.97f)
    }

    fun buildAnnotatedPgn(report: GameReviewReport): String {
        val sb = StringBuilder()
        sb.appendLine("Players: White = ${report.request.whitePlayerName}, Black = ${report.request.blackPlayerName}")
        sb.appendLine("Result: ${report.request.resultSummary}")
        sb.appendLine("Accuracy: White ${"%.1f".format(report.whiteStats.accuracyPercent)}%, Black ${"%.1f".format(report.blackStats.accuracyPercent)}%")
        sb.appendLine("Moves with tactical engine evaluations (from White's perspective, + favors White, - favors Black):")
        for (m in report.moves) {
            val side = if (m.mover == PieceColor.WHITE) "${m.moveNumber}." else "${m.moveNumber}..."
            val bestInfo = if (m.bestMoveSan.isNotEmpty() && !m.isPlayedBest) {
                " best=${m.bestMoveSan}"
            } else ""
            val sacTag = if (m.isSacrificeCandidate) " [sacrifice]" else ""
            sb.appendLine(
                "ply=${m.plyIndex} $side ${m.san} " +
                    "eval=${formatEvalCp(m.evalBeforeWhiteCp)}->${formatEvalCp(m.evalAfterWhiteCp)} " +
                    "cpLoss=${m.centipawnLoss} tag=${m.classification.apiKey}$bestInfo$sacTag"
            )
        }
        return sb.toString()
    }
}

package com.example.chess.online

import android.content.Context
import com.example.R
import com.example.chess.engine.ChessNotation
import com.example.chess.engine.ChessRules
import com.example.chess.model.ChessMove
import com.example.chess.model.ChessPosition
import com.example.chess.model.GameStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class OnlineMatchRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing online matches.")

    private fun sanitizePlayerName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        return if (cleaned.isEmpty()) "Player" else cleaned.take(40)
    }

    private fun generateJoinCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) {
                append(alphabet[Random.nextInt(alphabet.length)])
            }
        }
    }

    fun observeMyMatches(userId: String): Flow<List<OnlineMatch>> = flow {
        val uid = userId.takeIf { it.isNotBlank() } ?: requireUserId()
        emitAll(
            db.collection(COLLECTION_MATCHES)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        OnlineMatch::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.parsedStatus() != MatchStatus.ABANDONED }
                        .sortedByDescending { it.updatedAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, COLLECTION_MATCHES)
                    }
                    throw error
                }
        )
    }

    fun observeOpenMatches(): Flow<List<OnlineMatch>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection(COLLECTION_MATCHES)
                .whereEqualTo("status", MatchStatus.WAITING.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        OnlineMatch::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.whiteUid != uid }
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, COLLECTION_MATCHES)
                    }
                    throw error
                }
        )
    }

    fun observeMatch(matchId: String): Flow<OnlineMatch?> = flow {
        val uid = requireUserId()
        val path = "$COLLECTION_MATCHES/$matchId"
        emitAll(
            db.collection(COLLECTION_MATCHES)
                .document(matchId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            OnlineMatch::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createMatch(hostDisplayName: String): Result<OnlineMatch> {
        var docPath = COLLECTION_MATCHES
        return try {
            val uid = requireUserId()
            val safeName = sanitizePlayerName(hostDisplayName)
            var chosenCode = generateJoinCode()
            var docRef = db.collection(COLLECTION_MATCHES).document(chosenCode)

            // Retry once or twice if a generated 6-char room code already exists
            for (attempt in 0 until 4) {
                val exists = docRef.get().await().exists()
                if (!exists) break
                chosenCode = generateJoinCode()
                docRef = db.collection(COLLECTION_MATCHES).document(chosenCode)
            }

            docPath = docRef.path
            val payload = mapOf(
                "joinCode" to chosenCode,
                "status" to MatchStatus.WAITING.name,
                "hostUid" to uid,
                "whiteUid" to uid,
                "whiteName" to safeName,
                "blackUid" to "",
                "blackName" to "",
                "memberUids" to listOf(uid),
                "fen" to ChessNotation.INITIAL_FEN,
                "turn" to "WHITE",
                "moveCount" to 0L,
                "lastMoveUci" to "",
                "lastMoveSan" to "",
                "movesUci" to emptyList<String>(),
                "outcome" to "",
                "winnerUid" to "",
                "drawOfferedBy" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            Result.success(
                OnlineMatch(
                    id = chosenCode,
                    joinCode = chosenCode,
                    status = MatchStatus.WAITING.name,
                    hostUid = uid,
                    whiteUid = uid,
                    whiteName = safeName,
                    memberUids = listOf(uid),
                    fen = ChessNotation.INITIAL_FEN,
                    turn = "WHITE",
                    moveCount = 0L
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinMatch(rawCode: String, playerDisplayName: String): Result<OnlineMatch> {
        val code = rawCode.trim().uppercase()
        if (!JOIN_CODE_REGEX.matches(code)) {
            return Result.failure(IllegalArgumentException("Enter a valid 6-character room code."))
        }
        val docRef = db.collection(COLLECTION_MATCHES).document(code)
        return try {
            val uid = requireUserId()
            val safeName = sanitizePlayerName(playerDisplayName)

            val joinedMatch = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Room $code was not found.")
                }
                val match = snap.toObject(
                    OnlineMatch::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: throw IllegalStateException("Unable to read room $code.")

                // Allow player already in the match to simply rejoin
                if (uid in match.memberUids) {
                    return@runTransaction match
                }

                if (match.parsedStatus() != MatchStatus.WAITING || match.blackUid.isNotEmpty()) {
                    throw IllegalStateException("Room $code is already full or closed.")
                }

                val members = listOf(match.whiteUid, uid)
                tx.update(
                    docRef,
                    mapOf(
                        "blackUid" to uid,
                        "blackName" to safeName,
                        "memberUids" to members,
                        "status" to MatchStatus.ACTIVE.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                match.copy(
                    blackUid = uid,
                    blackName = safeName,
                    memberUids = members,
                    status = MatchStatus.ACTIVE.name
                )
            }.await()

            Result.success(joinedMatch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun submitMove(
        matchId: String,
        currentPosition: ChessPosition,
        move: ChessMove
    ): Result<Unit> {
        val docRef = db.collection(COLLECTION_MATCHES).document(matchId)
        return try {
            val uid = requireUserId()
            val nextPosition = ChessRules.applyMove(currentPosition, move, generateSan = true)
            val gameStatus = ChessRules.evaluateGameStatus(nextPosition)
            val uci = ChessNotation.toUci(move)
            val san = nextPosition.moveHistory.lastOrNull()?.san ?: uci
            val nextFen = ChessNotation.toFen(nextPosition)
            val expectedPly = currentPosition.moveHistory.size.toLong()

            val (statusStr, outcomeStr, winnerUid) = when (gameStatus) {
                GameStatus.CHECKMATE -> Triple(MatchStatus.FINISHED.name, MatchOutcome.CHECKMATE.name, uid)
                GameStatus.STALEMATE -> Triple(MatchStatus.FINISHED.name, MatchOutcome.STALEMATE.name, "")
                GameStatus.INSUFFICIENT_MATERIAL -> Triple(
                    MatchStatus.FINISHED.name,
                    MatchOutcome.INSUFFICIENT_MATERIAL.name,
                    ""
                )
                else -> Triple(MatchStatus.ACTIVE.name, "", "")
            }

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existing = snap.toObject(
                    OnlineMatch::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: throw IllegalStateException("Match not found.")

                if (existing.parsedStatus() != MatchStatus.ACTIVE) {
                    throw IllegalStateException("This match is no longer active.")
                }
                if (existing.moveCount != expectedPly) {
                    throw IllegalStateException("Board updated by opponent. Please wait a moment.")
                }
                val isMyTurn = (existing.turn == "WHITE" && uid == existing.whiteUid) ||
                    (existing.turn == "BLACK" && uid == existing.blackUid)
                if (!isMyTurn) {
                    throw IllegalStateException("It is not your turn.")
                }

                tx.update(
                    docRef,
                    mapOf(
                        "fen" to nextFen,
                        "turn" to nextPosition.turn.name,
                        "moveCount" to existing.moveCount + 1L,
                        "lastMoveUci" to uci,
                        "lastMoveSan" to san,
                        "movesUci" to existing.movesUci + uci,
                        "status" to statusStr,
                        "outcome" to outcomeStr,
                        "winnerUid" to winnerUid,
                        "drawOfferedBy" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun resignMatch(matchId: String, opponentUid: String): Result<Unit> {
        val docRef = db.collection(COLLECTION_MATCHES).document(matchId)
        return try {
            requireUserId()
            require(opponentUid.isNotBlank()) { "Opponent UID is required to resign." }
            docRef.update(
                mapOf(
                    "status" to MatchStatus.FINISHED.name,
                    "outcome" to MatchOutcome.RESIGNATION.name,
                    "winnerUid" to opponentUid,
                    "drawOfferedBy" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun offerDraw(matchId: String): Result<Unit> {
        val docRef = db.collection(COLLECTION_MATCHES).document(matchId)
        return try {
            val uid = requireUserId()
            docRef.update(
                mapOf(
                    "drawOfferedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearDrawOffer(matchId: String): Result<Unit> {
        val docRef = db.collection(COLLECTION_MATCHES).document(matchId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "drawOfferedBy" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun acceptDraw(matchId: String): Result<Unit> {
        val docRef = db.collection(COLLECTION_MATCHES).document(matchId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "status" to MatchStatus.FINISHED.name,
                    "outcome" to MatchOutcome.DRAW.name,
                    "winnerUid" to "",
                    "drawOfferedBy" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelWaitingMatch(matchId: String): Result<Unit> {
        val docRef = db.collection(COLLECTION_MATCHES).document(matchId)
        return try {
            requireUserId()
            docRef.update(
                mapOf(
                    "status" to MatchStatus.ABANDONED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    companion object {
        private const val COLLECTION_MATCHES = "matches"
        private val JOIN_CODE_REGEX = Regex("^[A-Z0-9]{6}$")
    }
}

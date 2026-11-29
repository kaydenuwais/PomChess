package com.example.chess.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.chess.model.ChessPiece
import com.example.chess.model.GameStatus
import com.example.chess.model.MoveRecord
import com.example.chess.model.PieceColor
import com.example.ui.theme.AlabasterText
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CheckCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated

@Composable
fun PlayerHudCard(
    playerName: String,
    pieceColor: PieceColor,
    isAi: Boolean,
    isActiveTurn: Boolean,
    isThinking: Boolean,
    isInCheck: Boolean,
    capturedPieces: List<ChessPiece>,
    materialAdvantage: Int,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = when {
            isInCheck -> CheckCrimson
            isActiveTurn -> ChampagneGold
            else -> SlateBorder
        },
        label = "hud_border"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isActiveTurn) SlateSurfaceElevated else SlateSurface,
        label = "hud_bg"
    )

    val sortedCaptures = capturedPieces.sortedByDescending { it.type.materialValue }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_hud_${pieceColor.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(if (isActiveTurn || isInCheck) 1.5.dp else 1.dp, borderColor),
        tonalElevation = if (isActiveTurn) 4.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Side Emblem
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (pieceColor == PieceColor.WHITE) Color(0xFFF0EDE2) else Color(0xFF25292E)
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (isActiveTurn) ChampagneGold else SlateBorder,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isAi) Icons.Rounded.SmartToy else Icons.Rounded.Person,
                    contentDescription = null,
                    tint = if (pieceColor == PieceColor.WHITE) Color(0xFF1D221F) else AlabasterText,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = playerName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (isThinking) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.8.dp,
                                color = ChampagneGold
                            )
                            Text(
                                text = stringResource(R.string.ai_thinking),
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampagneGold
                            )
                        }
                    } else if (isInCheck) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = stringResource(R.string.status_check).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CheckCrimson,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (isActiveTurn) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ChampagneGold)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Captured pieces + material advantage
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(20.dp)
                ) {
                    if (sortedCaptures.isEmpty()) {
                        Text(
                            text = if (pieceColor == PieceColor.WHITE) {
                                stringResource(R.string.player_white)
                            } else {
                                stringResource(R.string.player_black)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((-4).dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            sortedCaptures.take(12).forEach { captured ->
                                Image(
                                    painter = painterResource(id = captured.drawableRes()),
                                    contentDescription = captured.accessibilityName(),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (sortedCaptures.size > 12) {
                                Text(
                                    text = "+${sortedCaptures.size - 12}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        }
                    }

                    if (materialAdvantage > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "+$materialAdvantage",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ChampagneGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MoveHistoryStrip(
    moveHistory: List<MoveRecord>,
    turn: PieceColor,
    gameStatus: GameStatus,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    val groupedMoves = moveHistory.chunked(2)
    LaunchedEffect(groupedMoves.size) {
        if (groupedMoves.isNotEmpty()) {
            listState.animateScrollToItem(groupedMoves.lastIndex)
        }
    }

    val statusText = when (gameStatus) {
        GameStatus.CHECKMATE -> if (turn == PieceColor.WHITE) {
            stringResource(R.string.status_checkmate_black)
        } else {
            stringResource(R.string.status_checkmate_white)
        }
        GameStatus.STALEMATE -> stringResource(R.string.status_stalemate)
        GameStatus.INSUFFICIENT_MATERIAL -> stringResource(R.string.status_insufficient_material)
        GameStatus.CHECK -> if (turn == PieceColor.WHITE) {
            "${stringResource(R.string.turn_white)} · ${stringResource(R.string.status_check)}"
        } else {
            "${stringResource(R.string.turn_black)} · ${stringResource(R.string.status_check)}"
        }
        GameStatus.ONGOING -> if (turn == PieceColor.WHITE) {
            stringResource(R.string.turn_white)
        } else {
            stringResource(R.string.turn_black)
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = if (gameStatus == GameStatus.CHECK || gameStatus == GameStatus.CHECKMATE) {
                    CheckCrimson
                } else {
                    ChampagneGold
                },
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                color = if (gameStatus == GameStatus.CHECK || gameStatus == GameStatus.CHECKMATE) {
                    CheckCrimson
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1
            )

            if (groupedMoves.isNotEmpty()) {
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(14.dp)
                        .background(SlateBorder)
                )
                Spacer(modifier = Modifier.width(6.dp))
                LazyRow(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(groupedMoves) { pair ->
                        val whiteRec = pair[0]
                        val blackRec = pair.getOrNull(1)
                        val text = if (blackRec != null) {
                            "${whiteRec.moveNumber}. ${whiteRec.san} ${blackRec.san}"
                        } else {
                            "${whiteRec.moveNumber}. ${whiteRec.san}"
                        }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

package com.example.chess.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated

@Composable
fun PromotionDialog(
    promotingColor: PieceColor,
    onPieceSelected: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        PieceType.QUEEN to stringResource(R.string.piece_queen),
        PieceType.ROOK to stringResource(R.string.piece_rook),
        PieceType.BISHOP to stringResource(R.string.piece_bishop),
        PieceType.KNIGHT to stringResource(R.string.piece_knight)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.promotion_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.promotion_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (type, label) ->
                    Surface(
                        onClick = { onPieceSelected(type) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("promote_${type.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = SlateSurfaceElevated,
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Image(
                                painter = painterResource(id = pieceDrawableRes(promotingColor, type)),
                                contentDescription = label,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
fun GameOverDialog(
    gameStatus: GameStatus,
    turn: PieceColor,
    totalMoves: Int,
    onPlayAgain: () -> Unit,
    onReviewBoard: () -> Unit,
    onAiReview: (() -> Unit)? = null
) {
    val isVictory = gameStatus == GameStatus.CHECKMATE
    val headline = when (gameStatus) {
        GameStatus.CHECKMATE -> if (turn == PieceColor.WHITE) {
            stringResource(R.string.status_checkmate_black)
        } else {
            stringResource(R.string.status_checkmate_white)
        }
        GameStatus.STALEMATE -> stringResource(R.string.status_stalemate)
        GameStatus.INSUFFICIENT_MATERIAL -> stringResource(R.string.status_insufficient_material)
        else -> stringResource(R.string.game_over_title)
    }

    val subtitle = when (gameStatus) {
        GameStatus.CHECKMATE -> "Checkmate reached in $totalMoves plies."
        GameStatus.STALEMATE -> "No legal moves remain and the King is not in check."
        GameStatus.INSUFFICIENT_MATERIAL -> "Neither side has sufficient mating material."
        else -> ""
    }

    AlertDialog(
        onDismissRequest = onReviewBoard,
        containerColor = SlateSurface,
        icon = {
            Icon(
                imageVector = if (isVictory) Icons.Rounded.EmojiEvents else Icons.Rounded.Balance,
                contentDescription = null,
                tint = ChampagneGold,
                modifier = Modifier.size(40.dp)
            )
        },
        title = {
            Text(
                text = headline,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                if (onAiReview != null) {
                    OutlinedButton(
                        onClick = onAiReview,
                        border = BorderStroke(1.dp, ChampagneGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("game_over_ai_review_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.action_ai_review),
                            color = ChampagneGold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onPlayAgain,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ChampagneGold,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("play_again_button")
            ) {
                Text(stringResource(R.string.action_play_again))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onReviewBoard,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.testTag("review_board_button")
            ) {
                Text(
                    text = stringResource(R.string.action_review_board),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

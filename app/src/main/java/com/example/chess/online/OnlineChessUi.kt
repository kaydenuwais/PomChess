package com.example.chess.online

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.chess.model.BoardPalette
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.review.GameReviewRequest
import com.example.chess.ui.components.ChessBoard
import com.example.chess.ui.components.MoveHistoryStrip
import com.example.chess.ui.components.PlayerHudCard
import com.example.chess.ui.components.PromotionDialog
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CheckCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SagePrimary
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceElevated
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun OnlineChessHost(
    boardPalette: BoardPalette,
    onOpenReview: (GameReviewRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        OnlineSignInPanel(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            modifier = modifier
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
            ?: "Player"
        key(uid) {
            OnlineChessAuthenticatedContent(
                currentUserId = uid,
                currentUserName = displayName,
                boardPalette = boardPalette,
                onOpenReview = onOpenReview,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun OnlineSignInPanel(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = { /* Leave user on sign-in card with button fallback */ }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .testTag("online_sign_in_card"),
            shape = RoundedCornerShape(20.dp),
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder),
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = ChampagneGold,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.online_sign_in_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = stringResource(R.string.online_sign_in_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeaturePill(icon = Icons.Rounded.Sync, label = "Live sync", modifier = Modifier.weight(1f))
                    FeaturePill(icon = Icons.Rounded.Share, label = "Room codes", modifier = Modifier.weight(1f))
                }

                if (errorMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CheckCrimson,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        isLoading = true
                        errorMessage = null
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            onAuthCancelled = { msg ->
                                isLoading = false
                                errorMessage = msg
                            }
                        )
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Login,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.online_sign_in_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = SlateSurfaceElevated,
        border = BorderStroke(1.dp, SlateBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SagePrimary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OnlineChessAuthenticatedContent(
    currentUserId: String,
    currentUserName: String,
    boardPalette: BoardPalette,
    onOpenReview: (GameReviewRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: OnlineChessViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                OnlineChessViewModel(
                    repository = OnlineMatchRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName
                )
            }
        }
    )

    val matchState by viewModel.matchState.collectAsStateWithLifecycle()
    val myMatchesState by viewModel.myMatches.collectAsStateWithLifecycle()
    val openMatchesState by viewModel.openMatches.collectAsStateWithLifecycle()

    if (matchState.activeMatchId != null) {
        BackHandler { viewModel.leaveToLobby() }
        val activeMatch = matchState.match
        when {
            activeMatch == null -> {
                Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ChampagneGold)
                }
            }
            activeMatch.parsedStatus() == MatchStatus.WAITING -> {
                OnlineWaitingRoom(
                    match = activeMatch,
                    errorMessage = matchState.errorMessage,
                    onBack = viewModel::leaveToLobby,
                    onCancel = viewModel::cancelWaitingRoom,
                    modifier = modifier
                )
            }
            else -> {
                OnlineActiveMatchView(
                    state = matchState,
                    match = activeMatch,
                    currentUserId = currentUserId,
                    boardPalette = boardPalette,
                    onSquareTap = viewModel::onSquareTapped,
                    onBackToLobby = viewModel::leaveToLobby,
                    onFlip = viewModel::flipBoard,
                    onOfferDraw = viewModel::offerDraw,
                    onAcceptDraw = viewModel::acceptDraw,
                    onClearDrawOffer = viewModel::clearDrawOffer,
                    onRequestResign = viewModel::requestResign,
                    onDismissResign = viewModel::dismissResignConfirm,
                    onConfirmResign = viewModel::confirmResign,
                    onPromotionSelected = viewModel::onPromotionSelected,
                    onPromotionDismissed = viewModel::onPromotionDismissed,
                    onDismissResult = viewModel::dismissResultDialog,
                    onShowResult = viewModel::showResultDialog,
                    onClearError = viewModel::clearMessages,
                    onOpenReview = {
                        val isWhite = currentUserId == activeMatch.whiteUid
                        val outcome = activeMatch.parsedOutcome()
                        val resultSummary = when {
                            activeMatch.winnerUid.isEmpty() -> when (outcome) {
                                MatchOutcome.STALEMATE -> "Draw by stalemate"
                                MatchOutcome.INSUFFICIENT_MATERIAL -> "Draw by insufficient material"
                                MatchOutcome.DRAW -> "Draw by agreement"
                                else -> "Match in progress"
                            }
                            activeMatch.winnerUid == activeMatch.whiteUid -> "White won (${outcome.name.lowercase()})"
                            else -> "Black won (${outcome.name.lowercase()})"
                        }
                        viewModel.dismissResultDialog()
                        onOpenReview(
                            GameReviewRequest(
                                title = "Online · Room ${activeMatch.joinCode}",
                                whitePlayerName = activeMatch.whiteName.ifBlank { "White" },
                                blackPlayerName = activeMatch.blackName.ifBlank { "Black" },
                                resultSummary = resultSummary,
                                movesUci = activeMatch.movesUci,
                                startFlipped = !isWhite
                            )
                        )
                    },
                    modifier = modifier
                )
            }
        }
    } else {
        OnlineLobbyView(
            userName = currentUserName,
            currentUserId = currentUserId,
            isBusy = matchState.isBusyLobby,
            errorMessage = matchState.errorMessage,
            infoMessage = matchState.infoMessage,
            myMatchesState = myMatchesState,
            openMatchesState = openMatchesState,
            onCreateMatch = viewModel::createMatch,
            onJoinByCode = viewModel::joinMatch,
            onOpenMatch = viewModel::openMatch,
            onClearMessages = viewModel::clearMessages,
            onSignOut = {
                viewModel.leaveToLobby()
                signOutFromGoogle(credentialManager, scope)
            },
            modifier = modifier
        )
    }
}

@Composable
private fun OnlineLobbyView(
    userName: String,
    currentUserId: String,
    isBusy: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    myMatchesState: OnlineListState<List<OnlineMatch>>,
    openMatchesState: OnlineListState<List<OnlineMatch>>,
    onCreateMatch: () -> Unit,
    onJoinByCode: (String) -> Unit,
    onOpenMatch: (String) -> Unit,
    onClearMessages: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var codeInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("online_lobby"),
        contentPadding = PaddingValues(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Signed-in user header
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateSurface,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Online Lobby",
                            style = MaterialTheme.typography.labelSmall,
                            color = SagePrimary
                        )
                    }
                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("online_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.online_sign_out),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Messages
        if (errorMessage != null || infoMessage != null) {
            item {
                val isError = errorMessage != null
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isError) MaterialTheme.colorScheme.errorContainer else SlateSurfaceElevated,
                    border = BorderStroke(1.dp, if (isError) CheckCrimson else SlateBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClearMessages)
                ) {
                    Text(
                        text = errorMessage ?: infoMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isError) CheckCrimson else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Create & Join Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SlateSurfaceElevated,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCreateMatch,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("create_online_match_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.online_create_match))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { raw ->
                                codeInput = raw.uppercase()
                                    .filter { it.isLetterOrDigit() }
                                    .take(6)
                            },
                            label = { Text(stringResource(R.string.online_join_code_label)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = MonoFontFamily,
                                letterSpacing = 2.sp
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (codeInput.length == 6 && !isBusy) {
                                        onJoinByCode(codeInput)
                                    }
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ChampagneGold,
                                unfocusedBorderColor = SlateBorder,
                                focusedLabelColor = ChampagneGold,
                                cursorColor = ChampagneGold
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("join_code_input")
                        )

                        FilledTonalButton(
                            onClick = { onJoinByCode(codeInput) },
                            enabled = codeInput.length == 6 && !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("join_match_button")
                        ) {
                            Text(stringResource(R.string.online_join_button))
                        }
                    }
                }
            }
        }

        // My Matches
        when (myMatchesState) {
            is OnlineListState.Success -> {
                if (myMatchesState.data.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.online_my_matches),
                            style = MaterialTheme.typography.titleSmall,
                            color = ChampagneGold,
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                        )
                    }
                    items(myMatchesState.data.take(8), key = { "my_${it.id}" }) { match ->
                        MatchRowCard(
                            match = match,
                            currentUserId = currentUserId,
                            isOpenTable = false,
                            onClick = { onOpenMatch(match.id) }
                        )
                    }
                }
            }
            is OnlineListState.Error -> {
                item {
                    Text(
                        text = myMatchesState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CheckCrimson
                    )
                }
            }
            OnlineListState.Loading -> Unit
        }

        // Open Tables
        item {
            Text(
                text = stringResource(R.string.online_open_matches),
                style = MaterialTheme.typography.titleSmall,
                color = SagePrimary,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp)
            )
        }

        when (openMatchesState) {
            OnlineListState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = ChampagneGold
                        )
                    }
                }
            }
            is OnlineListState.Error -> {
                item {
                    Text(
                        text = openMatchesState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CheckCrimson
                    )
                }
            }
            is OnlineListState.Success -> {
                if (openMatchesState.data.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateSurface,
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.online_no_open_matches),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(openMatchesState.data, key = { "open_${it.id}" }) { match ->
                        MatchRowCard(
                            match = match,
                            currentUserId = currentUserId,
                            isOpenTable = true,
                            onClick = { onJoinByCode(match.joinCode) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchRowCard(
    match: OnlineMatch,
    currentUserId: String,
    isOpenTable: Boolean,
    onClick: () -> Unit
) {
    val status = match.parsedStatus()
    val isWhite = currentUserId == match.whiteUid
    val isMyTurn = status == MatchStatus.ACTIVE &&
        ((match.turn == "WHITE" && isWhite) || (match.turn == "BLACK" && !isWhite))

    val title = if (isOpenTable) {
        "${match.whiteName} invites you"
    } else {
        val opponent = if (isWhite) {
            match.blackName.ifBlank { "Waiting for opponent" }
        } else {
            match.whiteName
        }
        "vs $opponent"
    }

    val badgeText = when {
        isOpenTable -> "Join"
        status == MatchStatus.WAITING -> "Waiting"
        status == MatchStatus.FINISHED -> {
            when {
                match.winnerUid.isEmpty() -> "Draw"
                match.winnerUid == currentUserId -> "Won"
                else -> "Lost"
            }
        }
        isMyTurn -> "Your turn"
        else -> "Their turn"
    }

    val badgeColor = when {
        isOpenTable || isMyTurn -> ChampagneGold
        status == MatchStatus.FINISHED && match.winnerUid == currentUserId -> SagePrimary
        status == MatchStatus.FINISHED && match.winnerUid.isNotEmpty() -> CheckCrimson
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, if (isMyTurn) ChampagneGold else SlateBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("match_row_${match.joinCode}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(match.joinCode)
                        if (match.moveCount > 0) {
                            append(" · Move ${(match.moveCount + 1) / 2}")
                        }
                        if (match.lastMoveSan.isNotEmpty()) {
                            append(" (${match.lastMoveSan})")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SlateSurfaceElevated,
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun OnlineWaitingRoom(
    match: OnlineMatch,
    errorMessage: String?,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateSurface,
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .testTag("online_waiting_room")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp,
                    color = ChampagneGold
                )

                Text(
                    text = stringResource(R.string.online_waiting_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = stringResource(R.string.online_waiting_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateSurfaceElevated,
                    border = BorderStroke(1.5.dp, ChampagneGold)
                ) {
                    Text(
                        text = match.joinCode,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = MonoFontFamily,
                            letterSpacing = 6.sp
                        ),
                        color = ChampagneGold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CheckCrimson
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(match.joinCode))
                            copied = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_code_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (copied) "Copied!" else stringResource(R.string.online_copy_code))
                    }

                    FilledTonalButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Challenge me in PomChess! Room code: ${match.joinCode}"
                                )
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share room code"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("share_code_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.online_share_code))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.online_lobby_button))
                    }

                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cancel_room_button")
                    ) {
                        Text(
                            text = stringResource(R.string.online_cancel_room),
                            color = CheckCrimson
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineActiveMatchView(
    state: OnlineMatchUiState,
    match: OnlineMatch,
    currentUserId: String,
    boardPalette: BoardPalette,
    onSquareTap: (com.example.chess.model.Square) -> Unit,
    onBackToLobby: () -> Unit,
    onFlip: () -> Unit,
    onOfferDraw: () -> Unit,
    onAcceptDraw: () -> Unit,
    onClearDrawOffer: () -> Unit,
    onRequestResign: () -> Unit,
    onDismissResign: () -> Unit,
    onConfirmResign: () -> Unit,
    onPromotionSelected: (com.example.chess.model.PieceType) -> Unit,
    onPromotionDismissed: () -> Unit,
    onDismissResult: () -> Unit,
    onShowResult: () -> Unit,
    onClearError: () -> Unit,
    onOpenReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFinished = match.parsedStatus() == MatchStatus.FINISHED
    val whiteAdv = state.position.materialAdvantageWhite()
    val blackAdv = -whiteAdv
    val topColor = if (state.isBoardFlipped) PieceColor.WHITE else PieceColor.BLACK
    val bottomColor = if (state.isBoardFlipped) PieceColor.BLACK else PieceColor.WHITE

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Inline draw banner / error banner
        if (state.errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClearError)
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CheckCrimson,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        } else if (!isFinished && match.drawOfferedBy.isNotEmpty()) {
            val offeredByOpponent = match.drawOfferedBy != currentUserId
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateSurfaceElevated,
                border = BorderStroke(1.dp, ChampagneGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (offeredByOpponent) {
                            stringResource(R.string.online_draw_offered_by_opponent)
                        } else {
                            stringResource(R.string.online_draw_offered_by_you)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (offeredByOpponent) {
                        TextButton(onClick = onAcceptDraw) {
                            Text(stringResource(R.string.online_accept_draw), color = ChampagneGold)
                        }
                        TextButton(onClick = onClearDrawOffer) {
                            Text(
                                stringResource(R.string.online_decline_draw),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        TextButton(onClick = onClearDrawOffer) {
                            Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        OnlinePlayerCard(
            match = match,
            color = topColor,
            currentUserId = currentUserId,
            position = state.position,
            gameStatus = state.gameStatus,
            materialAdvantage = if (topColor == PieceColor.WHITE) whiteAdv else blackAdv,
            isFinished = isFinished
        )

        ChessBoard(
            position = state.position,
            boardPalette = boardPalette,
            isFlipped = state.isBoardFlipped,
            selectedSquare = state.selectedSquare,
            legalMovesForSelected = state.legalMovesForSelected,
            checkedKingSquare = state.checkedKingSquare,
            onSquareTap = onSquareTap,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(vertical = 4.dp)
        )

        OnlinePlayerCard(
            match = match,
            color = bottomColor,
            currentUserId = currentUserId,
            position = state.position,
            gameStatus = state.gameStatus,
            materialAdvantage = if (bottomColor == PieceColor.WHITE) whiteAdv else blackAdv,
            isFinished = isFinished
        )

        Spacer(modifier = Modifier.height(6.dp))

        MoveHistoryStrip(
            moveHistory = state.position.moveHistory,
            turn = state.position.turn,
            gameStatus = state.gameStatus
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onBackToLobby,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("online_back_to_lobby_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.online_lobby_button), maxLines = 1)
            }

            FilledTonalButton(
                onClick = onFlip,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(0.9f)
                    .heightIn(min = 48.dp)
                    .testTag("online_flip_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapVert,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_flip), maxLines = 1)
            }

            if (isFinished) {
                if (match.movesUci.isNotEmpty()) {
                    Button(
                        onClick = onOpenReview,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.25f)
                            .heightIn(min = 48.dp)
                            .testTag("online_ai_review_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_ai_review), maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = onShowResult,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Result", maxLines = 1)
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = onOfferDraw,
                    enabled = match.drawOfferedBy.isEmpty() && !state.isSubmitting,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .heightIn(min = 48.dp)
                        .testTag("online_offer_draw_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Handshake,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.online_offer_draw), maxLines = 1)
                }

                Button(
                    onClick = onRequestResign,
                    enabled = !state.isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = CheckCrimson
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("online_resign_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.online_resign), maxLines = 1)
                }
            }
        }
    }

    val pendingPromotions = state.pendingPromotionMoves
    if (pendingPromotions != null && pendingPromotions.isNotEmpty()) {
        PromotionDialog(
            promotingColor = pendingPromotions.first().piece.color,
            onPieceSelected = onPromotionSelected,
            onDismiss = onPromotionDismissed
        )
    }

    if (state.showResignConfirm) {
        AlertDialog(
            onDismissRequest = onDismissResign,
            containerColor = SlateSurface,
            title = { Text(stringResource(R.string.online_resign_confirm_title)) },
            text = { Text(stringResource(R.string.online_resign_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = onConfirmResign,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CheckCrimson,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.online_resign))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissResign) {
                    Text("Cancel")
                }
            }
        )
    }

    if (state.showResultDialog && isFinished) {
        val outcome = match.parsedOutcome()
        val youWon = match.winnerUid == currentUserId
        val isDraw = match.winnerUid.isEmpty()
        val title = when {
            isDraw -> when (outcome) {
                MatchOutcome.STALEMATE -> "Draw by stalemate"
                MatchOutcome.INSUFFICIENT_MATERIAL -> "Draw by insufficient material"
                else -> "Match drawn"
            }
            youWon -> "Victory!"
            else -> "Defeat"
        }
        val subtitle = when (outcome) {
            MatchOutcome.CHECKMATE -> if (youWon) "You delivered checkmate." else "Your opponent delivered checkmate."
            MatchOutcome.RESIGNATION -> if (youWon) "Your opponent resigned." else "You resigned the match."
            MatchOutcome.DRAW -> "Both players agreed to a draw."
            MatchOutcome.STALEMATE -> "No legal moves remain and the King is not in check."
            MatchOutcome.INSUFFICIENT_MATERIAL -> "Neither side has sufficient mating material."
            MatchOutcome.NONE -> "Match finished."
        }
        AlertDialog(
            onDismissRequest = onDismissResult,
            containerColor = SlateSurface,
            icon = {
                Icon(
                    imageVector = if (isDraw) Icons.Rounded.Balance else Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = ChampagneGold,
                    modifier = Modifier.size(40.dp)
                )
            },
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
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
                        text = "$subtitle\nRoom ${match.joinCode} · ${match.moveCount} plies",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (match.movesUci.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onOpenReview,
                            border = BorderStroke(1.dp, ChampagneGold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("online_result_ai_review_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = ChampagneGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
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
                    onClick = onBackToLobby,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(stringResource(R.string.online_lobby_button))
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = onDismissResult,
                    border = BorderStroke(1.dp, SlateBorder)
                ) {
                    Text(stringResource(R.string.action_review_board))
                }
            }
        )
    }
}

@Composable
private fun OnlinePlayerCard(
    match: OnlineMatch,
    color: PieceColor,
    currentUserId: String,
    position: com.example.chess.model.ChessPosition,
    gameStatus: GameStatus,
    materialAdvantage: Int,
    isFinished: Boolean
) {
    val uid = if (color == PieceColor.WHITE) match.whiteUid else match.blackUid
    val rawName = if (color == PieceColor.WHITE) match.whiteName else match.blackName
    val displayName = if (uid == currentUserId) "$rawName (You)" else rawName.ifBlank { "Opponent" }
    val capturesByPlayer = if (color == PieceColor.WHITE) position.capturedBlack else position.capturedWhite
    val isActiveTurn = !isFinished && position.turn == color
    val inCheck = (gameStatus == GameStatus.CHECK || gameStatus == GameStatus.CHECKMATE) &&
        position.turn == color

    PlayerHudCard(
        playerName = displayName,
        pieceColor = color,
        isAi = false,
        isActiveTurn = isActiveTurn,
        isThinking = false,
        isInCheck = inCheck,
        capturedPieces = capturesByPlayer,
        materialAdvantage = materialAdvantage
    )
}

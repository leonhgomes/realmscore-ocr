package de.morzo.realmscore.ui.table

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LeadingIconTab
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.morzo.realmscore.R
import de.morzo.realmscore.di.AppContainer
import de.morzo.realmscore.domain.game.HandRules
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.TableSetup
import de.morzo.realmscore.ui.components.CardPicker
import de.morzo.realmscore.ui.sandbox.CardSlot
import de.morzo.realmscore.ui.sandbox.SANDBOX_SCAN_LIMIT
import de.morzo.realmscore.ui.sandbox.SandboxScoreSection
import de.morzo.realmscore.ui.sandbox.components.CardPickStage
import de.morzo.realmscore.ui.sandbox.components.HandSlotsRow
import de.morzo.realmscore.ui.sandbox.components.JokerSection
import de.morzo.realmscore.ui.sandbox.components.SandboxCursedItemsSection
import de.morzo.realmscore.ui.sandbox.components.SandboxDiscardSection
import de.morzo.realmscore.ui.scan.CameraScanScreen
import de.morzo.realmscore.ui.scan.cameraIsSideways
import de.morzo.realmscore.ui.util.displayName
import de.morzo.realmscore.ui.util.sortedByLocalizedSuitAndName
import kotlinx.coroutines.launch
import java.util.UUID

/** A card being chosen: for [seat], in the place of [oldKey] or as an additional one. */
private data class CardEdit(val seat: Seat, val oldKey: String?)

/**
 * The whole table at the end of a game: a tab for the scoreboard, each player and the discard pile.
 * "Next" leads from photo to photo until every hand is in.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoundTableScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    viewModel: RoundTableViewModel = viewModel(
        factory = RoundTableViewModel.Factory {
            RoundTableViewModel(
                cardLookup = container.cardLookup,
                engine = container.scoringEngine,
                optimalSolver = container.optimalSolver,
                allCursedItems = container.cursedItemLookup.getAll(),
                expansionSetting = container.settingsRepository.expansionEnabled,
                savedSetup = container.settingsRepository.tableSetup,
                saveSetup = container.settingsRepository::setTableSetup,
            )
        },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val searchEnabled by container.settingsRepository.pickerSearchEnabled
        .collectAsStateWithLifecycle(initialValue = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // Non-null while the camera is open for the selected seat. Every opening gets its own key and so its
    // own scan ViewModel: a reused one would hand back the previous photo's cards at once.
    var scanEntryKey by rememberSaveable { mutableStateOf<String?>(null) }
    // The selected player's hand is being picked card by card.
    var picking by rememberSaveable { mutableStateOf(false) }
    var cardEdit by remember { mutableStateOf<CardEdit?>(null) }
    var renaming by remember { mutableStateOf<Int?>(null) }

    val open = { seat: Seat? ->
        picking = false
        scanEntryKey = null
        viewModel.select(seat)
    }
    val openCamera = { seat: Seat ->
        // An undo would throw away the new photo.
        snackbar.currentSnackbarData?.dismiss()
        open(seat)
        scanEntryKey = "table-${UUID.randomUUID()}"
    }

    val selected = state.selected
    // The seat is gone after the process was killed, while the key is restored.
    val scanKey = scanEntryKey.takeIf { selected != null }

    BackHandler(enabled = selected != null) {
        when {
            scanKey != null -> scanEntryKey = null
            picking -> picking = false
            else -> open(null)
        }
    }

    val cameraSideways = cameraIsSideways()
    val name = selected?.let { seatName(it, state) } ?: stringResource(R.string.table_scoreboard)
    val scanTitle = stringResource(R.string.table_scan_title, name)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            // Lying on its side, the phone has no height to spare: the camera shows the title itself.
            if (scanKey == null || !cameraSideways) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (scanKey != null) scanTitle else name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (selected is Seat.Player && scanKey == null) {
                                IconButton(onClick = { renaming = selected.index }) {
                                    Icon(Icons.Default.Edit, stringResource(R.string.table_rename_player))
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        if (scanKey != null) {
                            IconButton(onClick = { scanEntryKey = null }) {
                                Icon(Icons.Default.Close, stringResource(R.string.action_cancel))
                            }
                        }
                    },
                    actions = {
                        if (scanKey == null) {
                            if (selected is Seat.Player) {
                                IconButton(onClick = { openCamera(selected) }) {
                                    Icon(Icons.Default.CameraAlt, stringResource(R.string.camera_scan_title))
                                }
                            }
                            IconButton(onClick = onOpenSettings) {
                                Icon(Icons.Default.Settings, stringResource(R.string.tab_settings))
                            }
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (scanKey == null) {
                BottomBar(
                    state = state,
                    picking = picking,
                    onPicked = { picking = false },
                    onScoreboard = { open(null) },
                    onScan = openCamera,
                    onNewGame = {
                        viewModel.newGame()
                        scope.launch {
                            val result = snackbar.showSnackbar(
                                message = context.getString(R.string.table_new_game_done),
                                actionLabel = context.getString(R.string.table_undo),
                                duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) viewModel.undoNewGame()
                        }
                    },
                )
            }
        },
    ) { padding ->
        if (scanKey != null && selected != null) {
            CameraScanScreen(
                modifier = Modifier.padding(padding),
                scanner = container.cardScanner,
                maxCards = when {
                    !container.cardScanner.usesFanLayout -> SANDBOX_SCAN_LIMIT
                    // The fan engine lays out its guide for the expected number of cards.
                    selected is Seat.Player -> usualHandSize(state, selected.index)
                    else -> state.discardMax
                },
                newSuits = state.expansionEnabled,
                entryKey = scanKey,
                // A card already seen elsewhere is kept and reported: the earlier photo may be the wrong one.
                excludedKeys = emptySet(),
                withItems = selected is Seat.Player,
                title = scanTitle,
                onClose = { scanEntryKey = null },
                onScanComplete = { result ->
                    val taken = viewModel.setCardsFromScan(
                        selected,
                        result.cards.sortedByLocalizedSuitAndName(context),
                        result.items,
                    )
                    scanEntryKey = null
                    if (taken.isNotEmpty()) {
                        val locale = context.resources.configuration.locales[0]
                        val list = taken.joinToString(", ") { (item, index) ->
                            val name = state.allPlayers[index].name
                                ?: context.getString(R.string.table_player_default, index + 1)
                            "${item.displayName(locale)} ($name)"
                        }
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.table_items_taken, list)) }
                    }
                },
                onManual = {
                    scanEntryKey = null
                    if (selected is Seat.Player && state.cardsAt(selected).isEmpty()) picking = true
                    // Also called when the permission is denied; say why the camera went away.
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        scope.launch {
                            snackbar.showSnackbar(context.getString(R.string.camera_scan_permission_rationale))
                        }
                    }
                },
            )
            return@Scaffold
        }

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            SeatTabs(state = state, onSelect = open)
            if (selected is Seat.Player && picking) {
                CardPickStage(
                    slots = state.cardsAt(selected).toSlots(),
                    usualHandSize = usualHandSize(state, selected.index),
                    allCards = viewModel.allCards,
                    showSearch = searchEnabled,
                    onOpenCamera = { openCamera(selected) },
                    onCardChosen = { slot, card ->
                        viewModel.setCard(selected, state.cardsAt(selected).getOrNull(slot)?.key, card)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .imePadding()
                        .padding(16.dp),
                )
                return@Column
            }
            // Each place scrolls on its own.
            key(selected) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DuplicateWarnings(state)
                    when (selected) {
                        null -> Scoreboard(
                            state = state,
                            onPlayerCountChange = viewModel::setPlayerCount,
                            onOpen = open,
                        )
                        is Seat.Player -> PlayerPage(
                            container = container,
                            viewModel = viewModel,
                            state = state,
                            index = selected.index,
                            onOpenCamera = { openCamera(selected) },
                            onPickManually = { picking = true },
                            onEditCard = { cardEdit = CardEdit(selected, it) },
                        )
                        Seat.Discard -> SandboxDiscardSection(
                            cards = state.discardCards,
                            maxCards = state.discardMax,
                            expanded = true,
                            onExpandedChange = null,
                            onOpenCamera = { openCamera(Seat.Discard) },
                            onAddCard = { cardEdit = CardEdit(Seat.Discard, null) },
                            onCardTap = { cardEdit = CardEdit(Seat.Discard, it.key) },
                            onClear = viewModel::clearDiscard,
                        )
                    }
                }
            }
        }
    }

    cardEdit?.let { (seat, oldKey) ->
        CardPicker(
            allCards = viewModel.allCards,
            // Cards of the other places stay on offer: theirs may be the wrong one.
            excludedKeys = state.cardsAt(seat).map { it.key }.toSet() - setOfNotNull(oldKey),
            highlightedKey = oldKey,
            onCardChosen = { card ->
                viewModel.setCard(seat, oldKey, card)
                cardEdit = null
            },
            onDismiss = { cardEdit = null },
            showClearButton = oldKey != null,
            onClear = {
                oldKey?.let { viewModel.removeCard(seat, it) }
                cardEdit = null
            },
        )
    }

    renaming?.let { index ->
        RenameDialog(
            initialName = state.allPlayers[index].name.orEmpty(),
            placeholder = stringResource(R.string.table_player_default, index + 1),
            onConfirm = { name ->
                viewModel.renamePlayer(index, name)
                renaming = null
            },
            onDismiss = { renaming = null },
        )
    }
}

private fun List<CardDefinition>.toSlots(): List<CardSlot> =
    map { CardSlot.Filled(it) } + CardSlot.Empty

private fun usualHandSize(state: RoundTableUiState, index: Int): Int =
    HandRules.slotCount(state.expansionEnabled, state.allPlayers[index].cursedItems.isNotEmpty())

@Composable
private fun seatName(seat: Seat, state: RoundTableUiState): String = when (seat) {
    is Seat.Player -> state.allPlayers[seat.index].name
        ?: stringResource(R.string.table_player_default, seat.index + 1)
    Seat.Discard -> stringResource(R.string.table_discard)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeatTabs(state: RoundTableUiState, onSelect: (Seat?) -> Unit) {
    val duplicateSeats = state.duplicates.flatMap { it.seats }.toSet()
    PrimaryScrollableTabRow(
        selectedTabIndex = (state.seats.indexOf(state.selected) + 1).coerceAtLeast(0),
        edgePadding = 8.dp,
    ) {
        Tab(
            selected = state.selected == null,
            onClick = { onSelect(null) },
            text = { Text(stringResource(R.string.table_scoreboard)) },
        )
        state.seats.forEach { seat ->
            val icon: ImageVector? = when {
                seat in duplicateSeats -> Icons.Default.Warning
                state.cardsAt(seat).isNotEmpty() -> Icons.Default.Check
                else -> null
            }
            val label = @Composable { Text(seatName(seat, state), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (icon == null) {
                Tab(selected = seat == state.selected, onClick = { onSelect(seat) }, text = label)
            } else {
                LeadingIconTab(
                    selected = seat == state.selected,
                    onClick = { onSelect(seat) },
                    icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    text = label,
                )
            }
        }
    }
}

/** The repeated cards of the selected place, or all of them on the scoreboard. */
@Composable
private fun DuplicateWarnings(state: RoundTableUiState) {
    val shown = state.duplicates.filter { state.selected == null || state.selected in it.seats }
    if (shown.isEmpty()) return
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            shown.forEach { duplicate ->
                val places = duplicate.seats.map { seatName(it, state) }.joinToString(", ")
                Text(
                    text = stringResource(R.string.table_duplicate, duplicate.card.displayName(), places),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun Scoreboard(
    state: RoundTableUiState,
    onPlayerCountChange: (Int) -> Unit,
    onOpen: (Seat) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.sandbox_player_count, state.playerCount),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { onPlayerCountChange(state.playerCount - 1) },
            enabled = state.playerCount > TableSetup.MIN_PLAYERS,
        ) {
            Icon(Icons.Default.Remove, stringResource(R.string.table_fewer_players))
        }
        IconButton(
            onClick = { onPlayerCountChange(state.playerCount + 1) },
            enabled = state.playerCount < TableSetup.MAX_PLAYERS,
        ) {
            Icon(Icons.Default.Add, stringResource(R.string.table_more_players))
        }
    }
    state.standings.forEach { standing ->
        // A leader is no winner while hands are missing.
        val winner = standing.rank == 1 && state.allHandsIn
        Surface(
            onClick = { onOpen(Seat.Player(standing.index)) },
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 1.dp,
            color = if (winner) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (standing.rank != null) {
                    Text(
                        text = "${standing.rank}.",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.width(32.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = seatName(Seat.Player(standing.index), state),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (winner) FontWeight.Bold else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (standing.rank == null) {
                        Text(stringResource(R.string.table_no_cards), style = MaterialTheme.typography.bodyMedium)
                    } else if (standing.player.hasOpenJokers) {
                        Text(
                            text = stringResource(R.string.table_open_jokers),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (winner) {
                    Icon(Icons.Default.EmojiEvents, stringResource(R.string.table_winner))
                    Spacer(Modifier.width(8.dp))
                }
                if (standing.rank != null) {
                    Text(
                        text = stringResource(R.string.sandbox_score, standing.score),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        }
    }
    // Its tab lies beyond the edge of the screen.
    if (state.showDiscard) {
        Surface(
            onClick = { onOpen(Seat.Discard) },
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.table_discard),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (state.discardCards.isEmpty()) {
                        stringResource(R.string.table_no_cards)
                    } else {
                        stringResource(R.string.round_summary_discard_count, state.discardCards.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun PlayerPage(
    container: AppContainer,
    viewModel: RoundTableViewModel,
    state: RoundTableUiState,
    index: Int,
    onOpenCamera: () -> Unit,
    onPickManually: () -> Unit,
    onEditCard: (oldKey: String?) -> Unit,
) {
    val player = state.allPlayers[index]
    var itemsExpanded by rememberSaveable { mutableStateOf(false) }

    if (player.cards.isEmpty()) {
        Button(onClick = onOpenCamera, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.camera_scan_title))
        }
        OutlinedButton(onClick = onPickManually, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.camera_scan_manual))
        }
    } else {
        Text(
            text = stringResource(R.string.sandbox_hand_count, player.cards.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HandSlotsRow(
            slots = player.cards.toSlots(),
            onSlotTap = { slot -> onEditCard(player.cards.getOrNull(slot)?.key) },
        )
        JokerSection(
            jokers = player.jokers,
            assignments = player.jokerAssignments,
            allCards = viewModel.allCards,
            handCards = player.cards,
            onAssignmentChange = { jokerKey, assignment ->
                viewModel.setJokerAssignment(index, jokerKey, assignment)
            },
            onOptimal = { viewModel.optimiseJokers(index) },
            optimalRunning = state.optimisingPlayer != null,
        )
    }

    SandboxCursedItemsSection(
        allItems = viewModel.allCursedItems,
        selected = player.cursedItems,
        points = player.cursedPoints(state.playerCount),
        playerCount = state.playerCount,
        expanded = itemsExpanded,
        onExpandedChange = { itemsExpanded = it },
        onToggle = { viewModel.toggleCursedItem(index, it) },
        usedByOthers = state.players.filterIndexed { other, _ -> other != index }
            .flatMap { it.cursedItems }.map { it.key }.toSet(),
    )

    player.result?.let { result ->
        SandboxScoreSection(
            score = player.score(state.playerCount),
            cursedItems = player.cursedItems,
            cursedPoints = player.cursedPoints(state.playerCount),
            cards = player.cards,
            result = result,
            cardLookup = container.cardLookup::getByKey,
        )
    }
}

/** Left the way out, right the next step; the next step alone once there is only one. */
@Composable
private fun BottomBar(
    state: RoundTableUiState,
    picking: Boolean,
    onPicked: () -> Unit,
    onScoreboard: () -> Unit,
    onScan: (Seat) -> Unit,
    onNewGame: () -> Unit,
) {
    Surface(tonalElevation = 4.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (picking) {
                Button(onClick = onPicked, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.sandbox_show_points))
                }
                return@Row
            }
            val onBoard = state.selected == null
            val next = state.nextEmptySeat()
            val leftLabel = stringResource(if (onBoard) R.string.table_new_game else R.string.table_scoreboard)
            val onLeft = if (onBoard) onNewGame else onScoreboard
            if (next == null) {
                Button(onClick = onLeft, modifier = Modifier.weight(1f)) { Text(leftLabel) }
                return@Row
            }
            if (!onBoard || state.hasCards) {
                OutlinedButton(onClick = onLeft, modifier = Modifier.weight(1f)) { Text(leftLabel, maxLines = 1) }
            }
            Button(onClick = { onScan(next) }, modifier = Modifier.weight(1.6f)) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (state.hasCards || !onBoard) {
                        stringResource(R.string.table_next, seatName(next, state))
                    } else {
                        stringResource(R.string.table_take_photos)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RenameDialog(
    initialName: String,
    placeholder: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.table_rename_player)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

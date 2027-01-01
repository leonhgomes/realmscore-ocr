package de.morzo.realmscore.ui.table

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.morzo.realmscore.data.cards.CardLookup
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.CursedItem
import de.morzo.realmscore.domain.model.TableSetup
import de.morzo.realmscore.domain.scoring.JokerAssignment
import de.morzo.realmscore.domain.scoring.ScoringEngine
import de.morzo.realmscore.domain.scoring.ScoringInput
import de.morzo.realmscore.domain.scoring.solver.OptimalSolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The table at the end of one game: the hand of every player plus the shared discard pile. A hand has no
 * fixed size, because cards, cursed items and game variants all change it.
 */
class RoundTableViewModel(
    private val cardLookup: CardLookup,
    private val engine: ScoringEngine,
    private val optimalSolver: OptimalSolver,
    val allCursedItems: List<CursedItem> = emptyList(),
    expansionSetting: Flow<Boolean>? = null,
    savedSetup: Flow<TableSetup>? = null,
    private val saveSetup: (suspend (TableSetup) -> Unit)? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoundTableUiState())
    val uiState: StateFlow<RoundTableUiState> = _uiState.asStateFlow()

    /** What [newGame] cleared, until the next one. */
    private var previousGame: RoundTableUiState? = null

    val allCards: List<CardDefinition>
        get() = cardLookup.cardsFor(_uiState.value.expansionEnabled)

    init {
        savedSetup?.let { saved -> viewModelScope.launch { applySetup(saved.first()) } }
        expansionSetting?.let { setting -> viewModelScope.launch { setting.collect(::setExpansionEnabled) } }
    }

    private fun applySetup(setup: TableSetup) {
        _uiState.update { state ->
            state.copy(
                playerCount = setup.playerCount.coerceIn(TableSetup.MIN_PLAYERS, TableSetup.MAX_PLAYERS),
                allPlayers = state.allPlayers.mapIndexed { index, player ->
                    player.copy(name = setup.names.getOrNull(index))
                },
            ).rescored()
        }
    }

    private fun persistSetup() {
        val save = saveSetup ?: return
        val state = _uiState.value
        viewModelScope.launch { save(TableSetup(state.playerCount, state.allPlayers.map { it.name })) }
    }

    fun select(seat: Seat?) {
        _uiState.update { it.copy(selected = seat) }
    }

    /** A seat taken away keeps its cards, so a slip of the finger costs nothing. */
    fun setPlayerCount(count: Int) {
        _uiState.update {
            it.copy(playerCount = count.coerceIn(TableSetup.MIN_PLAYERS, TableSetup.MAX_PLAYERS)).rescored()
        }
        persistSetup()
    }

    fun renamePlayer(index: Int, name: String) {
        val clean = name.replace('\n', ' ').trim().ifEmpty { null }
        updatePlayer(index) { it.copy(name = clean) }
        persistSetup()
    }

    /**
     * What was recognised in a photo of [seat]. A hand is replaced, with its joker choices. The discard
     * pile grows, as a full one may take several photos, and holds no items.
     *
     * Cursed [items] in the photo replace the player's. A photo without any leaves those alone, as they
     * may have been chosen by hand, and a photo of items only adds them to the hand on screen. Each item
     * exists once, so the photo takes it from any other player; returns those taken, with the index of
     * the player who had them.
     */
    fun setCardsFromScan(
        seat: Seat,
        cards: List<CardDefinition>,
        items: List<CursedItem> = emptyList(),
    ): List<Pair<CursedItem, Int>> {
        if (seat !is Seat.Player) {
            updateDiscard { it + cards }
            return emptyList()
        }
        val taken = _uiState.value.players.flatMapIndexed { index, player ->
            if (index == seat.index) emptyList() else player.cursedItems.filter { it in items }.map { it to index }
        }
        _uiState.update { state ->
            state.copy(
                allPlayers = state.allPlayers.mapIndexed { index, player ->
                    when {
                        index != seat.index -> player.copy(cursedItems = player.cursedItems - items.toSet())
                        cards.isEmpty() -> player.copy(cursedItems = (player.cursedItems + items).distinct())
                        else -> player.withCards(cards).copy(
                            jokerAssignments = emptyMap(),
                            cursedItems = items.ifEmpty { player.cursedItems },
                        )
                    }
                },
            ).rescored()
        }
        return taken
    }

    /** Puts [card] in the place of [oldKey], or adds it if that is null. */
    fun setCard(seat: Seat, oldKey: String?, card: CardDefinition) = editCards(seat) { cards ->
        if (oldKey == null) cards + card else cards.map { if (it.key == oldKey) card else it }
    }

    fun removeCard(seat: Seat, key: String) = editCards(seat) { cards -> cards.filter { it.key != key } }

    fun clearDiscard() = updateDiscard { emptyList() }

    private fun editCards(seat: Seat, edit: (List<CardDefinition>) -> List<CardDefinition>) {
        when (seat) {
            is Seat.Player -> updatePlayer(seat.index) { it.withCards(edit(it.cards)) }
            Seat.Discard -> updateDiscard(edit)
        }
    }

    fun setJokerAssignment(index: Int, jokerKey: String, assignment: JokerAssignment?) = updatePlayer(index) {
        it.copy(
            jokerAssignments = if (assignment == null) it.jokerAssignments - jokerKey else it.jokerAssignments + (jokerKey to assignment),
            jokersOptimised = false,
        )
    }

    /** Marks a cursed item as used by the player, or takes it back. Each item exists once. */
    fun toggleCursedItem(index: Int, key: String) {
        val item = allCursedItems.firstOrNull { it.key == key } ?: return
        val state = _uiState.value
        if (state.players.withIndex().any { (other, player) -> other != index && item in player.cursedItems }) return
        updatePlayer(index) {
            it.copy(cursedItems = if (item in it.cursedItems) it.cursedItems - item else it.cursedItems + item)
        }
    }

    fun optimiseJokers(index: Int) {
        val state = _uiState.value
        if (state.optimisingPlayer != null) return
        val player = state.allPlayers[index]
        _uiState.update { it.copy(optimisingPlayer = index) }
        viewModelScope.launch {
            // An unknown discard pile keeps the solver from pulling a card for the Necromancer.
            val seed = state.scoringInput(player).copy(discardScanned = false)
            val best = withContext(Dispatchers.Default) { optimalSolver.findOptimal(seed) }
            _uiState.update { current ->
                val done = current.copy(optimisingPlayer = null)
                // The hand may have changed meanwhile.
                if (current.allPlayers[index].cards != player.cards) return@update done
                done.withPlayer(index) {
                    it.copy(jokerAssignments = best.bestInput.jokerAssignments, jokersOptimised = true)
                }
            }
        }
    }

    /** Clears hands, items and discard pile. Names and player count stay. */
    fun newGame() {
        _uiState.update { state ->
            previousGame = state
            RoundTableUiState(
                allPlayers = state.allPlayers.map { TablePlayer(name = it.name) },
                playerCount = state.playerCount,
                expansionEnabled = state.expansionEnabled,
            )
        }
    }

    fun undoNewGame() {
        val previous = previousGame ?: return
        previousGame = null
        _uiState.value = previous.copy(optimisingPlayer = null)
            .inEdition(_uiState.value.expansionEnabled)
    }

    fun setExpansionEnabled(enabled: Boolean) = _uiState.update { it.inEdition(enabled) }

    /**
     * Changes to the edition of the expansion switch: cards both games have are exchanged, and cards only
     * the expansion has go. So do joker choices, which may point to a card or suit that is now missing.
     */
    private fun RoundTableUiState.inEdition(enabled: Boolean): RoundTableUiState {
        if (expansionEnabled == enabled) return this
        fun List<CardDefinition>.converted() = mapNotNull { cardLookup.editionFor(it, enabled) }
        val discard = discardCards.converted()
        return copy(
            expansionEnabled = enabled,
            allPlayers = allPlayers.map {
                it.withCards(it.cards.converted()).copy(jokerAssignments = emptyMap())
            },
            discardCards = discard,
            selected = selected.takeUnless { it == Seat.Discard && !enabled && discard.isEmpty() },
        ).rescored()
    }

    /** Choices go with their joker. */
    private fun TablePlayer.withCards(newCards: List<CardDefinition>): TablePlayer {
        val distinct = newCards.distinctBy { it.key }
        val keys = distinct.map { it.key }.toSet()
        return copy(
            cards = distinct,
            jokerAssignments = jokerAssignments.filterKeys { it in keys },
            jokersOptimised = false,
        )
    }

    private fun updatePlayer(index: Int, edit: (TablePlayer) -> TablePlayer) =
        _uiState.update { it.withPlayer(index, edit) }

    private fun updateDiscard(edit: (List<CardDefinition>) -> List<CardDefinition>) = _uiState.update { state ->
        state.copy(discardCards = edit(state.discardCards).distinctBy { it.key }).rescored()
    }

    private fun RoundTableUiState.withPlayer(index: Int, edit: (TablePlayer) -> TablePlayer) =
        copy(allPlayers = allPlayers.mapIndexed { i, player -> if (i == index) edit(player) else player }).rescored()

    /** Every hand, since one change can touch all: the discard pile and the player count are shared. */
    private fun RoundTableUiState.rescored(): RoundTableUiState = copy(
        allPlayers = allPlayers.map { player ->
            player.copy(result = if (player.cards.isEmpty()) null else engine.score(scoringInput(player)))
        },
    )

    private fun RoundTableUiState.scoringInput(player: TablePlayer) = ScoringInput(
        hand = player.cards,
        jokerAssignments = player.jokerAssignments,
        discardPile = scoredDiscard,
        discardScanned = discardCards.isNotEmpty(),
        newSuits = expansionEnabled,
        playerCount = playerCount,
    )

    class Factory(private val create: () -> RoundTableViewModel) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
    }
}

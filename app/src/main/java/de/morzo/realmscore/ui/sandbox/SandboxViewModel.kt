package de.morzo.realmscore.ui.sandbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import de.morzo.realmscore.data.cards.CardLookup
import de.morzo.realmscore.data.cards.CursedItemLookup
import de.morzo.realmscore.domain.game.HandRules
import de.morzo.realmscore.domain.model.JokerType
import de.morzo.realmscore.domain.scoring.joker.JokerTargets
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.CursedItem
import de.morzo.realmscore.domain.model.Suit
import de.morzo.realmscore.domain.model.totalPoints
import de.morzo.realmscore.domain.model.FavoriteCard
import de.morzo.realmscore.domain.model.SandboxFavorite
import de.morzo.realmscore.domain.repository.GameRepository
import de.morzo.realmscore.domain.repository.HandCardRepository
import de.morzo.realmscore.domain.repository.ProfileRepository
import de.morzo.realmscore.domain.repository.RoundRepository
import de.morzo.realmscore.domain.repository.SandboxFavoriteRepository
import de.morzo.realmscore.domain.scoring.JokerAssignment
import de.morzo.realmscore.domain.scoring.ScoringEngine
import de.morzo.realmscore.domain.scoring.ScoringInput
import de.morzo.realmscore.domain.scoring.ScoringResult
import de.morzo.realmscore.domain.scoring.solver.OptimalSolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The most cards a hand photo is read for. Not a rule, only a bound far above any hand: in the Sandbox
 * a hand has no fixed size, because cards, cursed items and game variants all change it.
 */
const val SANDBOX_SCAN_LIMIT = 30

/** Default player count of a fresh sandbox (only the Dschinn reads it). */
private const val SANDBOX_DEFAULT_PLAYERS = 4

sealed class CardSlot {
    data object Empty : CardSlot()
    data class Filled(val card: CardDefinition) : CardSlot()
}

/** The slots of a hand: its cards and one empty slot, where the next card goes. */
private fun handSlots(cards: List<CardDefinition>): List<CardSlot> =
    cards.map { CardSlot.Filled(it) } + CardSlot.Empty

data class OriginBanner(
    val gameId: String,
    val roundNumber: Int,
    val playerName: String,
    val gameDisplayName: String?,
    val gameStartedAt: Long,
)

/**
 * Serializable-by-value snapshot of a Sandbox hand (Phase 22). Carries only card keys plus joker
 * assignments (which now include the Necromancer pull), so it can pre-fill another [SandboxViewModel]
 * (Multi-Hand left column) or be turned into a [FavoriteCard] list.
 */
data class HandSnapshot(
    val slotKeys: List<String?>,
    val jokerAssignments: Map<String, JokerAssignment>,
    /** What the hand was scored against; null (saved favorites) keeps the receiving sandbox's own. */
    val table: SandboxTable? = null,
) {
    /** The same table without a hand or used items: the other player's side of a comparison. */
    fun withoutHand(): HandSnapshot = HandSnapshot(
        slotKeys = emptyList(),
        jokerAssignments = emptyMap(),
        table = table?.copy(cursedItems = emptyList()),
    )
}

/** Everything besides the hand cards that counts for a sandbox score. */
data class SandboxTable(
    val newSuits: Boolean,
    val playerCount: Int,
    val cursedItems: List<CursedItem>,
    val discardCards: List<CardDefinition>,
    val discardScanned: Boolean,
)

data class SandboxUiState(
    /** The hand, always with one empty slot at the end: a hand has no fixed size here. */
    val slots: List<CardSlot> = handSlots(emptyList()),
    val jokerAssignments: Map<String, JokerAssignment> = emptyMap(),
    val scoringResult: ScoringResult? = null,
    val optimalRunning: Boolean = false,
    val originBanner: OriginBanner? = null,
    /** The discard pile: the Undead score it, and the Necromancer pulls from it. */
    val discardCards: List<CardDefinition> = emptyList(),
    /** Whether the discard pile is known, which limits the Necromancer to [discardCards]. */
    val discardScanned: Boolean = false,
    val isLoadingLaunchData: Boolean = false,
    // Favorite/hand naming (spec 25.6). [favoriteId] non-null ⇒ this exact hand is persisted as a
    // favorite (filled star); any hand edit clears the link. [handName] is the free-text name shown
    // in the header, kept even while unsaved so it sticks when the hand is later starred.
    val favoriteId: String? = null,
    val favoriteNumber: Int? = null,
    val handName: String? = null,
    /** The expansion switch in Options, which every new hand follows. */
    val expansionEnabled: Boolean = true,
    /**
     * Whether this hand is played with the expansion's cards. Differs from [expansionEnabled] only for
     * a hand that brings its own mode: a favorite with expansion cards, or one from a round.
     */
    val newSuits: Boolean = expansionEnabled,
    /** Player count assumed for the Dschinn (+10 per opponent) and the Spyglass. */
    val playerCount: Int = SANDBOX_DEFAULT_PLAYERS,
    /** The cursed items the player used. They count with either setting of the expansion switch. */
    val cursedItems: List<CursedItem> = emptyList(),
) {
    /** Cards plus cursed items. */
    val score: Int get() = (scoringResult?.totalScore ?: 0) + cursedPoints

    val cursedPoints: Int get() = cursedItems.totalPoints(playerCount)

    /** The largest discard pile the rules allow; more cards than this point to a leftover pile. */
    val discardMax: Int get() = HandRules.discardMax(newSuits, playerCount)

    /** Only the Undead (new suits) score the discard pile. */
    val showDiscard: Boolean get() = newSuits || discardCards.isNotEmpty()

    val filledCards: List<CardDefinition>
        get() = slots.mapNotNull { (it as? CardSlot.Filled)?.card }

    /** Any hand with cards may be saved as a favorite. */
    val canSaveFavorite: Boolean
        get() = filledCards.isNotEmpty()

    /** Whether the current hand is currently persisted as a favorite (drives the star toggle). */
    val isFavorite: Boolean get() = favoriteId != null

    /**
     * Every card needing a generic joker choice row (substitution jokers + Island/Fountain). The
     * Necromancer is a JokerType too but renders as its own dedicated row in the joker section
     * (with a full card picker), so it is excluded here.
     */
    val jokerCardsInHand: List<CardDefinition>
        get() = filledCards.filter { it.jokerType != null && it.jokerType != JokerType.NECROMANCER }

    /** The Necromancer in hand (base or expansion edition), if any. */
    val necromancerCard: CardDefinition?
        get() = filledCards.firstOrNull { it.jokerType == JokerType.NECROMANCER }

    /**
     * The Necromancer whose pull was chosen in the app, as in a hand taken over from a round. Otherwise
     * the pull was made at the table and the pulled card is one of the hand cards, so the Sandbox
     * neither offers nor asks for another.
     */
    val pullingNecromancer: CardDefinition?
        get() = necromancerCard?.takeIf { jokerAssignments[it.key]?.targetCardKey != null }
}

class SandboxViewModel(
    private val launchData: SandboxLaunchData,
    private val cardLookup: CardLookup,
    private val engine: ScoringEngine,
    private val optimalSolver: OptimalSolver,
    private val handCardRepo: HandCardRepository?,
    private val roundRepo: RoundRepository?,
    private val gameRepo: GameRepository?,
    private val profileRepo: ProfileRepository?,
    private val favoriteRepo: SandboxFavoriteRepository?,
    /** The cursed items to choose from. */
    val allCursedItems: List<CursedItem> = emptyList(),
    /** The expansion switch in Options; null for a compare hand, which keeps the mode it was opened with. */
    private val expansionSetting: Flow<Boolean>? = null,
) : ViewModel() {

    /** The sandbox's card pool (base, or with the expansion's new suits). */
    val allCards: List<CardDefinition>
        get() = cardLookup.cardsFor(_uiState.value.newSuits)

    private val _uiState = MutableStateFlow(SandboxUiState())

    val uiState: StateFlow<SandboxUiState> = _uiState.asStateFlow()

    /** Emits the favorite number each time the star toggle persists a hand, for the snackbar. */
    private val _favoriteSaved = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val favoriteSaved: SharedFlow<Int> = _favoriteSaved.asSharedFlow()

    init {
        expansionSetting?.let { setting ->
            viewModelScope.launch { setting.collect(::setExpansionEnabled) }
        }
        when (val data = launchData) {
            is SandboxLaunchData.Empty -> Unit
            is SandboxLaunchData.FromRound -> {
                _uiState.update { it.copy(isLoadingLaunchData = true) }
                viewModelScope.launch { loadFromRound(data) }
            }
            is SandboxLaunchData.FromFavorite -> {
                _uiState.update { it.copy(isLoadingLaunchData = true) }
                viewModelScope.launch { loadFromFavorite(data.favoriteId) }
            }
            is SandboxLaunchData.Prefilled -> {
                _uiState.update { it.applySnapshot(data.snapshot) }
            }
        }
    }

    /**
     * Makes sure the switch is known before a saved hand is loaded. Arriving later, it would count as
     * changed by the user and take the hand's expansion cards away.
     */
    private suspend fun awaitExpansionSetting() {
        expansionSetting?.let { setExpansionEnabled(it.first()) }
    }

    private suspend fun loadFromRound(data: SandboxLaunchData.FromRound) {
        awaitExpansionSetting()
        val handRepo = handCardRepo ?: return clearLoading()
        val rRepo = roundRepo ?: return clearLoading()
        val gRepo = gameRepo ?: return clearLoading()
        val pRepo = profileRepo ?: return clearLoading()

        val saved = handRepo.getHand(data.roundId, data.profileId) ?: return clearLoading()
        val round = rRepo.getRoundById(data.roundId) ?: return clearLoading()
        val game = gRepo.getById(data.gameId) ?: return clearLoading()
        val profile = pRepo.getById(data.profileId) ?: return clearLoading()

        val discardKeys = rRepo.getDiscardCards(data.roundId)
        val discardCards = discardKeys.mapNotNull { cardLookup.getByKey(it) }

        val orderedEntries = saved.cards.sortedBy { it.position }
        val cards = orderedEntries.mapNotNull { cardLookup.getByKey(it.cardKey) }
        val playerCount = gRepo.getParticipants(data.gameId).size

        // Every chosen target — substitution jokers, Island/Fountain and the Necromancer pull — is
        // persisted on its own HandCard's jokerTargetCardKey column, so they all rebuild uniformly
        // into joker assignments keyed by their card.
        val jokerAssignments: Map<String, JokerAssignment> = orderedEntries
            .filter { it.jokerTargetCardKey != null }
            .associate { entry ->
                entry.cardKey to JokerAssignment(
                    jokerKey = entry.cardKey,
                    targetCardKey = entry.jokerTargetCardKey,
                    targetSuit = entry.jokerTargetSuit
                        ?.let { runCatching { Suit.valueOf(it) }.getOrNull() },
                )
            }

        val banner = OriginBanner(
            gameId = data.gameId,
            roundNumber = round.roundNumber,
            playerName = profile.name,
            gameDisplayName = game.displayName,
            gameStartedAt = game.startedAt,
        )

        _uiState.update { state ->
            state.copy(
                slots = handSlots(cards),
                jokerAssignments = jokerAssignments,
                discardCards = discardCards,
                discardScanned = round.discardScanned,
                originBanner = banner,
                newSuits = game.newSuitsEnabled,
                playerCount = playerCount,
                isLoadingLaunchData = false,
            ).recomputeScore()
        }
    }

    private fun clearLoading() {
        _uiState.update { it.copy(isLoadingLaunchData = false) }
    }

    private suspend fun loadFromFavorite(favoriteId: String) {
        awaitExpansionSetting()
        val repo = favoriteRepo ?: return clearLoading()
        val favorite = repo.getById(favoriteId) ?: return clearLoading()
        _uiState.update {
            it.applySnapshot(favorite.toSnapshot()).copy(
                isLoadingLaunchData = false,
                favoriteId = favorite.id,
                favoriteNumber = favorite.number,
                handName = favorite.name,
            )
        }
    }

    /** Snapshot of the current hand, for the Multi-Hand left column or favorite serialization. */
    fun currentSnapshot(): HandSnapshot = _uiState.value.toSnapshot()

    /** Replaces the current hand with [snapshot] (Multi-Hand copy/swap). */
    fun applyHandSnapshot(snapshot: HandSnapshot) {
        _uiState.update { it.applySnapshot(snapshot) }
    }

    /**
     * Star toggle (spec 25.6): if the current hand is already a favorite it is removed; otherwise the
     * full hand is persisted (with the current [SandboxUiState.handName]) and the link kept so the
     * star stays filled. Emits the favorite number on save for the confirmation snackbar.
     */
    fun toggleFavorite() {
        val repo = favoriteRepo ?: return
        val state = _uiState.value
        val existingId = state.favoriteId
        if (existingId != null) {
            _uiState.update { it.copy(favoriteId = null, favoriteNumber = null) }
            viewModelScope.launch { repo.delete(existingId) }
            return
        }
        if (!state.canSaveFavorite) return
        val cards = state.toFavoriteCards()
        val name = state.handName
        viewModelScope.launch {
            val favorite = repo.save(cards, name)
            _uiState.update { it.copy(favoriteId = favorite.id, favoriteNumber = favorite.number) }
            _favoriteSaved.emit(favorite.number)
        }
    }

    /** Renames the current hand; persists to the linked favorite when one exists (spec 25.6). */
    fun renameHand(name: String?) {
        val clean = name?.takeIf { it.isNotBlank() }
        _uiState.update { it.copy(handName = clean) }
        val id = _uiState.value.favoriteId ?: return
        val repo = favoriteRepo ?: return
        viewModelScope.launch { repo.updateName(id, clean) }
    }

    fun loadFavorite(favorite: SandboxFavorite) {
        _uiState.update {
            it.applySnapshot(favorite.toSnapshot()).copy(
                favoriteId = favorite.id,
                favoriteNumber = favorite.number,
                handName = favorite.name,
            )
        }
    }

    private fun SandboxUiState.toSnapshot(): HandSnapshot = HandSnapshot(
        slotKeys = slots.map { (it as? CardSlot.Filled)?.card?.key },
        jokerAssignments = jokerAssignments,
        table = SandboxTable(
            newSuits = newSuits,
            playerCount = playerCount,
            cursedItems = cursedItems,
            discardCards = discardCards,
            discardScanned = discardScanned,
        ),
    )

    private fun SandboxUiState.toFavoriteCards(): List<FavoriteCard> =
        slots.mapIndexedNotNull { index, slot ->
            val card = (slot as? CardSlot.Filled)?.card ?: return@mapIndexedNotNull null
            val assignment = jokerAssignments[card.key]
            FavoriteCard(
                position = index,
                cardKey = card.key,
                jokerTargetCardKey = assignment?.targetCardKey,
                jokerTargetSuit = assignment?.targetSuit?.name,
            )
        }

    private fun SandboxFavorite.toSnapshot(): HandSnapshot {
        val slotKeys = handCards.sortedBy { it.position }.map { it.cardKey }
        val assignments = mutableMapOf<String, JokerAssignment>()
        handCards.forEach { fav ->
            if (fav.jokerTargetCardKey != null || fav.jokerTargetSuit != null) {
                assignments[fav.cardKey] = JokerAssignment(
                    jokerKey = fav.cardKey,
                    targetCardKey = fav.jokerTargetCardKey,
                    targetSuit = fav.jokerTargetSuit?.let { runCatching { Suit.valueOf(it) }.getOrNull() },
                )
            }
        }
        return HandSnapshot(slotKeys, assignments)
    }

    private fun SandboxUiState.applySnapshot(snapshot: HandSnapshot): SandboxUiState {
        // A hand holding expansion cards is played with the new suits, whatever the switch says.
        val table = snapshot.table
        val snapshotNewSuits = (table?.newSuits ?: expansionEnabled) || snapshot.slotKeys.any { it != null && JokerTargets.isExpansion(it) }
        return copy(
            newSuits = snapshotNewSuits,
            slots = handSlots(snapshot.slotKeys.mapNotNull { key -> key?.let { cardLookup.getByKey(it) } }),
            jokerAssignments = snapshot.jokerAssignments,
            originBanner = null,
            playerCount = table?.playerCount ?: playerCount,
            cursedItems = table?.cursedItems ?: cursedItems,
            discardCards = table?.discardCards ?: discardCards,
            discardScanned = table?.discardScanned ?: discardScanned,
        ).unlinkFavorite().pruneStaleSelections().recomputeScore()
    }

    /**
     * Drops the favorite link (spec 25.6): once the hand is edited it no longer matches the persisted
     * snapshot, so the star empties. The free-text [SandboxUiState.handName] is kept.
     */
    private fun SandboxUiState.unlinkFavorite(): SandboxUiState =
        if (favoriteId == null) this else copy(favoriteId = null, favoriteNumber = null)

    fun setCardInSlot(slotIndex: Int, card: CardDefinition) {
        _uiState.update { state ->
            if (slotIndex !in state.slots.indices) return@update state
            val newSlots = state.slots.toMutableList().also { it[slotIndex] = CardSlot.Filled(card) }
            state.copy(slots = newSlots.normalized()).unlinkFavorite().pruneStaleSelections().recomputeScore()
        }
    }

    /**
     * Replaces the whole hand with the cards recognised in a photo. It is a new hand, so everything
     * tied to the previous one (joker choices, used cursed items, name, favorite link, round origin)
     * goes. The discard pile stays: the players of a round share it, so their hands can be photographed
     * one after the other.
     * A card the photo missed is added in the empty slot at the end.
     *
     * A photo that shows only cursed [items] completes the hand on screen instead.
     */
    fun setCardsFromScan(cards: List<CardDefinition>, items: List<CursedItem> = emptyList()) {
        _uiState.update { state ->
            if (cards.isEmpty()) return@update state.copy(cursedItems = (state.cursedItems + items).distinct())
            SandboxUiState(
                slots = handSlots(cards),
                expansionEnabled = state.expansionEnabled,
                playerCount = state.playerCount,
                cursedItems = items,
            ).withDiscard(state.discardCards.inEdition(state.expansionEnabled))
                .pruneStaleSelections().recomputeScore()
        }
    }

    /**
     * Adds the cards recognised in a photo to the discard pile. It adds instead of replacing because a
     * full pile may take more than one photo.
     */
    fun addDiscardFromScan(cards: List<CardDefinition>) = editDiscard { it + cards }

    fun addDiscardCard(card: CardDefinition) = editDiscard { it + card }

    fun replaceDiscardCard(oldKey: String, card: CardDefinition) =
        editDiscard { pile -> pile.map { if (it.key == oldKey) card else it } }

    fun removeDiscardCard(key: String) = editDiscard { pile -> pile.filter { it.key != key } }

    fun clearDiscard() = editDiscard { emptyList() }

    private fun editDiscard(edit: (List<CardDefinition>) -> List<CardDefinition>) {
        _uiState.update { state ->
            state.withDiscard(edit(state.discardCards)).pruneStaleSelections().recomputeScore()
        }
    }

    /** An empty pile counts as unknown, so the Necromancer may then pull any eligible card again. */
    private fun SandboxUiState.withDiscard(cards: List<CardDefinition>): SandboxUiState {
        val distinct = cards.distinctBy { it.key }
        return copy(discardCards = distinct, discardScanned = distinct.isNotEmpty())
    }

    fun clearSlot(slotIndex: Int) {
        _uiState.update { state ->
            if (slotIndex !in state.slots.indices) return@update state
            val newSlots = state.slots.toMutableList().also { it[slotIndex] = CardSlot.Empty }
            state.copy(slots = newSlots.normalized()).unlinkFavorite().pruneStaleSelections().recomputeScore()
        }
    }

    fun setJokerAssignment(jokerKey: String, assignment: JokerAssignment?) {
        _uiState.update { state ->
            val newAssignments = state.jokerAssignments.toMutableMap()
            if (assignment == null) newAssignments.remove(jokerKey) else newAssignments[jokerKey] = assignment
            state.copy(jokerAssignments = newAssignments).unlinkFavorite().recomputeScore()
        }
    }

    fun setNecromancerPick(cardKey: String) {
        val necromancer = _uiState.value.necromancerCard ?: return
        setJokerAssignment(necromancer.key, JokerAssignment(necromancer.key, cardKey))
    }

    fun clearNecromancerPick() {
        val necromancer = _uiState.value.necromancerCard ?: return
        setJokerAssignment(necromancer.key, null)
    }

    /**
     * Follows the expansion switch in Options. The hand and the discard pile change with it: cards both
     * games have become the edition of the new mode, and cards that only the expansion has go when it is
     * switched off. Joker choices go too, as they may point to a card or suit the new mode lacks.
     * Only an actual change touches the hand.
     */
    fun setExpansionEnabled(enabled: Boolean) {
        _uiState.update { state ->
            if (state.expansionEnabled == enabled) return@update state
            val switched = state.copy(expansionEnabled = enabled)
            if (state.newSuits == enabled) return@update switched
            switched.copy(
                newSuits = enabled,
                slots = handSlots(state.filledCards.inEdition(enabled)),
                jokerAssignments = emptyMap(),
            ).withDiscard(state.discardCards.inEdition(enabled))
                .unlinkFavorite().pruneStaleSelections().recomputeScore()
        }
    }

    private fun List<CardDefinition>.inEdition(newSuits: Boolean): List<CardDefinition> =
        mapNotNull { cardLookup.editionFor(it, newSuits) }

    /** Closes the gap a removed card left and keeps the one empty slot at the end. */
    private fun List<CardSlot>.normalized(): List<CardSlot> =
        handSlots(filterIsInstance<CardSlot.Filled>().map { it.card })

    /** Marks a cursed item as used by the player, or takes it back. */
    fun toggleCursedItem(key: String) {
        _uiState.update { state ->
            val item = allCursedItems.firstOrNull { it.key == key } ?: return@update state
            state.copy(cursedItems = if (item in state.cursedItems) state.cursedItems - item else state.cursedItems + item)
        }
    }

    /** Phase 30: player count assumed for the Dschinn. */
    fun setPlayerCount(count: Int) {
        _uiState.update { it.copy(playerCount = count.coerceIn(2, 6)).recomputeScore() }
    }

    fun applyOptimal() {
        val current = _uiState.value
        // An unknown discard pile keeps the solver from pulling a card for the Necromancer: the pull is
        // made at the table, before the hand is entered, so only a pick made by hand counts.
        val seed = current.toScoringInput().copy(discardScanned = false)
        _uiState.update { it.copy(optimalRunning = true) }
        viewModelScope.launch {
            val best = withContext(Dispatchers.Default) { optimalSolver.findOptimal(seed) }
            _uiState.update {
                it.copy(
                    jokerAssignments = best.bestInput.jokerAssignments,
                    scoringResult = best.bestResult,
                    optimalRunning = false,
                ).unlinkFavorite()
            }
        }
    }

    fun reset() {
        _uiState.update {
            SandboxUiState(
                expansionEnabled = it.expansionEnabled,
                playerCount = it.playerCount,
            )
        }
    }

    private fun SandboxUiState.toScoringInput(): ScoringInput = ScoringInput(
        hand = filledCards,
        jokerAssignments = jokerAssignments,
        discardPile = discardCards,
        discardScanned = discardScanned,
        newSuits = newSuits,
        playerCount = playerCount,
    )

    private fun SandboxUiState.recomputeScore(): SandboxUiState {
        val input = toScoringInput()
        val result = if (input.hand.isEmpty()) null else engine.score(input)
        return copy(scoringResult = result)
    }

    /**
     * Drops joker/choice references that no longer match any card in the slots, and keeps the discard
     * pile consistent with the hand. Called whenever the hand or the discard pile changes.
     */
    private fun SandboxUiState.pruneStaleSelections(): SandboxUiState {
        val handKeys = filledCards.map { it.key }.toSet()
        // Every assignment (jokers, Island, Fountain, Necromancer) is keyed by its hand card and
        // prunes away once that card leaves the hand.
        val assignments = jokerAssignments.filterKeys { it in handKeys }
        // Each card exists once, so a card that is now in the hand no longer lies in the discard pile.
        val discard = discardCards.filter { it.key !in handKeys }
        val state = if (discard.size == discardCards.size) this else withDiscard(discard)
        // The Necromancer can only have pulled a card that lies in the pile, once the pile is known.
        val discardKeys = discard.map { it.key }.toSet()
        val necromancerKey = necromancerCard?.key
        return state.copy(
            jokerAssignments = assignments.filter { (key, assignment) ->
                key != necromancerKey || !state.discardScanned || assignment.targetCardKey in discardKeys
            },
        )
    }

    class Factory(
        private val launchData: SandboxLaunchData,
        private val cardLookup: CardLookup,
        private val engine: ScoringEngine,
        private val solver: OptimalSolver,
        private val handCardRepo: HandCardRepository? = null,
        private val roundRepo: RoundRepository? = null,
        private val gameRepo: GameRepository? = null,
        private val profileRepo: ProfileRepository? = null,
        private val favoriteRepo: SandboxFavoriteRepository? = null,
        private val cursedItemLookup: CursedItemLookup? = null,
        private val expansionSetting: Flow<Boolean>? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            return SandboxViewModel(
                launchData = launchData,
                cardLookup = cardLookup,
                engine = engine,
                optimalSolver = solver,
                handCardRepo = handCardRepo,
                roundRepo = roundRepo,
                gameRepo = gameRepo,
                profileRepo = profileRepo,
                favoriteRepo = favoriteRepo,
                allCursedItems = cursedItemLookup?.getAll().orEmpty(),
                expansionSetting = expansionSetting,
            ) as T
        }
    }
}

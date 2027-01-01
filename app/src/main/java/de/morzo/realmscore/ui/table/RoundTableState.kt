package de.morzo.realmscore.ui.table

import de.morzo.realmscore.domain.game.HandRules
import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.CursedItem
import de.morzo.realmscore.domain.model.JokerType
import de.morzo.realmscore.domain.model.TableSetup
import de.morzo.realmscore.domain.model.totalPoints
import de.morzo.realmscore.domain.scoring.JokerAssignment
import de.morzo.realmscore.domain.scoring.ScoringResult

/** A place at the table that holds cards. */
sealed interface Seat {
    data class Player(val index: Int) : Seat
    data object Discard : Seat
}

/** One player's side of the table. */
data class TablePlayer(
    val name: String? = null,
    val cards: List<CardDefinition> = emptyList(),
    val jokerAssignments: Map<String, JokerAssignment> = emptyMap(),
    /** The choices were optimised: what is still open has no useful target. */
    val jokersOptimised: Boolean = false,
    val cursedItems: List<CursedItem> = emptyList(),
    /** Null without cards. */
    val result: ScoringResult? = null,
) {
    /**
     * The cards that need a choice. Not the Necromancer: its card is taken at the table and so already
     * lies in the photographed hand.
     */
    val jokers: List<CardDefinition>
        get() = cards.filter { it.jokerType != null && it.jokerType != JokerType.NECROMANCER }

    val hasOpenJokers: Boolean
        get() = !jokersOptimised && jokers.any { it.key !in jokerAssignments }

    fun cursedPoints(playerCount: Int): Int = cursedItems.totalPoints(playerCount)

    /** Cards plus cursed items. */
    fun score(playerCount: Int): Int = (result?.totalScore ?: 0) + cursedPoints(playerCount)
}

/** A card that lies in more than one place, so at least one of them was read wrongly. */
data class DuplicateCard(val card: CardDefinition, val seats: List<Seat>)

/** One line of the scoreboard; [rank] is null for a player without cards. Tied players share a rank. */
data class Standing(val index: Int, val player: TablePlayer, val score: Int, val rank: Int?)

data class RoundTableUiState(
    /** Every possible seat. Only the first [playerCount] play; the others keep their name and cards. */
    val allPlayers: List<TablePlayer> = List(TableSetup.MAX_PLAYERS) { TablePlayer() },
    val playerCount: Int = TableSetup.DEFAULT_PLAYERS,
    /** The discard pile, shared by all players. */
    val discardCards: List<CardDefinition> = emptyList(),
    /** The expansion switch in Options. */
    val expansionEnabled: Boolean = true,
    /** The place on screen; null shows the scoreboard. */
    val selected: Seat? = null,
    /** The player whose joker choices are being optimised. */
    val optimisingPlayer: Int? = null,
) {
    val players: List<TablePlayer> get() = allPlayers.take(playerCount)

    /** Only cards of the expansion score the discard pile. */
    val showDiscard: Boolean get() = expansionEnabled || discardCards.isNotEmpty()

    val discardMax: Int get() = HandRules.discardMax(expansionEnabled, playerCount)

    val seats: List<Seat>
        get() = players.indices.map { Seat.Player(it) } + if (showDiscard) listOf(Seat.Discard) else emptyList()

    fun cardsAt(seat: Seat): List<CardDefinition> = when (seat) {
        is Seat.Player -> allPlayers[seat.index].cards
        Seat.Discard -> discardCards
    }

    /** What counts as discarded: a card in a hand, such as the one the Necromancer took, no longer does. */
    val scoredDiscard: List<CardDefinition>
        get() {
            val handKeys = players.flatMap { player -> player.cards.map { it.key } }.toSet()
            return discardCards.filter { it.key !in handKeys }
        }

    /** Every card exists once. */
    val duplicates: List<DuplicateCard>
        get() = seats.flatMap { seat -> cardsAt(seat).map { it to seat } }
            .groupBy({ it.first.key }, { it })
            .values
            .filter { it.size > 1 }
            .map { places -> DuplicateCard(places.first().first, places.map { it.second }) }

    val allHandsIn: Boolean get() = players.all { it.cards.isNotEmpty() }

    /** Players by points, those without cards last. */
    val standings: List<Standing>
        get() {
            val scored = players.mapIndexed { index, player -> Triple(index, player, player.score(playerCount)) }
            val (filled, empty) = scored.partition { it.second.cards.isNotEmpty() }
            return filled.sortedByDescending { it.third }.map { (index, player, score) ->
                Standing(index, player, score, rank = 1 + filled.count { it.third > score })
            } + empty.map { (index, player, score) -> Standing(index, player, score, rank = null) }
        }

    /**
     * The next place without cards after [from]: round the table, and the discard pile last. Null once
     * everything is filled. [from] itself is skipped.
     */
    fun nextEmptySeat(from: Seat? = selected): Seat? {
        val start = (from as? Seat.Player)?.index ?: -1
        val order = (start + 1 until playerCount) + (0 until start.coerceAtLeast(0))
        return order.firstOrNull { players[it].cards.isEmpty() }?.let { Seat.Player(it) }
            ?: Seat.Discard.takeIf { from != Seat.Discard && showDiscard && discardCards.isEmpty() }
    }

    val hasCards: Boolean
        get() = discardCards.isNotEmpty() || allPlayers.any { it.cards.isNotEmpty() || it.cursedItems.isNotEmpty() }
}

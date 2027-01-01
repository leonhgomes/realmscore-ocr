package de.morzo.realmscore.ui.table

import de.morzo.realmscore.data.cards.CardLookup
import de.morzo.realmscore.domain.model.CursedItem
import de.morzo.realmscore.domain.scoring.JokerAssignment
import de.morzo.realmscore.domain.scoring.TestFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Scoring every player of one game at once ([RoundTableViewModel]). */
class RoundTableTest {

    private val lookup = CardLookup { path: String ->
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()
    }

    private val portal = CursedItem("cursed_portal", "Portal", "Portal", points = -20)
    private val spyglass = CursedItem("cursed_spyglass", "Fernglas", "Spyglass", points = -1, pointsTwoPlayer = -10)

    private val vm = RoundTableViewModel(
        cardLookup = lookup,
        engine = TestFixture.engine,
        optimalSolver = TestFixture.solver,
        allCursedItems = listOf(portal, spyglass),
    )

    private val state get() = vm.uiState.value

    private fun cards(vararg keys: String) = keys.map { lookup.getByKey(it)!! }
    private fun p(index: Int) = Seat.Player(index)
    private fun score(index: Int) = state.players[index].score(state.playerCount)

    @Test
    fun `the photos go round the table and end with the discard pile`() {
        assertEquals(p(0), state.nextEmptySeat())
        vm.setCardsFromScan(p(1), cards("king"))
        assertEquals(p(2), state.nextEmptySeat(p(1)))
        vm.setCardsFromScan(p(2), cards("queen"))
        vm.setCardsFromScan(p(3), cards("princess"))
        assertEquals("back to the player left out", p(0), state.nextEmptySeat(p(3)))
        vm.setCardsFromScan(p(0), cards("dragon"))
        assertEquals(Seat.Discard, state.nextEmptySeat(p(0)))
        vm.setCardsFromScan(Seat.Discard, cards("forest"))
        assertNull(state.nextEmptySeat(Seat.Discard))
        assertNull("a hand photographed again leads back to the scoreboard", state.nextEmptySeat(p(2)))
    }

    @Test
    fun `without the expansion no discard photo is asked for`() {
        vm.setExpansionEnabled(false)
        vm.setPlayerCount(2)
        vm.setCardsFromScan(p(0), cards("king"))
        vm.setCardsFromScan(p(1), cards("queen"))
        assertNull(state.nextEmptySeat(p(1)))
        assertEquals(listOf(p(0), p(1)), state.seats)
    }

    @Test
    fun `the scoreboard is sorted and tied players share a rank`() {
        vm.setCardsFromScan(p(0), cards("forest"))
        vm.setCardsFromScan(p(1), cards("dragon", "king"))
        vm.setCardsFromScan(p(3), cards("forest"))
        vm.toggleCursedItem(1, portal.key)
        assertEquals(score(0), score(3))
        assertTrue("dragon and king without a Wizard, minus the Portal", score(1) < score(0))
        assertEquals(listOf(0, 3, 1, 2), state.standings.map { it.index })
        assertEquals(listOf(1, 1, 3, null), state.standings.map { it.rank })
        assertFalse(state.allHandsIn)
        vm.setPlayerCount(2)
        assertTrue(state.allHandsIn)
    }

    @Test
    fun `the discard pile counts for every player`() {
        vm.setCardsFromScan(p(0), cards("expansion_death_knight"))
        vm.setCardsFromScan(p(1), cards("king"))
        val before = score(0)
        vm.setCardsFromScan(Seat.Discard, cards("expansion_rangers", "dwarvish_infantry", "forest"))
        assertEquals(before + 14, score(0))

        // The Necromancer's card is in the hand photo and no longer counts as discarded.
        vm.setCard(p(1), null, cards("dwarvish_infantry").single())
        assertEquals(before + 7, score(0))
        assertEquals(listOf(p(1), Seat.Discard), state.duplicates.single().seats)
    }

    @Test
    fun `a card in two hands is reported until corrected`() {
        vm.setCardsFromScan(p(0), cards("king", "forest"))
        vm.setCardsFromScan(p(2), cards("queen", "forest"))
        val duplicate = state.duplicates.single()
        assertEquals("forest", duplicate.card.key)
        assertEquals(listOf(p(0), p(2)), duplicate.seats)

        vm.setCard(p(2), "forest", cards("dragon").single())
        assertTrue(state.duplicates.isEmpty())
        assertEquals(cards("queen", "dragon"), state.players[2].cards)
    }

    @Test
    fun `the player count feeds the Genie and the Spyglass`() {
        vm.setCardsFromScan(p(0), cards("expansion_genie"))
        vm.toggleCursedItem(0, spyglass.key)
        val four = score(0)
        vm.setPlayerCount(2)
        assertEquals("two opponents less, and the Spyglass costs 9 more", four - 20 - 9, score(0))
    }

    @Test
    fun `a cursed item belongs to one player and survives a photo without items`() {
        vm.setCardsFromScan(p(0), cards("king"))
        vm.toggleCursedItem(0, portal.key)
        vm.toggleCursedItem(1, portal.key)
        assertTrue(state.players[1].cursedItems.isEmpty())
        vm.setCardsFromScan(p(0), cards("queen"))
        assertEquals(listOf(portal), state.players[0].cursedItems)
        vm.toggleCursedItem(0, portal.key)
        vm.toggleCursedItem(1, portal.key)
        assertEquals(listOf(portal), state.players[1].cursedItems)
    }

    @Test
    fun `the items in a hand photo count for that player`() {
        vm.setCardsFromScan(p(0), cards("king"), listOf(portal))
        assertEquals(state.players[0].result!!.totalScore - 20, score(0))
        vm.setCardsFromScan(p(0), cards("king"), listOf(spyglass))
        assertEquals("a new photo replaces them", listOf(spyglass), state.players[0].cursedItems)
        vm.setCardsFromScan(p(0), emptyList(), listOf(portal))
        assertEquals("a photo of items only adds them", listOf(spyglass, portal), state.players[0].cursedItems)
        assertEquals(cards("king"), state.players[0].cards)
    }

    @Test
    fun `a photographed item leaves the player who had it`() {
        vm.toggleCursedItem(0, portal.key)
        assertEquals(listOf(portal to 0), vm.setCardsFromScan(p(1), cards("king"), listOf(portal, spyglass)))
        assertTrue(state.players[0].cursedItems.isEmpty())
        assertEquals(listOf(portal, spyglass), state.players[1].cursedItems)
        assertTrue(vm.setCardsFromScan(p(1), cards("king"), listOf(portal)).isEmpty())
    }

    @Test
    fun `items in a discard photo are ignored`() {
        vm.setCardsFromScan(Seat.Discard, cards("king"), listOf(portal))
        assertTrue(state.players.all { it.cursedItems.isEmpty() })
    }

    @Test
    fun `open joker choices are known and go with the joker`() {
        vm.setCardsFromScan(p(0), cards("book_of_changes", "king"))
        assertTrue(state.players[0].hasOpenJokers)
        vm.setJokerAssignment(0, "book_of_changes", JokerAssignment("book_of_changes", "king"))
        assertFalse(state.players[0].hasOpenJokers)
        vm.removeCard(p(0), "book_of_changes")
        assertTrue(state.players[0].jokerAssignments.isEmpty())
    }

    @Test
    fun `a new game clears everything but names and player count and can be undone`() {
        vm.setPlayerCount(3)
        vm.renamePlayer(0, " Ana ")
        vm.setCardsFromScan(p(0), cards("king"))
        vm.toggleCursedItem(0, portal.key)
        vm.setCardsFromScan(Seat.Discard, cards("forest"))
        vm.select(Seat.Discard)
        val before = state

        vm.newGame()
        assertFalse(state.hasCards)
        assertNull(state.selected)
        assertEquals("Ana", state.players[0].name)
        assertEquals(3, state.playerCount)

        vm.undoNewGame()
        assertEquals(before, state)
    }

    @Test
    fun `a seat taken away keeps its cards but no longer counts`() {
        vm.setCardsFromScan(p(0), cards("king"))
        vm.setCardsFromScan(p(3), cards("king"))
        vm.setPlayerCount(3)
        assertTrue(state.duplicates.isEmpty())
        vm.setPlayerCount(4)
        assertEquals(cards("king"), state.players[3].cards)
    }

    @Test
    fun `the switch in Options exchanges the editions in every hand`() {
        vm.setCardsFromScan(p(0), cards("expansion_world_tree", "expansion_judge"))
        vm.setCardsFromScan(Seat.Discard, cards("expansion_rangers"))
        vm.setExpansionEnabled(false)
        assertEquals(cards("world_tree"), state.players[0].cards)
        assertEquals(cards("rangers"), state.discardCards)
    }
}

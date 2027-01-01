package de.morzo.realmscore.ui.sandbox

import de.morzo.realmscore.data.cards.CardLookup
import de.morzo.realmscore.domain.model.CursedItem
import de.morzo.realmscore.domain.model.Suit
import de.morzo.realmscore.domain.scoring.JokerAssignment
import de.morzo.realmscore.domain.scoring.TestFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Cursed items and the discard pile in the Sandbox. */
class SandboxExtrasTest {

    private val lookup = CardLookup { path: String ->
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()
    }

    private val portal = CursedItem("cursed_portal", "Portal", "Portal", points = -20)
    private val spyglass = CursedItem("cursed_spyglass", "Fernglas", "Spyglass", points = -1, pointsTwoPlayer = -10)

    private fun viewModel(launchData: SandboxLaunchData = SandboxLaunchData.Empty) =
        expansionViewModel(launchData).apply { setExpansionEnabled(false) }

    /** As the app starts: the expansion switch in Options is on. */
    private fun expansionViewModel(launchData: SandboxLaunchData = SandboxLaunchData.Empty) = SandboxViewModel(
        launchData = launchData,
        cardLookup = lookup,
        engine = TestFixture.engine,
        optimalSolver = TestFixture.solver,
        handCardRepo = null,
        roundRepo = null,
        gameRepo = null,
        profileRepo = null,
        favoriteRepo = null,
        allCursedItems = listOf(portal, spyglass),
    )

    private fun cards(vararg keys: String) = keys.map { lookup.getByKey(it)!! }

    private val baseHand = cards(
        "dragon", "necromancer", "bell_tower", "forest", "rangers", "unicorn", "great_flood",
    )

    private val SandboxViewModel.state get() = uiState.value
    private fun SandboxViewModel.discardKeys() = state.discardCards.map { it.key }
    private val SandboxViewModel.necromancerPick get() = state.jokerAssignments["necromancer"]?.targetCardKey

    @Test
    fun `used cursed items add to the total and can be taken back`() {
        val vm = viewModel()
        vm.setCardsFromScan(baseHand)
        val cardPoints = vm.state.score

        vm.toggleCursedItem(portal.key)
        vm.toggleCursedItem(spyglass.key)
        assertEquals(cardPoints - 21, vm.state.score)

        vm.setPlayerCount(2)
        assertEquals("the Spyglass costs 10 with two players", cardPoints - 30, vm.state.score)

        vm.toggleCursedItem(portal.key)
        assertEquals(cardPoints - 10, vm.state.score)

        vm.toggleCursedItem(spyglass.key)
        assertEquals(cardPoints, vm.state.score)
        assertTrue(vm.state.cursedItems.isEmpty())
        assertEquals(baseHand, vm.state.filledCards)
    }

    @Test
    fun `the discard pile scores the Undead`() {
        val vm = viewModel()
        vm.setExpansionEnabled(true)
        vm.setCardsFromScan(cards("expansion_death_knight"))
        val before = vm.state.score

        // Two armies and a weapon count 7 each, the forest does not.
        vm.addDiscardFromScan(cards("rangers", "dwarvish_infantry", "warship", "forest"))
        assertEquals(before + 21, vm.state.score)
    }

    @Test
    fun `a second discard photo adds the missing cards only`() {
        val vm = viewModel()
        vm.addDiscardFromScan(cards("king", "queen"))
        vm.addDiscardFromScan(cards("queen", "warship"))
        assertEquals(listOf("king", "queen", "warship"), vm.discardKeys())

        vm.replaceDiscardCard("queen", cards("princess").single())
        vm.removeDiscardCard("king")
        assertEquals(listOf("princess", "warship"), vm.discardKeys())

        vm.clearDiscard()
        assertTrue(vm.discardKeys().isEmpty())
        assertFalse(vm.state.discardScanned)
    }

    @Test
    fun `a card taken into the hand leaves the discard pile`() {
        val vm = viewModel()
        vm.addDiscardFromScan(cards("king", "dragon"))
        vm.setCardsFromScan(baseHand)
        assertEquals(listOf("king"), vm.discardKeys())
        vm.setCardInSlot(0, cards("king").single())
        assertTrue(vm.discardKeys().isEmpty())
    }

    @Test
    fun `the Necromancer keeps only a pick that lies in the discard pile`() {
        val vm = viewModel()
        vm.setCardsFromScan(baseHand)
        vm.setNecromancerPick("king")
        vm.addDiscardCard(cards("king").single())
        assertEquals("king", vm.necromancerPick)

        vm.addDiscardCard(cards("queen").single())
        vm.removeDiscardCard("king")
        assertNull(vm.necromancerPick)
    }

    @Test
    fun `the next hand photo keeps the shared discard pile but not the used items`() {
        val vm = viewModel()
        vm.setCardsFromScan(baseHand)
        vm.toggleCursedItem(portal.key)
        vm.addDiscardFromScan(cards("king"))

        vm.setCardsFromScan(cards("queen", "forest"))
        assertEquals(listOf("king"), vm.discardKeys())
        assertTrue(vm.state.cursedItems.isEmpty())

        vm.reset()
        assertTrue(vm.discardKeys().isEmpty())
    }

    @Test
    fun `leaving the new suits removes their cards from the discard pile`() {
        val vm = viewModel()
        vm.setExpansionEnabled(true)
        vm.addDiscardFromScan(cards("expansion_ghoul", "king"))
        vm.setExpansionEnabled(false)
        assertEquals(listOf("king"), vm.discardKeys())
    }

    @Test
    fun `the compare view starts from the same score and the same table`() {
        val vm = viewModel()
        vm.setExpansionEnabled(true)
        vm.setPlayerCount(3)
        vm.setCardsFromScan(cards("expansion_death_knight", "forest"))
        vm.toggleCursedItem(portal.key)
        vm.addDiscardFromScan(cards("rangers"))

        val left = expansionViewModel(SandboxLaunchData.Prefilled(vm.currentSnapshot()))
        assertEquals(vm.state.score, left.state.score)

        val right = expansionViewModel(SandboxLaunchData.Prefilled(vm.currentSnapshot().withoutHand()))
        assertTrue(right.state.filledCards.isEmpty())
        assertEquals(0, right.state.score)
        assertEquals(3, right.state.playerCount)
        assertEquals(listOf("rangers"), right.discardKeys())
    }

    @Test
    fun `a Necromancer that already pulled is offered no second card`() {
        val vm = viewModel()
        vm.addDiscardFromScan(cards("queen", "princess"))
        val photo = baseHand + cards("king")
        vm.setCardsFromScan(photo)

        assertEquals(photo, vm.state.filledCards)
        assertNull(vm.state.pullingNecromancer)
        assertEquals(TestFixture.score(*photo.map { it.key }.toTypedArray()).totalScore, vm.state.score)
    }

    @Test
    fun `a card pulled in the app no longer counts in the discard pile`() {
        val vm = viewModel()
        vm.setExpansionEnabled(true)
        vm.setCardsFromScan(cards("expansion_necromancer", "expansion_death_knight"))
        vm.addDiscardFromScan(cards("rangers", "elven_archers", "knights"))
        fun knightBonus() = vm.state.scoringResult!!.perCard
            .first { it.cardKey == "expansion_death_knight" }.effects
            .first { it.descriptionKey == "effect_death_knight" }.pointsDelta
        assertEquals(21, knightBonus())
        vm.setNecromancerPick("knights")
        assertEquals(14, knightBonus())
    }

    @Test
    fun `the expansion is on by default and survives photos and resets`() {
        val vm = expansionViewModel()
        assertTrue(vm.state.newSuits)
        vm.setCardsFromScan(cards("expansion_world_tree"))
        assertTrue(vm.state.newSuits)
        vm.reset()
        assertTrue(vm.state.newSuits)
    }

    @Test
    fun `the switch in Options exchanges the editions of the cards both games have`() {
        val vm = expansionViewModel()
        vm.setCardsFromScan(cards("expansion_world_tree", "expansion_bell_tower", "king", "expansion_judge"))
        vm.addDiscardFromScan(cards("expansion_rangers", "expansion_ghoul"))

        vm.setExpansionEnabled(false)
        assertEquals(cards("world_tree", "bell_tower", "king"), vm.state.filledCards)
        assertEquals(listOf("rangers"), vm.discardKeys())

        vm.setExpansionEnabled(true)
        assertEquals(cards("expansion_world_tree", "expansion_bell_tower", "king"), vm.state.filledCards)
        assertEquals(listOf("expansion_rangers"), vm.discardKeys())
    }

    @Test
    fun `switching the expansion off forgets a joker choice only it allows`() {
        val vm = expansionViewModel()
        vm.setCardsFromScan(cards("book_of_changes", "king"))
        vm.setJokerAssignment("book_of_changes", JokerAssignment("book_of_changes", "king", Suit.UNDEAD))
        vm.setExpansionEnabled(false)
        assertTrue(vm.state.jokerAssignments.isEmpty())
    }

    @Test
    fun `a saved hand with expansion cards keeps them until the next hand`() {
        val vm = viewModel()
        vm.applyHandSnapshot(HandSnapshot(listOf("expansion_judge", "king"), emptyMap()))
        assertTrue(vm.state.newSuits)
        assertEquals(cards("expansion_judge", "king"), vm.state.filledCards)

        vm.setExpansionEnabled(false)
        assertEquals("unchanged switch", cards("expansion_judge", "king"), vm.state.filledCards)

        vm.addDiscardFromScan(cards("expansion_rangers"))
        vm.setCardsFromScan(cards("king"))
        assertFalse(vm.state.newSuits)
        assertEquals(listOf("rangers"), vm.discardKeys())
    }
}

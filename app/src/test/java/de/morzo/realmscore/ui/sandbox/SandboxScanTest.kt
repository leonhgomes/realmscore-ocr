package de.morzo.realmscore.ui.sandbox

import de.morzo.realmscore.data.cards.CardLookup
import de.morzo.realmscore.domain.scoring.JokerAssignment
import de.morzo.realmscore.domain.scoring.TestFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Filling the Sandbox hand from a photo ([SandboxViewModel.setCardsFromScan]). */
class SandboxScanTest {

    private val lookup = CardLookup { path: String ->
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()
    }

    private fun viewModel() = SandboxViewModel(
        launchData = SandboxLaunchData.Empty,
        cardLookup = lookup,
        engine = TestFixture.engine,
        optimalSolver = TestFixture.solver,
        handCardRepo = null,
        roundRepo = null,
        gameRepo = null,
        profileRepo = null,
        favoriteRepo = null,
    ).apply { setExpansionEnabled(false) }

    private val baseHand = TestFixture.hand(
        "dragon", "necromancer", "bell_tower", "forest", "rangers", "unicorn", "great_flood",
    )

    private fun SandboxViewModel.keys() = uiState.value.filledCards.map { it.key }

    @Test
    fun `a full photo fills the hand and scores it`() {
        val vm = viewModel()
        vm.setCardsFromScan(baseHand)
        val state = vm.uiState.value
        assertEquals(baseHand.map { it.key }, vm.keys())
        assertEquals(TestFixture.score(*baseHand.map { it.key }.toTypedArray()).totalScore, state.score)
    }

    @Test
    fun `cards the photo missed stay open and can be added and corrected`() {
        val vm = viewModel()
        vm.setCardsFromScan(baseHand.take(5))
        assertEquals("the cards and one slot to add another", 6, vm.uiState.value.slots.size)

        vm.setCardInSlot(5, TestFixture.card("unicorn"))
        vm.setCardInSlot(0, TestFixture.card("great_flood"))
        assertEquals(
            listOf("great_flood", "necromancer", "bell_tower", "forest", "rangers", "unicorn"),
            vm.keys(),
        )
    }

    @Test
    fun `a hand may have any size`() {
        val vm = viewModel()
        vm.setExpansionEnabled(true)
        vm.setPlayerCount(3)
        val cards = TestFixture.newSuitsCards.take(12)
        vm.setCardsFromScan(cards)
        val state = vm.uiState.value
        assertEquals(cards.map { it.key }, vm.keys())
        assertTrue(state.newSuits)
        assertEquals(3, state.playerCount)
        assertTrue(state.canSaveFavorite)

        vm.clearSlot(3)
        assertEquals(cards.map { it.key } - cards[3].key, vm.keys())
        assertEquals("one empty slot, at the end", 12, vm.uiState.value.slots.size)
        assertEquals(CardSlot.Empty, vm.uiState.value.slots.last())

        vm.setCardInSlot(11, cards[3])
        assertEquals(12, vm.keys().size)
        assertEquals(13, vm.uiState.value.slots.size)
    }

    @Test
    fun `a new photo replaces the previous hand with its name and choices`() {
        val vm = viewModel()
        vm.setCardsFromScan(baseHand)
        vm.renameHand("Rodada 1")
        vm.setJokerAssignment("necromancer", JokerAssignment("necromancer", "king"))

        vm.setCardsFromScan(baseHand.take(3))
        assertEquals(3, vm.uiState.value.filledCards.size)
        assertNull(vm.uiState.value.handName)
        assertTrue(vm.uiState.value.jokerAssignments.isEmpty())
    }
}

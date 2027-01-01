package de.morzo.realmscore.domain.scoring

import de.morzo.realmscore.domain.model.Suit
import de.morzo.realmscore.domain.scoring.solver.OptimalSolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Jester (Bobo da Corte) and Phoenix (Fênix). */
class PromoScoringTest {

    private fun points(result: ScoringResult, key: String): Int =
        result.perCard.first { it.cardKey == key }.contributedScore

    private fun scoreWith(hand: List<String>, vararg jokers: JokerAssignment): ScoringResult =
        TestFixture.engine.score(
            ScoringInput(TestFixture.hand(*hand.toTypedArray()), jokers.associateBy { it.jokerKey }),
        )

    // ── Jester ──────────────────────────────────────────────────────────────

    @Test fun `jester +3 per other odd card`() {
        // odd others: forge(9), unicorn(9); even: hydra(12)
        assertEquals(3 + 6, points(TestFixture.score("jester", "forge", "unicorn", "hydra"), "jester"))
    }

    @Test fun `jester +50 instead of +3 when every card is odd`() {
        assertEquals(3 + 50, points(TestFixture.score("jester", "forge", "unicorn", "mountain"), "jester"))
    }

    @Test fun `an unassigned joker has strength 0 and breaks the +50`() {
        assertEquals(3 + 3, points(TestFixture.score("jester", "forge", "mirage"), "jester"))
    }

    @Test fun `jester ignores blanked cards`() {
        // The basilisk (35) blanks the warhorse (6), the only even card.
        assertEquals(3 + 50, points(TestFixture.score("jester", "basilisk", "warhorse"), "jester"))
        // The warship (23) blanks itself without a Flood: no +3 for it.
        assertEquals(3 + 3, points(TestFixture.score("jester", "forge", "hydra", "warship"), "jester"))
    }

    @Test fun `jester counts the card pulled by the necromancer`() {
        val r = scoreWith(listOf("jester", "necromancer"), JokerAssignment("necromancer", "knights"))
        assertEquals(3 + 3, points(r, "jester"))
    }

    // ── Phoenix ─────────────────────────────────────────────────────────────

    @Test fun `phoenix counts as beast, flame and weather`() {
        val r = TestFixture.score("phoenix", "air_elemental", "fire_elemental", "beastmaster")
        assertEquals(14, points(r, "phoenix"))
        assertEquals(4 + 15, points(r, "air_elemental"))
        assertEquals(4 + 15, points(r, "fire_elemental"))
        assertEquals(9 + 9, points(r, "beastmaster"))
    }

    @Test fun `phoenix counts once per suit a card lists`() {
        // Enchantress: Weather and Flame. Blizzard: Beast and Flame.
        assertEquals(5 + 10, points(TestFixture.score("phoenix", "enchantress"), "enchantress"))
        assertEquals(30 - 10, points(TestFixture.score("phoenix", "blizzard"), "blizzard"))
    }

    @Test fun `dark queen counts a discarded phoenix as flame and weather`() {
        val r = TestFixture.engine.score(
            ScoringInput(TestFixture.hand("expansion_dark_queen"), discardPile = TestFixture.hand("phoenix")),
        )
        assertEquals(10 + 10, r.totalScore)
    }

    @Test fun `any flood blanks the phoenix, which keeps its suits`() {
        val r = TestFixture.score("phoenix", "water_elemental", "air_elemental", "smoke", "elven_archers")
        assertTrue("phoenix" in r.blankedKeys)
        assertEquals(0, points(r, "phoenix"))
        // Still a Weather (with smoke: 2) and still the Flame the smoke needs.
        assertEquals(4 + 30, points(r, "air_elemental"))
        assertFalse("smoke" in r.blankedKeys)
        assertEquals(10, points(r, "elven_archers"))
    }

    @Test fun `blanked phoenix has strength 0`() {
        // Even, so no +50 for the jester although every other card is odd.
        val r = TestFixture.score("jester", "phoenix", "fountain_of_life")
        assertEquals(3 + 3, points(r, "jester"))
        val f = scoreWith(listOf("phoenix", "fountain_of_life"), JokerAssignment("fountain_of_life", "phoenix"))
        assertEquals(1, f.totalScore)
    }

    @Test fun `rainstorm blanks the phoenix as a flame, wildfire spares it`() {
        assertTrue("phoenix" in TestFixture.score("phoenix", "rainstorm").blankedKeys)
        assertTrue("phoenix" in TestFixture.score("phoenix", "basilisk").blankedKeys)
        assertFalse("phoenix" in TestFixture.score("phoenix", "wildfire").blankedKeys)
    }

    @Test fun `a blanked flood does not blank the phoenix`() {
        val r = TestFixture.score("phoenix", "water_elemental", "blizzard")
        assertEquals(setOf("water_elemental"), r.blankedKeys)
    }

    @Test fun `clearing beast, weather or flame penalties saves the phoenix from floods`() {
        for (clearer in listOf("beastmaster", "cavern", "protection_rune")) {
            assertFalse(clearer, "phoenix" in TestFixture.score("phoenix", "water_elemental", clearer).blankedKeys)
        }
        val island = scoreWith(listOf("phoenix", "island"), JokerAssignment("island", "phoenix"))
        assertFalse("phoenix" in island.blankedKeys)
    }

    @Test fun `collector counts the phoenix in each of its suits`() {
        // Weather: phoenix, rainstorm, blizzard, smoke → 4 → +40
        val r = TestFixture.score("phoenix", "collector", "rainstorm", "blizzard", "smoke")
        assertEquals(7 + 40, points(r, "collector"))
        // smoke 27, rainstorm 8, blizzard 30 - 10, phoenix blanked
        assertEquals(47 + 27 + 8 + 20, r.totalScore)
    }

    @Test fun `world tree needs all three phoenix suits to be free, unless it is blanked`() {
        assertEquals(2 + 50, points(TestFixture.score("world_tree", "phoenix", "forest"), "world_tree"))
        assertEquals(2, points(TestFixture.score("world_tree", "phoenix", "lightning"), "world_tree"))
        assertEquals(2 + 50, points(TestFixture.score("world_tree", "phoenix", "rainstorm"), "world_tree"))
    }

    @Test fun `demon blanks the phoenix only when it is alone in all three suits`() {
        assertEquals(setOf("phoenix", "king"), TestFixture.score("expansion_demon", "phoenix", "king").blankedKeys)
        // One other Beast, Flame or Weather saves the phoenix, and the phoenix saves that card.
        for (other in listOf("unicorn", "candle", "air_elemental")) {
            val r = TestFixture.score("expansion_demon", "phoenix", other, "king")
            assertEquals(other, setOf("king"), r.blankedKeys)
        }
    }

    @Test fun `book of changes replaces the beast, flame and weather stay`() {
        val r = scoreWith(
            listOf("book_of_changes", "phoenix", "fire_elemental", "king"),
            JokerAssignment("book_of_changes", "phoenix", Suit.ARMY),
        )
        assertEquals(8 + 5, points(r, "king"))
        assertEquals(4 + 15, points(r, "fire_elemental"))
    }

    @Test fun `doppelganger copies the penalty but not the extra suits`() {
        val copy = JokerAssignment("doppelganger", "phoenix")
        val r = scoreWith(listOf("doppelganger", "phoenix", "fire_elemental"), copy)
        assertEquals(4 + 15, points(r, "fire_elemental"))
        val flood = scoreWith(listOf("doppelganger", "phoenix", "swamp"), copy)
        assertEquals(setOf("doppelganger", "phoenix"), flood.blankedKeys)
    }

    @Test fun `solver offers the phoenix to the fountain and the island`() {
        val solver = OptimalSolver(TestFixture.engine, TestFixture.jokerResolver, TestFixture.allCards + TestFixture.promoCards)
        // Beastmaster keeps the phoenix alive: fountain 1 + 14, phoenix 14, beastmaster 9 + 9.
        val fountain = solver.findOptimal(ScoringInput(TestFixture.hand("fountain_of_life", "phoenix", "beastmaster")))
        assertEquals(47, fountain.bestResult.totalScore)
        val island = solver.findOptimal(ScoringInput(TestFixture.hand("island", "phoenix")))
        assertEquals(28, island.bestResult.totalScore)
    }
}

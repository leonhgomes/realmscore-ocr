package de.morzo.realmscore.data.ocr

import de.morzo.realmscore.domain.model.CardDefinition
import de.morzo.realmscore.domain.model.Suit
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveCardTrackerTest {

    private val tracker = LiveCardTracker(window = 4, confirmHits = 2)

    private fun live(key: String, x: Float = 0.5f) = LiveCard(
        CardDefinition(key = key, nameDe = key, suit = Suit.LAND, baseStrength = 1, ruleTextDe = "", isJoker = false, jokerType = null),
        x,
        0.5f,
    )

    private fun add(vararg keys: String) = tracker.add(keys.map { live(it) }).map { it.card.key }

    @Test
    fun `a card read in a single frame is never shown`() {
        assertEquals(emptyList<String>(), add("king", "forest"))
        assertEquals(listOf("king"), add("king"))
        repeat(5) { assertEquals(listOf("king"), add("king")) }
    }

    @Test
    fun `a confirmed card survives missed frames and goes when it is gone`() {
        add("king"); add("king")
        repeat(3) { assertEquals(listOf("king"), add()) }
        assertEquals(emptyList<String>(), add())
    }

    @Test
    fun `cards keep their order and take the latest position`() {
        add("king", "queen"); add("king", "queen")
        val cards = tracker.add(listOf(live("queen", 0.1f), live("king", 0.9f)))
        assertEquals(listOf("king" to 0.9f, "queen" to 0.1f), cards.map { it.card.key to it.centerX })
    }
}

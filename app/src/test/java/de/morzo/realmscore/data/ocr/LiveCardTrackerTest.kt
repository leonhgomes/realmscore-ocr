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
    fun `one title read in two ways counts once`() {
        val tracker = LiveCardTracker()
        fun read(key: String, y: Float) = tracker.add(listOf(LiveCard(live(key).card, 0.79f, y))).map { it.card.key }
        repeat(3) { read("dark_queen", 0.67f); read("queen", 0.71f) }
        assertEquals(listOf("dark_queen"), read("dark_queen", 0.67f))
    }

    @Test
    fun `cards apart or in one frame together stay two cards`() {
        add("queen", "dark_queen")
        assertEquals(listOf("queen", "dark_queen"), add("queen", "dark_queen"))
        val apart = LiveCardTracker(window = 4, confirmHits = 2)
        repeat(2) { apart.add(listOf(live("queen", 0.2f))); apart.add(listOf(live("dark_queen", 0.8f))) }
        assertEquals(2, apart.add(emptyList()).size)
    }

    @Test
    fun `cards keep their order and take the latest position`() {
        add("king", "queen"); add("king", "queen")
        val cards = tracker.add(listOf(live("queen", 0.1f), live("king", 0.9f)))
        assertEquals(listOf("king" to 0.9f, "queen" to 0.1f), cards.map { it.card.key to it.centerX })
    }
}

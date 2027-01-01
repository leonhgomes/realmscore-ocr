package de.morzo.realmscore.data.ocr

import kotlin.math.hypot

/**
 * Steadies the cards read from a running camera: a single frame may misread a title or miss a card, so
 * a card counts only once it was read in [confirmHits] of the last [window] frames, and stays until
 * none of them shows it. Without that gap between coming and going the list would flicker.
 *
 * One title read in two ways ("Dark Queen", then just "Queen") must not count as two cards. Such cards
 * sit in the same place but never in the same frame; only the one read more often is returned.
 */
class LiveCardTracker(
    private val window: Int = 6,
    private val confirmHits: Int = 3,
) {
    private val frames = ArrayDeque<Map<String, LiveCard>>()
    private val confirmed = LinkedHashSet<String>()

    /** Adds the cards of one frame and returns the confirmed ones, each at its latest position, oldest first. */
    fun add(frame: List<LiveCard>): List<LiveCard> {
        frames.addLast(frame.associateBy { it.card.key })
        if (frames.size > window) frames.removeFirst()

        confirmed.retainAll { key -> frames.any { key in it } }
        frame.forEach { seen ->
            if (hits(seen.card.key) >= confirmHits) confirmed += seen.card.key
        }
        val cards = confirmed.map { key -> frames.last { key in it }.getValue(key) }
        return cards.filter { card -> cards.none { it !== card && it.replaces(card) } }
    }

    private fun LiveCard.replaces(other: LiveCard): Boolean {
        val near = hypot(centerX - other.centerX, centerY - other.centerY) < SAME_TITLE_DISTANCE
        if (!near || frames.any { card.key in it && other.card.key in it }) return false
        val hits = hits(card.key)
        val otherHits = hits(other.card.key)
        return hits > otherHits || hits == otherHits && confirmed.indexOf(card.key) < confirmed.indexOf(other.card.key)
    }

    private fun hits(key: String): Int = frames.count { key in it }

    private companion object {
        /** As a fraction of the frame: less than the gap between two titles lying side by side. */
        const val SAME_TITLE_DISTANCE = 0.08f
    }
}

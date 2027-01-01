package de.morzo.realmscore.data.ocr

import kotlin.math.hypot

/**
 * Steadies the cards and cursed items read from a running camera: a single frame may misread a title or miss a card, so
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
    private val frames = ArrayDeque<Map<String, LiveTitle>>()
    private val confirmed = LinkedHashSet<String>()

    /** Adds the cards of one frame and returns the confirmed ones, each at its latest position, oldest first. */
    fun add(frame: List<LiveTitle>): List<LiveTitle> {
        frames.addLast(frame.associateBy { it.key })
        if (frames.size > window) frames.removeFirst()

        confirmed.retainAll { key -> frames.any { key in it } }
        frame.forEach { seen ->
            if (hits(seen.key) >= confirmHits) confirmed += seen.key
        }
        val cards = confirmed.map { key -> frames.last { key in it }.getValue(key) }
        return cards.filter { card -> cards.none { it !== card && it.replaces(card) } }
    }

    private fun LiveTitle.replaces(other: LiveTitle): Boolean {
        val near = hypot(centerX - other.centerX, centerY - other.centerY) < SAME_TITLE_DISTANCE
        if (!near || frames.any { key in it && other.key in it }) return false
        val hits = hits(key)
        val otherHits = hits(other.key)
        return hits > otherHits || hits == otherHits && confirmed.indexOf(key) < confirmed.indexOf(other.key)
    }

    private fun hits(key: String): Int = frames.count { key in it }

    private companion object {
        /** As a fraction of the frame: less than the gap between two titles lying side by side. */
        const val SAME_TITLE_DISTANCE = 0.08f
    }
}

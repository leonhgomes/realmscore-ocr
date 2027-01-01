package de.morzo.realmscore.data.ocr

/**
 * Steadies the cards read from a running camera: a single frame may misread a title or miss a card, so
 * a card counts only once it was read in [confirmHits] of the last [window] frames, and stays until
 * none of them shows it. Without that gap between coming and going the list would flicker.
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
            if (frames.count { seen.card.key in it } >= confirmHits) confirmed += seen.card.key
        }
        return confirmed.map { key -> frames.last { key in it }.getValue(key) }
    }
}

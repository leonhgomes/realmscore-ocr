package de.morzo.realmscore.data.ocr

import de.morzo.realmscore.domain.model.CursedItem
import kotlin.math.abs
import kotlin.math.hypot

/** A corner of a text line, in pixels of the upright image. */
data class TextPoint(val x: Float, val y: Float)

/**
 * A line of text as the OCR engine read it. The corners follow the text, not the image: top left, top
 * right, bottom right and bottom left as seen by somebody reading the line.
 */
data class TextLine(val text: String, val corners: List<TextPoint>) {
    val center: TextPoint = TextPoint(corners.map { it.x }.average().toFloat(), corners.map { it.y }.average().toFloat())
    val width: Float get() = distance(corners[0], corners[1])
    val height: Float get() = distance(corners[0], corners[3])

    /** Where [other] lies for somebody reading this line: how far right and down, in line heights. */
    fun offsetTo(other: TextLine): TextPoint {
        val rightX = (corners[1].x - corners[0].x) / width
        val rightY = (corners[1].y - corners[0].y) / width
        val dx = other.center.x - center.x
        val dy = other.center.y - center.y
        return TextPoint((dx * rightX + dy * rightY) / height, (dy * rightX - dx * rightY) / height)
    }

    private fun distance(a: TextPoint, b: TextPoint) = hypot(b.x - a.x, b.y - a.y)
}

/** A cursed item whose title was read as [line]. */
data class FoundItem(val item: CursedItem, val line: TextLine, val score: Float)

/**
 * Finds the titles of cursed items among the text lines of a photo, by their printed English names.
 *
 * The name alone is not enough, because the rule text of some items names others, at times on a line of
 * its own ("Backpack" on the Repair Kit). On the card, which looks like an open book, a title has "Cursed
 * Item" to its left on the other page and the timing of the effect ("ANY TIME:") right below. One of the
 * two must be there, so an item still counts when a card covers its left page.
 */
class CursedItemFinder(items: List<CursedItem>) {

    /** Normalized titles. "Staff of Transmutation" is printed on two lines, so its last word must do. */
    private val titles: List<Pair<String, CursedItem>> = items.flatMap { item ->
        val words = item.nameEn.split(' ')
        listOfNotNull(item.nameEn, words.last().takeIf { words.size >= 3 })
            .map { StringDistance.normalize(it) to item }
    }

    /** How well [text] fits the best item title, from 0 to 1. */
    fun similarity(text: String): Float = bestTitle(text)?.second ?: 0f

    /** Each item in [lines] once, in the order of the lines. */
    fun find(lines: List<TextLine>): List<FoundItem> {
        val usable = lines.filter { it.width > 0f && it.height > 0f }
        val labels = usable.filter { StringDistance.similarity(StringDistance.normalize(it.text), LABEL) >= LABEL_FLOOR }
        val timings = usable.filter { line ->
            val text = StringDistance.normalize(line.text)
            TIMINGS.any { StringDistance.similarity(text, it) >= TIMING_FLOOR }
        }
        return usable.mapNotNull { line ->
            val (item, score) = bestTitle(line.text)?.takeIf { it.second >= TITLE_FLOOR } ?: return@mapNotNull null
            val isTitle = labels.any { line.offsetTo(it).let { at -> -at.x in LABEL_LEFT && abs(at.y) < LABEL_DRIFT } } ||
                timings.any { line.offsetTo(it).let { at -> at.y in TIMING_BELOW && abs(at.x) < TIMING_DRIFT } }
            if (isTitle) FoundItem(item, line, score) else null
        }
            .groupBy { it.item.key }
            .map { (_, found) -> found.maxBy { it.score } }
    }

    private fun bestTitle(text: String): Pair<CursedItem, Float>? {
        val needle = StringDistance.normalize(text)
        if (needle.length < MIN_TITLE_LENGTH) return null
        return titles
            .map { (title, item) -> item to StringDistance.similarity(needle, title) }
            .maxByOrNull { it.second }
    }

    /** Distances are in heights of the title line, measured on photos of all 24 items with some slack. */
    private companion object {
        const val LABEL = "curseditem"
        val TIMINGS = listOf("anytime", "replaceturn", "afterturn", "copytimingof")

        const val TITLE_FLOOR = 0.65f
        const val TIMING_FLOOR = 0.7f
        const val LABEL_FLOOR = 0.45f   // small red print on parchment: "CUrsed Ifenm", or only "CUrseð"
        const val MIN_TITLE_LENGTH = 3

        val LABEL_LEFT = 4f..15f        // measured 5.3 to 13.1
        const val LABEL_DRIFT = 1.5f    // measured up to 0.8
        val TIMING_BELOW = 1f..4f       // measured 1.3 to 3.3
        const val TIMING_DRIFT = 1f     // both are centred on the page; measured up to 0.2
    }
}

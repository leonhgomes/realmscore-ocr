package de.morzo.realmscore.data.cards

import de.morzo.realmscore.data.ocr.CardNameMatcher
import de.morzo.realmscore.data.ocr.StringDistance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks the shipped `*_pt.json` files: every card is named, and no two cards of one game share a name. */
class PortugueseNamesTest {

    private val lookup = CardLookup { path: String ->
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()
    }

    @Test
    fun `every card has a Portuguese name`() {
        assertEquals(76, lookup.getEveryCard().size)
        assertEquals(emptyList<String>(), lookup.getEveryCard().filter { it.namePt == null }.map { it.key })
    }

    /**
     * Compares across languages too, since the matcher does. An old card and its replacement may
     * share a name: they are never in the same pool.
     */
    @Test
    fun `no two cards of the same game share a normalized name`() {
        for (newSuits in listOf(false, true)) {
            val clashes = lookup.cardsFor(newSuits)
                .flatMap { card ->
                    listOfNotNull(card.nameDe, card.nameEn, card.namePt)
                        .map { StringDistance.normalize(it) to card.key }
                }
                .groupBy({ it.first }, { it.second })
                .filterValues { it.distinct().size > 1 }
            assertTrue("newSuits=$newSuits: $clashes", clashes.isEmpty())
        }
    }

    /** The title is printed on two lines, and ML Kit reports each line on its own. */
    @Test
    fun `second title line of the Book of Changes clears the scanner's floor`() {
        val best = CardNameMatcher(lookup).scoredCandidates("Transfiguração").first()
        assertEquals("book_of_changes", best.card.key)
        assertTrue("score ${best.score}", best.score >= 0.65f)
    }
}

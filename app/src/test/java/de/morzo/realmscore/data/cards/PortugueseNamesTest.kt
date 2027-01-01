package de.morzo.realmscore.data.cards

import de.morzo.realmscore.data.ocr.CardNameMatcher
import de.morzo.realmscore.data.ocr.StringDistance
import de.morzo.realmscore.domain.model.displayName
import de.morzo.realmscore.domain.model.displayRuleText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/** Checks the shipped `*_pt.json` files: every card is named, and no two cards of one game share a name. */
class PortugueseNamesTest {

    private val lookup = CardLookup { path: String ->
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()
    }

    @Test
    fun `every card has a Portuguese name`() {
        assertEquals(78, lookup.getEveryCard().size)
        assertEquals(emptyList<String>(), lookup.getEveryCard().filter { it.namePt == null }.map { it.key })
    }

    @Test
    fun `Portuguese shows the Portuguese name and rule text of every card`() {
        val pt = Locale.forLanguageTag("pt-BR")
        for (card in lookup.getEveryCard()) {
            assertEquals(card.key, card.namePt, card.displayName(pt))
            assertTrue(card.key, !card.ruleTextPt.isNullOrBlank())
            assertEquals(card.key, card.ruleTextPt, card.displayRuleText(pt))
        }
        val dragon = lookup.getByKey("dragon")!!
        assertEquals("Dragon", dragon.displayName(Locale.ENGLISH))
        assertEquals("Drache", dragon.displayName(Locale.GERMAN))
    }

    @Test
    fun `search finds Portuguese names with and without accents`() {
        for (query in listOf("Dragão", "dragao", " DRAG")) {
            assertTrue(query, lookup.search(query).any { it.key == "dragon" })
        }
        assertEquals(listOf("queen"), lookup.search("rainha").map { it.key })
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

    @Test
    fun `promo card titles match in every pool and look like no other card`() {
        val pools = listOf(false, true).map { lookup.cardsFor(it) }
        for ((title, key) in listOf("3 Bobo da Corte" to "jester", "Fenix" to "phoenix", "14 Fênix" to "phoenix", "Jester" to "jester")) {
            assertTrue(title, pools.all { pool -> pool.any { it.key == key } })
            for (newSuits in listOf(false, true)) {
                val (best, second) = CardNameMatcher(lookup).scoredCandidates(title, newSuits)
                assertEquals(title, key, best.card.key)
                assertEquals(title, 1f, best.score, 0f)
                // 0.65 is the scanner's floor: with the right card gone, nothing else may be accepted.
                assertTrue("$title ~ ${second.card.key} ${second.score}", second.score < 0.65f)
            }
        }
    }

    /** The title is printed on two lines, and ML Kit reports each line on its own. */
    @Test
    fun `second title line of the Book of Changes clears the scanner's floor`() {
        val best = CardNameMatcher(lookup).scoredCandidates("Transfiguração", newSuits = true).first()
        assertEquals("book_of_changes", best.card.key)
        assertTrue("score ${best.score}", best.score >= 0.65f)
    }
}

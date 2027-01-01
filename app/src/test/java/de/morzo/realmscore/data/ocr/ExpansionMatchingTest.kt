package de.morzo.realmscore.data.ocr

import de.morzo.realmscore.data.cards.CardLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Scanned titles against the shipped card files, with the expansion's new suits on and off. */
class ExpansionMatchingTest {

    private val lookup = CardLookup { path: String ->
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()
    }
    private val matcher = CardNameMatcher(lookup)

    private fun assertMatches(title: String, newSuits: Boolean, key: String) {
        val best = matcher.scoredCandidates(title, newSuits).first()
        assertEquals("$title newSuits=$newSuits", key, best.card.key)
        assertEquals("$title newSuits=$newSuits", 1f, best.score, 0f)
    }

    @Test
    fun `the new suits setting picks the version of a reprinted card`() {
        // Titles as printed on Leonardo's reprinted cards: one in English, the others in Portuguese.
        val titles = mapOf(
            "Bell Tower" to "bell_tower",
            "Árvore do Mundo" to "world_tree",
            "Necromante" to "necromancer",
            "Patrulheiros" to "rangers",
            "Metamorfo" to "shapeshifter",
            "Miragem" to "mirage",
            "Grande Inundação" to "great_flood",
            "Fonte da Vida" to "fountain_of_life",
        )
        for ((title, baseKey) in titles) {
            assertMatches(title, newSuits = false, key = baseKey)
            assertMatches(title, newSuits = true, key = "expansion_$baseKey")
        }
    }

    @Test
    fun `the English title and the Portuguese paste-up name the same card`() {
        assertMatches("11 Judge", newSuits = true, key = "expansion_judge")
        assertMatches("JUIZ", newSuits = true, key = "expansion_judge")
        assertMatches("Specter", newSuits = true, key = "expansion_ghost")
        assertMatches("ESPECTRO", newSuits = true, key = "expansion_ghost")
    }

    @Test
    fun `every card of a pool is found by each of its names`() {
        for (newSuits in listOf(false, true)) {
            for (card in lookup.cardsFor(newSuits)) {
                listOfNotNull(card.nameDe, card.nameEn, card.namePt).forEach { assertMatches(it, newSuits, card.key) }
            }
        }
    }

    @Test
    fun `without the new suits no expansion card is offered`() {
        val keys = matcher.scoredCandidates("Judge", newSuits = false).map { it.card.key }
        assertTrue(keys.none { it.startsWith("expansion_") })
    }

    /** The suit strip may be read as a line of its own; 0.65 is the scanner's floor. */
    @Test
    fun `printed suit labels are not mistaken for a card`() {
        val labels = listOf(
            "Building", "Undead", "Outsider", "Land", "Wild",
            "Construção", "Morto-vivo", "Forasteiros", "Terreno", "Coringa", "Inundação", "Artefato", "Líder",
            "Mago", "Animal", "Clima", "Chama", "Arma", "Exército",
        )
        for (label in labels) {
            val best = matcher.scoredCandidates(label, newSuits = true).firstOrNull() ?: continue
            assertTrue("$label ~ ${best.card.key} ${best.score}", best.score < 0.65f)
        }
    }

    @Test
    fun `a suit label read badly or only in part is no card`() {
        for (text in listOf("FORAST", "FORASTE", "FORASTEI", "Forasts", "Wlld", "Wld", "Lald", "lizard", "anical")) {
            val best = matcher.scoredCandidates(text, newSuits = true).firstOrNull() ?: continue
            assertTrue("$text ~ ${best.card.key} ${best.score}", best.score < 0.65f)
        }
    }

    /** Texts ML Kit read from Leonardo's cards, and the second line of a title printed on two. */
    @Test
    fun `slightly misread titles still name their card`() {
        val titles = mapOf(
            "0 Detamorfo" to "expansion_shapeshifter",
            "0 Deamorfo" to "expansion_shapeshifter",
            "10 Dark QLueen" to "expansion_dark_queen",
            "14 Deatb Knight" to "expansion_death_knight",
            "Transfiguração" to "book_of_changes",
            "Floresla" to "forest",
            "lsland" to "island",
        )
        for ((text, key) in titles) {
            val best = matcher.scoredCandidates(text, newSuits = true).first()
            assertEquals(text, key, best.card.key)
            assertTrue("$text ${best.score}", best.score >= 0.65f)
        }
    }
}

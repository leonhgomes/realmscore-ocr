package de.morzo.realmscore.data.ocr

import de.morzo.realmscore.data.cards.CardLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.io.FileNotFoundException

/** Matching of scanned Portuguese card names, against the real card files plus a small test-only name file. */
class CardNameMatcherTest {

    private fun lookup(basePt: String?): CardLookup = CardLookup { path: String ->
        when {
            path == "cards/base_game_pt.json" && basePt != null -> basePt.byteInputStream()
            path.endsWith("_pt.json") -> throw FileNotFoundException(path)
            else -> assetFile(path).inputStream()
        }
    }

    private fun assetFile(path: String): File =
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }

    private val dragonPt = """{"version":1,"cards":[{"key":"dragon","namePt":"Dragão"},{"key":"king","namePt":" "}]}"""

    @Test
    fun `Dragao with or without tilde matches the dragon exactly`() {
        val matcher = CardNameMatcher(lookup(dragonPt))
        // The last spelling is "a" plus a combining tilde.
        for (text in listOf("Dragao", "DRAGÃO", "Dragão", "30 Dragão", "Draga\u0303o")) {
            val best = matcher.scoredCandidates(text, newSuits = false).first()
            assertEquals(text, "dragon", best.card.key)
            assertEquals(text, 1f, best.score, 0f)
        }
    }

    @Test
    fun `German and English names still match`() {
        val matcher = CardNameMatcher(lookup(dragonPt))
        for ((text, key) in listOf("Drache" to "dragon", "Dragon" to "dragon", "KÖNIGIN" to "queen", "Große Flut" to "great_flood")) {
            val best = matcher.scoredCandidates(text, newSuits = false).first()
            assertEquals(text, key, best.card.key)
            assertEquals(text, 1f, best.score, 0f)
        }
    }

    @Test
    fun `missing file and blank names leave namePt null`() {
        assertNull(lookup(null).getByKey("dragon")!!.namePt)
        assertEquals("Dragão", lookup(dragonPt).getByKey("dragon")!!.namePt)
        assertNull(lookup(dragonPt).getByKey("king")!!.namePt)
    }

    @Test
    fun `normalize drops accents but keeps the German two-letter forms`() {
        assertEquals("aceoaiu", StringDistance.normalize("ãçéôàíú"))
        assertEquals("aeoeuess", StringDistance.normalize("ÄÖÜß"))
        assertEquals("ae", StringDistance.normalize("a\u0308"))
    }
}

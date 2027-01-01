package de.morzo.realmscore.data.ocr

import de.morzo.realmscore.data.cards.CardLookup
import de.morzo.realmscore.data.cards.CursedItemLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.InputStream

/**
 * Finds cursed items in what ML Kit read from Leonardo's photos. Each line of the files in
 * `resources/ocr` is a text and the four corners of its place in the photo.
 */
class CursedItemFinderTest {

    private fun asset(path: String): InputStream =
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()

    private val items = CursedItemLookup(::asset).getAll()
    private val finder = CursedItemFinder(items)

    private fun read(name: String): List<TextLine> =
        javaClass.getResourceAsStream("/ocr/$name.tsv")!!.bufferedReader().readLines().map { row ->
            val (text, corners) = row.split('\t')
            TextLine(text, corners.split(' ').map { point -> point.split(',').let { (x, y) -> TextPoint(x.toFloat(), y.toFloat()) } })
        }

    private fun names(lines: List<TextLine>) = finder.find(lines).map { it.item.nameEn }.sorted()

    private val nine = listOf(
        "Backpack", "Book of Prophecy", "Cauldron", "Crystal Lens", "Hourglass", "Repair Kit", "Shovel", "Spyglass",
        "Treasure Chest",
    )

    /** The Repair Kit in it names five items, three of which (Sarcophagus, Blindfold, Sealed Vault) are not there. */
    @Test
    fun `a normal photo gives exactly its nine items, sideways or upright`() {
        assertEquals(nine, names(read("items_photo")))
        assertEquals(nine, names(read("items_photo_upright")))
    }

    @Test
    fun `a photo of all items gives all 24`() {
        val all = items.map { it.nameEn }.sorted()
        assertEquals(all, names(read("all_items")))
        assertEquals(all, names(read("all_items_upright")))
    }

    /** In one reading "Backpack" in the rule text of the Repair Kit is a line of its own. */
    @Test
    fun `items named in a rule text are not found`() {
        val lines = read("all_items")
        for (title in listOf("Backpack", "Treasure Chest", "Sealed Vault", "Blindfold", "Sarcophagus", "Shovel", "Gold Mirror")) {
            val titleLine = finder.find(lines).single { it.item.nameEn == title }.line
            assertTrue(title, title !in names(lines - titleLine))
        }
    }

    @Test
    fun `either the label or the timing line is enough`() {
        val lines = read("items_photo")
        val labels = lines.filter { it.text.startsWith("CUrse", ignoreCase = true) || it.text == "4CUrseð Item" }
        assertEquals("left pages covered", nine, names(lines - labels.toSet()))
        val timings = lines.filter { "TIM" in it.text || "TURN:" in it.text }
        assertEquals("no timing read", nine, names(lines - timings.toSet()))
        assertEquals("neither", emptyList<String>(), names(lines - labels.toSet() - timings.toSet()))
    }

    @Test
    fun `a photo of cards gives no items`() {
        assertEquals(emptyList<String>(), names(read("hand")))
    }

    /** What the scanner does with each line: 0.65 is its floor, and a better item name wins over a card. */
    @Test
    fun `photos of items give no cards`() {
        val matcher = CardNameMatcher(CardLookup(::asset))
        for (photo in listOf("items_photo", "items_photo_upright", "all_items", "all_items_upright")) {
            for (line in read(photo)) {
                val best = matcher.scoredCandidates(line.text, newSuits = true).firstOrNull() ?: continue
                assertTrue(
                    "${line.text} ~ ${best.card.key} ${best.score}",
                    best.score < 0.65f || finder.similarity(line.text) >= best.score,
                )
            }
        }
    }

    @Test
    fun `no card name looks more like an item`() {
        val lookup = CardLookup(::asset)
        for (card in listOf(false, true).flatMap(lookup::cardsFor)) {
            for (name in listOfNotNull(card.nameDe, card.nameEn, card.namePt)) {
                assertTrue("$name ${finder.similarity(name)}", finder.similarity(name) < 0.65f)
            }
        }
    }
}

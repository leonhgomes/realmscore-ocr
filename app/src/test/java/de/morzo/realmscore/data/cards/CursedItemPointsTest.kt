package de.morzo.realmscore.data.cards

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class CursedItemPointsTest {

    private val lookup = CursedItemLookup { path: String ->
        listOf("src/main/assets/$path", "app/src/main/assets/$path").map(::File).first { it.exists() }.inputStream()
    }

    private fun points(vararg keys: String, players: Int = 4) = lookup.pointsFor(keys.map { "cursed_$it" }, players)

    /** Leonardo's table: +25 on top of the printed -5, so +20 in all. */
    @Test
    fun `the Treasure Chest pays with three other used items`() {
        assertEquals(-5, points("treasure_chest"))
        assertEquals(-5 - 1 - 1, points("treasure_chest", "crystal_ball", "book_of_prophecy"))
        assertEquals(20 - 1 - 1 - 2, points("treasure_chest", "crystal_ball", "book_of_prophecy", "shovel"))
    }

    @Test
    fun `the Spyglass costs ten with two players`() {
        assertEquals(-1, points("spyglass"))
        assertEquals(-10, points("spyglass", players = 2))
    }

    @Test
    fun `items carry the printed English name`() {
        assertEquals("Sealed Vault", lookup.getByKey("cursed_lockbox")!!.nameEn)
        assertEquals(24, lookup.getAll().size)
    }
}

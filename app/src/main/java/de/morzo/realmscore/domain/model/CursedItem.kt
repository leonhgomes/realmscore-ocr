package de.morzo.realmscore.domain.model

import java.util.Locale

/**
 * A cursed item of the expansion "Der verfluchte Schatz" (Phase 30, part 1). Only its end-of-game
 * points matter to the app; its in-game effect is played at the table.
 */
data class CursedItem(
    val key: String,
    val nameDe: String,
    val nameEn: String,
    val points: Int,
    /** Overrides [points] in a two-player game (Fernglas: −10). */
    val pointsTwoPlayer: Int? = null,
    /** Extra points on top of [points] if the player used at least [bonusOtherItems] other items. */
    val bonus: Int = 0,
    val bonusOtherItems: Int = 0,
) {
    /** The item's points for a player who used [otherItems] more items. */
    fun pointsFor(playerCount: Int, otherItems: Int = 0): Int {
        val base = if (playerCount == 2 && pointsTwoPlayer != null) pointsTwoPlayer else points
        return if (bonus != 0 && otherItems >= bonusOtherItems) base + bonus else base
    }

    fun displayName(locale: Locale): String = if (locale.language == "de") nameDe else nameEn
}

/** Summed points of the items one player used. */
fun Collection<CursedItem>.totalPoints(playerCount: Int): Int =
    sumOf { it.pointsFor(playerCount, otherItems = size - 1) }

package de.morzo.realmscore.domain.model

/** Who sits at the table. Kept from one game to the next and across app starts. */
data class TableSetup(
    val playerCount: Int = DEFAULT_PLAYERS,
    /** Names by seat; null where the player has none. May be shorter than [playerCount]. */
    val names: List<String?> = emptyList(),
) {
    companion object {
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 6
        const val DEFAULT_PLAYERS = 4
    }
}

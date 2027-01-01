package de.morzo.realmscore.domain.model

data class CardDefinition(
    val key: String,
    val nameDe: String,
    val suit: Suit,
    val baseStrength: Int,
    val ruleTextDe: String,
    val isJoker: Boolean,
    val jokerType: JokerType?,
    /** Official English card name (Phase 19), null if no override is available → falls back to [nameDe]. */
    val nameEn: String? = null,
    /** Official English rule text (Phase 19), null if no override is available → falls back to [ruleTextDe]. */
    val ruleTextEn: String? = null,
    /** Brazilian Portuguese card name, null if no override is available. Shown and used to match scanned cards. */
    val namePt: String? = null,
    /** Brazilian Portuguese rule text, null if no override is available → falls back to [ruleTextDe]. */
    val ruleTextPt: String? = null,
    /** Suits the card counts as on top of its printed [suit] (Phoenix: also Flame and Weather). */
    val extraSuits: Set<Suit> = emptySet(),
    /** Phoenix: when blanked, the card still counts for its suits, with a base strength of 0. */
    val keepsSuitsWhenBlanked: Boolean = false,
)

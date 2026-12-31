package de.morzo.realmscore.domain.scoring

import de.morzo.realmscore.domain.model.Suit

/**
 * Hand-position-level card after joker substitution. Joker carriers (Doppelganger, Mirage,
 * Shapeshifter, Book of Changes) produce a ResolvedCard that may differ from their
 * underlying CardDefinition.
 *
 * - originalKey identifies the physical card in the hand (Joker keeps its own key here).
 * - effectiveCardKey selects which CardScoringRule applies after substitution.
 * - bonusEnabled / penaltyEnabled control whether the resolved rule contributes bonus/penalty
 *   effects. Mirage/Shapeshifter copy only name+suit → both false. Doppelganger copies penalty
 *   only → bonus=false, penalty=true. Book of Changes only overrides suit on the carrier of
 *   the changed card → bonus/penalty enabled stay as on the underlying card.
 * - extraSuits: suits counted on top of effectiveSuit (Phoenix). They come from the card's bonus, so
 *   the jokers that copy no bonus do not get them, and Book of Changes leaves them alone.
 * - keepsSuitsWhenBlanked: see [ScoringContext.countingHand].
 */
data class ResolvedCard(
    val originalKey: String,
    val effectiveCardKey: String,
    val effectiveSuit: Suit,
    val effectiveStrength: Int,
    val bonusEnabled: Boolean,
    val penaltyEnabled: Boolean,
    val extraSuits: Set<Suit> = emptySet(),
    val keepsSuitsWhenBlanked: Boolean = false,
) {
    /** Every suit the card counts as. Rules ask this, not [effectiveSuit], whether a card "is" a suit. */
    val suits: Set<Suit> get() = if (extraSuits.isEmpty()) setOf(effectiveSuit) else setOf(effectiveSuit) + extraSuits

    fun hasSuit(suit: Suit): Boolean = suit == effectiveSuit || suit in extraSuits

    fun hasAnySuit(wanted: Set<Suit>): Boolean = effectiveSuit in wanted || extraSuits.any { it in wanted }
}

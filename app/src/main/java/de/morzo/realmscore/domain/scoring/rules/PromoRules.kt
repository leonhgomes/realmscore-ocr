package de.morzo.realmscore.domain.scoring.rules

import de.morzo.realmscore.domain.model.Suit
import de.morzo.realmscore.domain.scoring.CardMatcher.BySuit
import de.morzo.realmscore.domain.scoring.CardScoringRule
import de.morzo.realmscore.domain.scoring.EffectApplication
import de.morzo.realmscore.domain.scoring.HandCondition.Contains
import de.morzo.realmscore.domain.scoring.ResolvedCard
import de.morzo.realmscore.domain.scoring.ScoringContext
import de.morzo.realmscore.domain.scoring.rules.common.SelfBlankIfRule

/** Card key → rule for the promo cards, which are part of every game's pool. */
object PromoRules {

    fun map(): Map<String, CardScoringRule> = mapOf(
        "jester" to JesterRule,
        // The rest of the Phoenix is card data: extraSuits and keepsSuitsWhenBlanked.
        "phoenix" to SelfBlankIfRule(Contains(BySuit(Suit.FLOOD))),
    )
}

/**
 * Jester: +3 for each other card with an odd base strength, OR +50 if every card in hand is odd.
 * Blanked cards are ignored, except a blanked Phoenix: its strength is 0, which is even.
 */
object JesterRule : CardScoringRule {
    override fun bonuses(self: ResolvedCard, ctx: ScoringContext): List<EffectApplication> {
        val hand = ctx.countingHand()
        val odd = hand.filter { it.effectiveStrength % 2 != 0 }
        val others = odd.filter { it.originalKey != self.originalKey }.map { it.originalKey }
        if (odd.size == hand.size) {
            return listOf(
                EffectApplication(
                    sourceCardKey = self.originalKey,
                    descriptionKey = "effect_jester_all_odd",
                    pointsDelta = 50,
                    contributingCardKeys = others,
                )
            )
        }
        if (others.isEmpty()) return emptyList()
        return listOf(
            EffectApplication(
                sourceCardKey = self.originalKey,
                descriptionKey = "effect_jester_per_odd",
                descriptionArgs = listOf(others.size.toString()),
                pointsDelta = 3 * others.size,
                contributingCardKeys = others,
            )
        )
    }
}

package de.morzo.realmscore.domain.scoring

import de.morzo.realmscore.domain.model.Suit

sealed class CardMatcher {
    abstract fun matches(card: ResolvedCard): Boolean

    /**
     * How often [card] counts in a "for each X, Y and Z" rule: once per listed suit it has, so the
     * Phoenix is both a Beast and a Flame for the Blizzard. [ignoredSuits] are left out.
     */
    abstract fun count(card: ResolvedCard, ignoredSuits: Set<Suit> = emptySet()): Int

    data class BySuit(val suits: Set<Suit>) : CardMatcher() {
        constructor(vararg suits: Suit) : this(suits.toSet())

        override fun matches(card: ResolvedCard): Boolean = card.hasAnySuit(suits)

        override fun count(card: ResolvedCard, ignoredSuits: Set<Suit>): Int =
            card.suits.count { it in suits && it !in ignoredSuits }
    }

    data class ByKey(val keys: Set<String>) : CardMatcher() {
        constructor(vararg keys: String) : this(keys.toSet())

        override fun matches(card: ResolvedCard): Boolean = card.effectiveCardKey in keys

        override fun count(card: ResolvedCard, ignoredSuits: Set<Suit>): Int = if (matches(card)) 1 else 0
    }

    data class AnyOf(val matchers: List<CardMatcher>) : CardMatcher() {
        constructor(vararg matchers: CardMatcher) : this(matchers.toList())

        override fun matches(card: ResolvedCard): Boolean = matchers.any { it.matches(card) }

        // A card both named and of a listed suit still counts once.
        override fun count(card: ResolvedCard, ignoredSuits: Set<Suit>): Int =
            matchers.maxOfOrNull { it.count(card, ignoredSuits) } ?: 0
    }
}

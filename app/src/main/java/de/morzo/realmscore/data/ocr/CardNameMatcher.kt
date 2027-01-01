package de.morzo.realmscore.data.ocr

import de.morzo.realmscore.data.cards.CardLookup

/**
 * Fuzzy-matches OCR text against every card's German, English *and* Portuguese name (Phase 26).
 * Shared by both flavours' scanners. Per the spec there is no confidence threshold and no ambiguity UI — the best
 * match wins; [MIN_MATCH_SCORE] only rejects pure garbage so the slot stays empty for manual entry.
 */
class CardNameMatcher(private val cardLookup: CardLookup) {

    /**
     * Top fuzzy-match candidates for an OCR line, highest score first.
     *
     * Only the cards of the pool in play are searched. The expansion reprints eight base cards under the
     * same name, so the title alone cannot tell which version lies on the table: [newSuits] decides.
     */
    fun scoredCandidates(ocrText: String, newSuits: Boolean): List<CandidateScore> {
        val needle = StringDistance.normalize(ocrText)
        if (needle.length < MIN_OCR_LENGTH) return emptyList()
        if (needle in SUIT_LABELS) return emptyList()
        return cardLookup.cardsFor(newSuits)
            .map { card ->
                // Full ratio (not partial): a card name *embedded* in a rule line ("…mit Regensturm…")
                // must NOT score 100%. The value digits are already dropped by normalize, so the
                // value-circle prefix doesn't need partial matching.
                val score = listOfNotNull(card.nameDe, card.nameEn, card.namePt)
                    .maxOf { StringDistance.similarity(needle, StringDistance.normalize(it)) }
                CandidateScore(card, score)
            }
            .sortedByDescending { it.score }
    }

    private companion object {
        /** Suit labels printed on the card's side strip that look enough like a name (Island, Wald) to pass. */
        val SUIT_LABELS = setOf("land", "wild")
    }
}

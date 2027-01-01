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
        val candidates = cardLookup.cardsFor(newSuits)
            .map { card ->
                // Full ratio (not partial): a card name *embedded* in a rule line ("…mit Regensturm…")
                // must NOT score 100%. The value digits are already dropped by normalize, so the
                // value-circle prefix doesn't need partial matching.
                val score = listOfNotNull(card.nameDe, card.nameEn, card.namePt)
                    .maxOf { StringDistance.similarity(needle, StringDistance.normalize(it)) }
                CandidateScore(card, score)
            }
            .sortedByDescending { it.score }
        val best = candidates.firstOrNull()?.score ?: return emptyList()
        return if (isSuitLabel(needle, best)) emptyList() else candidates
    }

    /**
     * Whether [needle] is rather a printed suit label than a card name. Labels also sit on coloured
     * strips, so the scanner can't always tell them from titles, and a label read badly or only in part
     * may come close to a name: "Forast…" (Forasteiros) to Forest, "Wlld" (Wild) to Wald. An exact card
     * name always stays a card, unless it is a whole label.
     */
    private fun isSuitLabel(needle: String, cardScore: Float): Boolean =
        needle in SUIT_LABELS || cardScore < 1f && SUIT_LABELS.any { label ->
            val score = if (needle.length in MIN_PART_LENGTH until label.length) {
                StringDistance.bestRatio(needle, label)
            } else {
                StringDistance.similarity(needle, label)
            }
            score >= cardScore
        }

    private companion object {
        /** Shorter pieces of a label fit by chance into too many names. */
        const val MIN_PART_LENGTH = 4

        /** Suit labels on the cards' side strips and paste-ups, English and Brazilian Portuguese, normalized. */
        val SUIT_LABELS = listOf(
            "Army", "Artifact", "Beast", "Building", "Flame", "Flood", "Land", "Leader", "Outsider",
            "Undead", "Weapon", "Weather", "Wild", "Wizard",
            "Exército", "Artefato", "Animal", "Construção", "Chama", "Inundação", "Terreno", "Líder",
            "Forasteiros", "Morto-vivo", "Arma", "Clima", "Coringa", "Mago",
        ).map(StringDistance::normalize).toSet()
    }
}

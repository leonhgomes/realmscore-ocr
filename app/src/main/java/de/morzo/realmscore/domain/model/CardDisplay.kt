package de.morzo.realmscore.domain.model

import java.text.Normalizer
import java.util.Locale

/**
 * Locale-aware card name (Phase 19). The English or Portuguese name when [locale] asks for it and the
 * override exists, otherwise the German name (never an empty string).
 */
fun CardDefinition.displayName(locale: Locale): String = when (locale.language) {
    "en" -> nameEn
    "pt" -> namePt
    else -> null
} ?: nameDe

/**
 * Locale-aware card rule text (Phase 19). Falls back to the German text when no override is
 * available for the language.
 */
fun CardDefinition.displayRuleText(locale: Locale): String = when (locale.language) {
    "en" -> ruleTextEn
    "pt" -> ruleTextPt
    else -> null
} ?: ruleTextDe

/**
 * Whether the card's name contains [query] in any language, ignoring case and accents ("dragao"
 * finds "Dragão"). A blank query matches every card.
 */
fun CardDefinition.matchesNameQuery(query: String): Boolean {
    val folded = query.trim().foldForSearch()
    return listOfNotNull(nameDe, nameEn, namePt).any { it.foldForSearch().contains(folded) }
}

private val combiningMarks = Regex("\\p{Mn}+")

private fun String.foldForSearch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(combiningMarks, "").lowercase(Locale.ROOT)

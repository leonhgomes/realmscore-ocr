package de.morzo.realmscore.domain.model

import java.util.Locale

/**
 * User-selected app language (Phase 19). [SYSTEM] follows the Android system locale (see
 * [resolveLocale]), the others force a specific language regardless of the device setting.
 */
enum class AppLanguage(val flagEmoji: String) {
    SYSTEM("🌐"), // 🌐 globe — follow device locale
    GERMAN("🇩🇪"), // 🇩🇪
    ENGLISH("🇬🇧"), // 🇬🇧
    PORTUGUESE("🇧🇷"); // 🇧🇷

    companion object {
        fun fromName(name: String?): AppLanguage =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

private val supportedLanguages = setOf("de", "en", "pt")

/**
 * The locale to show the app in. [AppLanguage.SYSTEM] takes the first of [deviceLocales] (in the
 * user's order of preference) that the app is translated into, and English if there is none.
 */
fun AppLanguage.resolveLocale(deviceLocales: List<Locale>): Locale = when (this) {
    AppLanguage.SYSTEM -> deviceLocales.firstOrNull { it.language in supportedLanguages } ?: Locale.ENGLISH
    AppLanguage.GERMAN -> Locale.forLanguageTag("de")
    AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
    AppLanguage.PORTUGUESE -> Locale.forLanguageTag("pt-BR")
}

package de.morzo.realmscore.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppLanguageTest {

    private fun system(vararg tags: String): String =
        AppLanguage.SYSTEM.resolveLocale(tags.map(Locale::forLanguageTag)).toLanguageTag()

    @Test
    fun `system keeps a device language the app has`() {
        for (tag in listOf("pt-BR", "pt-PT", "de-AT", "en-US")) assertEquals(tag, system(tag))
    }

    @Test
    fun `system falls back to English for a language the app does not have`() {
        assertEquals("en", system("es-ES"))
        assertEquals("en", system())
    }

    @Test
    fun `system prefers a supported second device language over the fallback`() {
        assertEquals("pt-BR", system("es-ES", "pt-BR", "en-US"))
    }

    @Test
    fun `a chosen language ignores the device`() {
        val device = listOf(Locale.forLanguageTag("es-ES"))
        assertEquals("de", AppLanguage.GERMAN.resolveLocale(device).language)
        assertEquals("en", AppLanguage.ENGLISH.resolveLocale(device).language)
        assertEquals("pt", AppLanguage.PORTUGUESE.resolveLocale(device).language)
    }
}

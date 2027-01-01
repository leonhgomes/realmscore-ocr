package de.morzo.realmscore.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** A text missing from `values-pt` would silently show up in German, so every one must be translated. */
class PortugueseStringsTest {

    private val german = strings("values")
    private val portuguese = strings("values-pt")

    @Test
    fun `every interface text has a Portuguese translation`() {
        assertEquals(emptySet<String>(), german.keys - portuguese.keys)
    }

    @Test
    fun `Portuguese texts use the same placeholders`() {
        val different = portuguese.filter { (name, text) -> german[name]?.let(::placeholders) != placeholders(text) }
        assertEquals(emptyMap<String, String>(), different)
    }

    private fun placeholders(text: String): Set<String> =
        Regex("""%\d+\$[.\d]*[a-z]|%%""").findAll(text).map { it.value }.toSet()

    private fun strings(folder: String): Map<String, String> {
        val file = listOf("src/main/res/$folder/strings.xml", "app/src/main/res/$folder/strings.xml")
            .map(::File).first { it.exists() }
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        return listOf("string", "plurals").flatMap { tag ->
            val nodes = root.getElementsByTagName(tag)
            (0 until nodes.length).map { nodes.item(it) as Element }
        }.associate { it.getAttribute("name") to it.textContent }
    }
}

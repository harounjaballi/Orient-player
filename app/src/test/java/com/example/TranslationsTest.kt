package com.example

import com.example.core.i18n.AppText
import com.example.core.i18n.TRANSLATIONS
import com.example.core.i18n.tr
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class TranslationsTest {
    private val sources = File("src/main/java").walk().filter { it.extension == "kt" && it.name != "Translations.kt" }.toList()

    @Test
    fun chaqueTexteEstTraduit() {
        val used = Regex("""\btr\(\s*("(?:[^"\\]|\\.)*")""")
        val manquants = sources.flatMap { file ->
            used.findAll(file.readText()).map { it.groupValues[1].drop(1).dropLast(1).replace("\\\"", "\"").replace("\\$", "$") }
                .filter { it !in TRANSLATIONS }.map { "${file.name} : $it" }.toList()
        }
        assertEquals("Ajouter ces textes à TRANSLATIONS", emptyList<String>(), manquants)
    }

    @Test
    fun lesValeursSontGardees() {
        val placeholder = Regex("%[1-9]")
        val faux = TRANSLATIONS.filter { (french, others) ->
            val expected = placeholder.findAll(french).map { it.value }.sorted().toList()
            listOf(others.first, others.second).any { text -> text.isBlank() || placeholder.findAll(text).map { it.value }.sorted().toList() != expected }
        }
        assertEquals(emptyMap<String, Any>(), faux)
    }

    @Test
    fun laLangueChangeLeTexte() {
        try {
            AppText.language = "en"
            assertEquals("Free trial: 15 days left", tr("Essai gratuit : %1 jours restants", 15))
            AppText.language = "ar"
            assertEquals("الأفلام", tr("Films"))
        } finally {
            AppText.language = "fr"
        }
        assertEquals("Films", tr("Films"))
    }
}

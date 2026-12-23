package dev.jotnar.materialisland

import dev.jotnar.materialisland.i18n.Es
import dev.jotnar.materialisland.i18n.PtBr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TranslationsTest {
    /** Lo que se añade a un idioma hay que añadirlo al otro. */
    @Test fun sameTextsInBothLanguages() {
        assertEquals(emptySet<String>(), Es.exact.keys - PtBr.exact.keys)
        assertEquals(emptySet<String>(), PtBr.exact.keys - Es.exact.keys)
        assertEquals(Es.templates.map { it.first }.toSet(), PtBr.templates.map { it.first }.toSet())
    }

    /** Nombres propios, unidades y siglas: se escriben igual en los tres idiomas. */
    private val sameEverywhere = setOf(
        "Material Island", "Material You", "Pixel At a glance", "Bluetooth", "Internet", "v7", "v", "%.0f °C", "%.1f W",
        // Ligas
        "Brasileirão", "Bundesliga", "Champions League", "Conference League", "Copa Libertadores", "Copa Sudamericana",
        "Eredivisie", "Europa League", "LaLiga", "Liga 1 (Perú)", "Liga BetPlay (Colombia)", "Liga MX",
        "Liga Profesional Argentina", "Ligue 1", "MLB", "MLS", "NBA", "NFL", "NHL", "Premier League", "Primeira Liga",
        "Primera División (Chile)", "Serie A",
        // Datos de ejemplo de las demos y de los campos de Ajustes
        "Alex", "JBL Flip 6", "MacBook Air", "Pixel Buds Pro 2", "Pasta", "Real Madrid, Lakers, KC",
    )

    /** Todo texto en inglés que se dibuja tiene que estar en los dos diccionarios. */
    @Test fun everyTextIsTranslated() {
        val sources = File("src/main/java").walk().filter { it.extension == "kt" && it.parentFile?.name != "i18n" }
        val texts = sources.flatMap { SourceTexts.of(it) }
            .filter { s -> s.any { it.isLetter() } && s !in sameEverywhere }.toSortedSet()
        // Si el lector del código se rompe, que no dé por bueno no haber encontrado nada.
        assertTrue("Solo se encontraron ${texts.size} textos", texts.size > 250)

        assertEquals("Sin español", emptyList<String>(), texts.filterNot { translated(it, Es.exact, Es.templates) })
        assertEquals("Sin portugués", emptyList<String>(), texts.filterNot { translated(it, PtBr.exact, PtBr.templates) })
    }

    private fun translated(s: String, exact: Map<String, String>, templates: List<Pair<String, String>>) =
        s in exact || templates.any { (en, _) -> Regex(en.split("{}").joinToString("(.+?)") { Regex.escape(it) }).matches(s) }
}

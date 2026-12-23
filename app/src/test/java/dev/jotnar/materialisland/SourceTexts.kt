package dev.jotnar.materialisland

import java.io.File

/**
 * Saca del código los textos que acaban en pantalla: argumentos de `Text`, `tr` y las filas de Ajustes,
 * y las etiquetas de los enums. No ve los textos que llegan a la pantalla a través de una variable.
 */
internal object SourceTexts {
    /** Qué argumentos de cada función son texto visible: posición (si va sin nombre) y nombre. */
    private val calls: Map<String, List<Pair<Int, String>>> = mapOf(
        "Text" to listOf(0 to "text"),
        "tr" to listOf(0 to "s"),
        "GroupTitle" to listOf(0 to "text"),
        "SettingsScaffold" to listOf(0 to "title", 2 to "subtitle"),
        "NavRow" to listOf(0 to "title", 1 to "subtitle"),
        "SwitchRow" to listOf(0 to "title", 2 to "subtitle"),
        "SliderRow" to listOf(0 to "title", 5 to "subtitle"),
        "ChoiceRow" to listOf(0 to "title"),
        "SegmentedRow" to listOf(0 to "title"),
        "SwatchRow" to listOf(0 to "title"),
        "ShizukuRow" to listOf(0 to "title", 1 to "subtitle"),
        "TextSetting" to listOf(0 to "title", 2 to "hint", 3 to "help"),
        "Caption" to listOf(0 to "text"),
        "Pill" to listOf(0 to "text"),
        "Point" to listOf(1 to "text"),
        "Credit" to listOf(1 to "what"),
        "Empty" to listOf(1 to "title", 2 to "text"),
        "SensorChip" to listOf(1 to "label"),
        "PartLevel" to listOf(0 to "label"),
        "ChargeChip" to listOf(1 to "text"),
        // Sin posición: en las actividades solo cuentan los que van con nombre.
        "IslandItem" to listOf(-1 to "title", -1 to "text", -1 to "value"),
    )
    private val enumFields = setOf("label", "hint", "title", "body")

    private class Token(val text: String, val isString: Boolean = false)

    /** Lo que se interpola (`$x`, `${...}`) se sustituye por un número: así encaja en las plantillas `{}`. */
    private const val HOLE = "7"

    fun of(file: File): List<String> = tokenize(file.readText()).let { calls(it) + enums(it) }

    private fun calls(t: List<Token>): List<String> = t.indices.flatMap { i ->
        val wanted = calls[t[i].text].takeIf { !t[i].isString }
        if (wanted == null || t.getOrNull(i + 1)?.text != "(" || t.getOrNull(i - 1)?.text == "fun") return@flatMap emptyList()
        arguments(t, i + 1).flatMapIndexed { pos, arg ->
            val named = arg.size > 2 && arg[1].text == "=" && arg[2].text != "="
            val visible = wanted.any { (p, name) -> if (named) arg[0].text == name else p == pos }
            if (visible) literals(arg) else emptyList()
        }
    }

    private fun enums(t: List<Token>): List<String> = t.indices.flatMap { i ->
        if (t[i].text != "enum" || t.getOrNull(i + 1)?.text != "class" || t.getOrNull(i + 3)?.text != "(") return@flatMap emptyList()
        val params = arguments(t, i + 3)
        val wanted = params.indices.filter { p ->
            params[p].zipWithNext().any { (a, b) -> a.text in enumFields && b.text == ":" }
        }
        val body = i + 3 + closing(t, i + 3) + 1
        if (wanted.isEmpty() || t.getOrNull(body)?.text != "{") return@flatMap emptyList()
        val found = mutableListOf<String>()
        var j = body + 1
        // Las entradas son `NOMBRE(...)` separadas por comas, hasta `;` o el cierre del enum.
        while (j < t.size && t[j].text != ";" && t[j].text != "}") {
            if (t.getOrNull(j + 1)?.text == "(") {
                val args = arguments(t, j + 1)
                wanted.forEach { p -> args.getOrNull(p)?.let { found += literals(it) } }
                j += closing(t, j + 1) + 2
            } else j++
        }
        found
    }

    /** Literales de un argumento, sin los que solo se comparan (`x == "algo"`). */
    private fun literals(arg: List<Token>): List<String> = arg.indices.filter { i ->
        val before = arg.getOrNull(i - 1)?.text
        val twoBefore = arg.getOrNull(i - 2)?.text
        val compared = (before == "=" && twoBefore in setOf("=", "!")) || arg.getOrNull(i + 1)?.text == "in" ||
            (before == "(" && twoBefore == "startsWith")
        arg[i].isString && !compared
    }.map { arg[it].text }

    /** Distancia desde el paréntesis de apertura [open] hasta el que lo cierra. */
    private fun closing(t: List<Token>, open: Int): Int {
        var depth = 0
        for (i in open until t.size) {
            if (t[i].isString) continue
            if (t[i].text in setOf("(", "[", "{")) depth++
            if (t[i].text in setOf(")", "]", "}") && --depth == 0) return i - open
        }
        return t.size - open
    }

    private fun arguments(t: List<Token>, open: Int): List<List<Token>> {
        val args = mutableListOf(mutableListOf<Token>())
        var depth = 0
        for (i in open + 1 until open + closing(t, open)) {
            val s = if (t[i].isString) "" else t[i].text
            if (s in setOf("(", "[", "{")) depth++
            if (s in setOf(")", "]", "}")) depth--
            if (s == "," && depth == 0) args += mutableListOf<Token>() else args.last() += t[i]
        }
        return args
    }

    private fun tokenize(src: String): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                c.isWhitespace() -> i++
                src.startsWith("//", i) -> i = src.indexOf('\n', i).takeIf { it >= 0 } ?: src.length
                src.startsWith("/*", i) -> i = src.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: src.length
                c == '"' -> {
                    val value = StringBuilder()
                    i = readString(src, i, value)
                    out += Token(value.toString(), isString = true)
                }
                c == '\'' -> i = src.indexOf('\'', i + if (src[i + 1] == '\\') 3 else 2) + 1
                c.isLetterOrDigit() || c == '_' -> {
                    val start = i
                    while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) i++
                    out += Token(src.substring(start, i))
                }
                else -> { out += Token(c.toString()); i++ }
            }
        }
        return joined(out)
    }

    /** Une las cadenas partidas en el código (`"uno " + "dos"`): en pantalla son un solo texto. */
    private fun joined(t: List<Token>): List<Token> {
        val out = mutableListOf<Token>()
        for (token in t) {
            if (token.isString && out.size >= 2 && out.last().text == "+" && out[out.size - 2].isString) {
                out.removeAt(out.lastIndex)
                out += Token(out.removeAt(out.lastIndex).text + token.text, isString = true)
            } else out += token
        }
        return out
    }

    /** Lee la cadena que empieza en [start] y devuelve la posición siguiente a su cierre. */
    private fun readString(src: String, start: Int, out: StringBuilder): Int {
        val raw = src.startsWith("\"\"\"", start)
        val quote = if (raw) "\"\"\"" else "\""
        var i = start + quote.length
        while (i < src.length && !src.startsWith(quote, i)) {
            val c = src[i]
            when {
                c == '\\' && !raw -> when (val e = src[i + 1]) {
                    'u' -> { out.append(src.substring(i + 2, i + 6).toInt(16).toChar()); i += 6 }
                    else -> { out.append(when (e) { 'n' -> '\n'; 't' -> '\t'; else -> e }); i += 2 }
                }
                src.startsWith("\${", i) -> { out.append(HOLE); i = skipBlock(src, i + 1) }
                c == '$' && src.getOrNull(i + 1)?.let { it.isLetter() || it == '_' } == true -> {
                    out.append(HOLE); i++
                    while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) i++
                }
                else -> { out.append(c); i++ }
            }
        }
        return i + quote.length
    }

    private fun skipBlock(src: String, open: Int): Int {
        var depth = 0
        var i = open
        while (i < src.length) {
            when (src[i]) {
                '"' -> { i = readString(src, i, StringBuilder()); continue }
                '{' -> depth++
                '}' -> if (--depth == 0) return i + 1
            }
            i++
        }
        return i
    }
}

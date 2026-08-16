package com.unanimo.party.game

/**
 * Normalización de palabras para comparar respuestas entre jugadores.
 *
 * La idea es que "Perro", "perro " y "perró" cuenten como la misma palabra,
 * sin llegar a ser tan agresivos como para juntar palabras distintas.
 * La "ñ" se conserva a propósito (año != ano).
 */
object Normalizer {

    private val ACCENTS = mapOf(
        'á' to 'a', 'à' to 'a', 'ä' to 'a', 'â' to 'a', 'ã' to 'a', 'å' to 'a',
        'é' to 'e', 'è' to 'e', 'ë' to 'e', 'ê' to 'e',
        'í' to 'i', 'ì' to 'i', 'ï' to 'i', 'î' to 'i',
        'ó' to 'o', 'ò' to 'o', 'ö' to 'o', 'ô' to 'o', 'õ' to 'o',
        'ú' to 'u', 'ù' to 'u', 'ü' to 'u', 'û' to 'u',
        'ç' to 'c'
    )

    /** Artículos que la gente suele escribir adelante sin querer. */
    private val LEADING_ARTICLES = listOf("el ", "la ", "los ", "las ", "un ", "una ", "unos ", "unas ")

    /**
     * Devuelve la clave con la que se comparan dos palabras.
     * Cadena vacía = la palabra no es válida (quedó sin letras).
     */
    fun key(raw: String, ignorePlurals: Boolean = true): String {
        val lower = raw.lowercase().trim()

        val sb = StringBuilder(lower.length)
        for (c in lower) {
            val mapped = ACCENTS[c] ?: c
            when {
                mapped.isLetterOrDigit() -> sb.append(mapped)
                mapped == ' ' || mapped == '-' || mapped == '_' -> sb.append(' ')
                // cualquier otro signo se descarta
            }
        }

        var s = sb.toString().replace(Regex(" +"), " ").trim()
        if (s.isEmpty()) return ""

        for (art in LEADING_ARTICLES) {
            if (s.startsWith(art) && s.length > art.length + 2) {
                s = s.removePrefix(art)
                break
            }
        }

        if (ignorePlurals) s = singular(s)
        return s
    }

    /**
     * Plural castellano simplificado. Se aplica igual en todos los dispositivos,
     * así que aunque el recorte no sea lingüísticamente perfecto, dos jugadores
     * que escriben la misma palabra siempre caen en la misma clave.
     */
    private fun singular(word: String): String {
        val parts = word.split(" ")
        return parts.joinToString(" ") { p ->
            when {
                p.length > 4 && p.endsWith("ces") -> p.dropLast(3) + "z"   // luces -> luz
                p.length > 4 && p.endsWith("es") -> p.dropLast(2)          // flores -> flor
                p.length > 3 && p.endsWith("s") && !p.endsWith("ss") -> p.dropLast(1)
                else -> p
            }
        }
    }

    /** Texto lindo para mostrar en la tabla de resultados. */
    fun display(raw: String): String {
        val t = raw.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) return t
        return t.lowercase().replaceFirstChar { it.uppercase() }
    }
}

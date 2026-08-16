package com.unanimo.party.game

/** Una fila de la tabla de resultados: una palabra y quiénes la escribieron. */
data class WordRow(
    val display: String,
    val key: String,
    val playerIds: List<Int>,
    val points: Int
)

data class RoundOutcome(
    val rows: List<WordRow>,
    /** puntos ganados en esta ronda por jugador */
    val gained: Map<Int, Int>
)

object Scoring {

    /**
     * Reglas (las clásicas del Unánimo):
     *  - Si una palabra la escribieron N jugadores (N >= 2), cada uno suma N puntos.
     *  - Si nadie más la escribió, no suma nada.
     *  - Las repeticiones dentro de la lista de un mismo jugador cuentan una sola vez.
     *
     * @param submissions palabras crudas tal cual las escribió cada jugador
     */
    fun score(
        submissions: Map<Int, List<String>>,
        ignorePlurals: Boolean = true
    ): RoundOutcome {
        // clave normalizada -> jugadores que la escribieron (sin duplicados internos)
        val byKey = LinkedHashMap<String, MutableList<Int>>()
        val displayByKey = HashMap<String, String>()

        for ((playerId, words) in submissions) {
            val seen = HashSet<String>()
            for (raw in words) {
                val k = Normalizer.key(raw, ignorePlurals)
                if (k.isEmpty() || !seen.add(k)) continue
                byKey.getOrPut(k) { mutableListOf() }.add(playerId)
                displayByKey.putIfAbsent(k, Normalizer.display(raw))
            }
        }

        val gained = HashMap<Int, Int>()
        for (id in submissions.keys) gained[id] = 0

        val rows = byKey.map { (key, ids) ->
            val n = ids.size
            val pts = if (n >= 2) n else 0
            if (pts > 0) ids.forEach { gained[it] = (gained[it] ?: 0) + pts }
            WordRow(
                display = displayByKey[key] ?: key,
                key = key,
                playerIds = ids.toList(),
                points = pts
            )
        }.sortedWith(compareByDescending<WordRow> { it.playerIds.size }.thenBy { it.display })

        return RoundOutcome(rows, gained)
    }
}

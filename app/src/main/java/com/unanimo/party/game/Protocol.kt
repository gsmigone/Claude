package com.unanimo.party.game

import org.json.JSONArray
import org.json.JSONObject

/**
 * Protocolo: JSON por línea sobre TCP. El anfitrión es la autoridad y manda
 * un snapshot completo del estado cada vez que algo cambia (son pocos datos
 * y así no hay que sincronizar diferencias).
 */
object Protocol {
    const val PORT = 47238
    const val SERVICE_TYPE = "_unanimo._tcp"
    const val PROTOCOL_VERSION = 1
    const val MAX_PLAYERS = 8

    // cliente -> anfitrión
    const val C_JOIN = "join"
    const val C_SUBMIT = "submit"
    const val C_START = "start"
    const val C_NEXT = "next"
    const val C_END = "end"
    const val C_CONFIG = "config"
    const val C_KICK = "kick"

    // anfitrión -> cliente
    const val S_WELCOME = "welcome"
    const val S_STATE = "state"
    const val S_ERROR = "error"

    fun join(name: String) = JSONObject()
        .put("t", C_JOIN)
        .put("v", PROTOCOL_VERSION)
        .put("name", name)

    fun submit(round: Int, words: List<String>) = JSONObject()
        .put("t", C_SUBMIT)
        .put("round", round)
        .put("words", JSONArray(words))

    fun simple(type: String) = JSONObject().put("t", type)

    fun config(seconds: Int, wordsPerPlayer: Int, ignorePlurals: Boolean) = JSONObject()
        .put("t", C_CONFIG)
        .put("seconds", seconds)
        .put("wpp", wordsPerPlayer)
        .put("plural", ignorePlurals)

    fun kick(playerId: Int) = JSONObject().put("t", C_KICK).put("id", playerId)

    fun welcome(playerId: Int) = JSONObject()
        .put("t", S_WELCOME)
        .put("v", PROTOCOL_VERSION)
        .put("id", playerId)

    fun error(msg: String) = JSONObject().put("t", S_ERROR).put("msg", msg)
}

enum class Phase { LOBBY, PLAYING, RESULTS, FINAL }

data class PlayerView(
    val id: Int,
    val name: String,
    val score: Int,
    val connected: Boolean,
    val submitted: Boolean,
    /** entró con la ronda ya empezada: juega a partir de la próxima */
    val waiting: Boolean
)

data class ResultsView(
    val round: Int,
    val topic: String,
    val rows: List<WordRow>,
    val gained: Map<Int, Int>
)

/** Lo que ve cualquier jugador (el anfitrión también). */
data class GameState(
    val phase: Phase = Phase.LOBBY,
    val round: Int = 0,
    val topic: String = "",
    val players: List<PlayerView> = emptyList(),
    val hostId: Int = 0,
    val roomName: String = "",
    val secondsTotal: Int = 60,
    val secondsLeft: Int = 0,
    val wordsPerPlayer: Int = 8,
    val ignorePlurals: Boolean = true,
    val results: ResultsView? = null
) {
    fun player(id: Int): PlayerView? = players.firstOrNull { it.id == id }

    companion object {

        fun toJson(s: GameState): JSONObject {
            val players = JSONArray()
            for (p in s.players) {
                players.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("name", p.name)
                        .put("score", p.score)
                        .put("conn", p.connected)
                        .put("sub", p.submitted)
                        .put("wait", p.waiting)
                )
            }

            val obj = JSONObject()
                .put("t", Protocol.S_STATE)
                .put("phase", s.phase.name)
                .put("round", s.round)
                .put("topic", s.topic)
                .put("players", players)
                .put("hostId", s.hostId)
                .put("room", s.roomName)
                .put("seconds", s.secondsTotal)
                .put("left", s.secondsLeft)
                .put("wpp", s.wordsPerPlayer)
                .put("plural", s.ignorePlurals)

            s.results?.let { r ->
                val rows = JSONArray()
                for (row in r.rows) {
                    rows.put(
                        JSONObject()
                            .put("w", row.display)
                            .put("ids", JSONArray(row.playerIds))
                            .put("pts", row.points)
                    )
                }
                val gained = JSONObject()
                for ((id, pts) in r.gained) gained.put(id.toString(), pts)
                obj.put(
                    "results",
                    JSONObject()
                        .put("round", r.round)
                        .put("topic", r.topic)
                        .put("rows", rows)
                        .put("gained", gained)
                )
            }
            return obj
        }

        fun fromJson(o: JSONObject): GameState {
            val players = mutableListOf<PlayerView>()
            val arr = o.optJSONArray("players") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                players.add(
                    PlayerView(
                        id = p.getInt("id"),
                        name = p.optString("name"),
                        score = p.optInt("score"),
                        connected = p.optBoolean("conn", true),
                        submitted = p.optBoolean("sub", false),
                        waiting = p.optBoolean("wait", false)
                    )
                )
            }

            var results: ResultsView? = null
            o.optJSONObject("results")?.let { r ->
                val rowsArr = r.optJSONArray("rows") ?: JSONArray()
                val rows = mutableListOf<WordRow>()
                for (i in 0 until rowsArr.length()) {
                    val row = rowsArr.getJSONObject(i)
                    val idsArr = row.optJSONArray("ids") ?: JSONArray()
                    val ids = (0 until idsArr.length()).map { idsArr.getInt(it) }
                    rows.add(
                        WordRow(
                            display = row.optString("w"),
                            key = row.optString("w"),
                            playerIds = ids,
                            points = row.optInt("pts")
                        )
                    )
                }
                val gained = HashMap<Int, Int>()
                r.optJSONObject("gained")?.let { g ->
                    val keys = g.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        gained[k.toInt()] = g.optInt(k)
                    }
                }
                results = ResultsView(
                    round = r.optInt("round"),
                    topic = r.optString("topic"),
                    rows = rows,
                    gained = gained
                )
            }

            return GameState(
                phase = runCatching { Phase.valueOf(o.optString("phase")) }.getOrDefault(Phase.LOBBY),
                round = o.optInt("round"),
                topic = o.optString("topic"),
                players = players,
                hostId = o.optInt("hostId"),
                roomName = o.optString("room"),
                secondsTotal = o.optInt("seconds", 60),
                secondsLeft = o.optInt("left"),
                wordsPerPlayer = o.optInt("wpp", 8),
                ignorePlurals = o.optBoolean("plural", true),
                results = results
            )
        }
    }
}

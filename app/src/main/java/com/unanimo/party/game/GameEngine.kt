package com.unanimo.party.game

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.random.Random

/**
 * Estado autoritativo de la partida. Vive solamente en el dispositivo del
 * anfitrión: los clientes reciben snapshots y mandan intenciones.
 *
 * Todos los métodos públicos son sincronizados porque los llaman los hilos
 * de red (uno por cliente) y el corutina del reloj.
 */
class GameEngine(
    hostName: String,
    val roomName: String,
    private val scope: CoroutineScope,
    private val random: Random = Random.Default,
    private val broadcast: (JSONObject) -> Unit,
    private val sendTo: (Int, JSONObject) -> Unit,
    private val disconnect: (Int) -> Unit = {}
) {

    private class P(
        val id: Int,
        var name: String,
        var score: Int = 0,
        var connected: Boolean = true,
        var submitted: Boolean = false,
        var waiting: Boolean = false,
        var words: List<String> = emptyList()
    )

    private val players = LinkedHashMap<Int, P>()
    private var nextId = 1
    val hostId: Int

    private var phase = Phase.LOBBY
    private var round = 0
    private var topic = ""
    private var secondsTotal = 60
    private var secondsLeft = 0
    private var wordsPerPlayer = 8
    private var ignorePlurals = true
    private var results: ResultsView? = null
    private val usedTopics = mutableSetOf<String>()
    private var timerJob: Job? = null

    init {
        hostId = nextId++
        players[hostId] = P(hostId, hostName.ifBlank { "Anfitrión" })
    }

    // ---------------------------------------------------------------- entrada

    /**
     * Suma (o recupera) un jugador. Si alguien vuelve a entrar con el mismo
     * nombre después de perder conexión, retoma su puntaje.
     * @return id del jugador, o -1 si la sala está llena.
     */
    @Synchronized
    fun addPlayer(rawName: String): Int {
        val name = sanitizeName(rawName)

        players.values.firstOrNull { !it.connected && it.name.equals(name, ignoreCase = true) }?.let {
            it.connected = true
            pushState()
            return it.id
        }

        if (players.values.count { it.connected } >= Protocol.MAX_PLAYERS) return -1

        val unique = uniqueName(name)
        val id = nextId++
        players[id] = P(
            id = id,
            name = unique,
            waiting = phase == Phase.PLAYING
        )
        pushState()
        return id
    }

    @Synchronized
    fun markDisconnected(id: Int) {
        val p = players[id] ?: return
        if (id == hostId) return
        p.connected = false
        if (phase == Phase.PLAYING) maybeFinishRound()
        pushState()
    }

    @Synchronized
    fun handle(playerId: Int, msg: JSONObject) {
        val p = players[playerId] ?: return
        when (msg.optString("t")) {
            Protocol.C_SUBMIT -> {
                if (phase != Phase.PLAYING || p.waiting) return
                if (msg.optInt("round", -1) != round) return
                val arr = msg.optJSONArray("words")
                val words = mutableListOf<String>()
                if (arr != null) {
                    for (i in 0 until minOf(arr.length(), wordsPerPlayer)) {
                        val w = arr.optString(i).trim()
                        if (w.isNotEmpty()) words.add(w)
                    }
                }
                p.words = words
                p.submitted = true
                pushState()
                maybeFinishRound()
            }

            Protocol.C_START -> {
                if (playerId != hostId) return
                if (phase == Phase.PLAYING) return
                startRound()
            }

            Protocol.C_NEXT -> {
                if (playerId != hostId) return
                when (phase) {
                    Phase.RESULTS -> startRound()
                    Phase.FINAL -> resetMatch()
                    else -> Unit
                }
            }

            Protocol.C_END -> {
                if (playerId != hostId) return
                timerJob?.cancel()
                phase = Phase.FINAL
                pushState()
            }

            Protocol.C_CONFIG -> {
                if (playerId != hostId || phase == Phase.PLAYING) return
                secondsTotal = msg.optInt("seconds", secondsTotal).coerceIn(20, 300)
                wordsPerPlayer = msg.optInt("wpp", wordsPerPlayer).coerceIn(3, 12)
                ignorePlurals = msg.optBoolean("plural", ignorePlurals)
                pushState()
            }

            Protocol.C_KICK -> {
                if (playerId != hostId) return
                val target = msg.optInt("id", -1)
                if (target == hostId || target == -1) return
                players.remove(target)
                disconnect(target)
                if (phase == Phase.PLAYING) maybeFinishRound()
                pushState()
            }
        }
    }

    // ------------------------------------------------------------------ rondas

    private fun startRound() {
        timerJob?.cancel()
        round += 1
        topic = Topics.next(usedTopics, random)
        results = null
        for (p in players.values) {
            p.submitted = false
            p.words = emptyList()
            p.waiting = false
        }
        phase = Phase.PLAYING
        secondsLeft = secondsTotal
        pushState()

        timerJob = scope.launch {
            while (isActive && secondsLeft > 0) {
                delay(1000)
                synchronized(this@GameEngine) {
                    if (phase != Phase.PLAYING) return@launch
                    secondsLeft -= 1
                    pushState()
                    if (secondsLeft <= 0) finishRound()
                }
            }
        }
    }

    /** Cierra la ronda cuando ya contestaron todos los que estaban jugando. */
    private fun maybeFinishRound() {
        if (phase != Phase.PLAYING) return
        val active = players.values.filter { it.connected && !it.waiting }
        if (active.isNotEmpty() && active.all { it.submitted }) finishRound()
    }

    private fun finishRound() {
        timerJob?.cancel()
        timerJob = null

        val submissions = players.values
            .filter { !it.waiting && it.submitted }
            .associate { it.id to it.words }

        val outcome = Scoring.score(submissions, ignorePlurals)
        for ((id, pts) in outcome.gained) players[id]?.let { it.score += pts }

        results = ResultsView(round, topic, outcome.rows, outcome.gained)
        phase = Phase.RESULTS
        secondsLeft = 0
        pushState()
    }

    private fun resetMatch() {
        timerJob?.cancel()
        round = 0
        topic = ""
        results = null
        usedTopics.clear()
        for (p in players.values) {
            p.score = 0
            p.submitted = false
            p.words = emptyList()
            p.waiting = false
        }
        phase = Phase.LOBBY
        pushState()
    }

    // ------------------------------------------------------------------ estado

    @Synchronized
    fun snapshot(): GameState = GameState(
        phase = phase,
        round = round,
        topic = topic,
        players = players.values.map {
            PlayerView(it.id, it.name, it.score, it.connected, it.submitted, it.waiting)
        },
        hostId = hostId,
        roomName = roomName,
        secondsTotal = secondsTotal,
        secondsLeft = secondsLeft,
        wordsPerPlayer = wordsPerPlayer,
        ignorePlurals = ignorePlurals,
        results = results
    )

    fun sendWelcome(playerId: Int) {
        sendTo(playerId, Protocol.welcome(playerId))
        sendTo(playerId, GameState.toJson(snapshot()))
    }

    private fun pushState() {
        broadcast(GameState.toJson(snapshot()))
    }

    @Synchronized
    fun stop() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun sanitizeName(raw: String): String {
        val n = raw.trim().replace(Regex("\\s+"), " ").take(16)
        return n.ifBlank { "Jugador" }
    }

    private fun uniqueName(name: String): String {
        if (players.values.none { it.name.equals(name, ignoreCase = true) }) return name
        var i = 2
        while (players.values.any { it.name.equals("$name $i", ignoreCase = true) }) i++
        return "$name $i"
    }
}

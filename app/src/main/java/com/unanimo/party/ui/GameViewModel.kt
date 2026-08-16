package com.unanimo.party.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.unanimo.party.game.GameState
import com.unanimo.party.game.Phase
import com.unanimo.party.game.Protocol
import com.unanimo.party.net.ClientTransport
import com.unanimo.party.net.Discovery
import com.unanimo.party.net.FoundRoom
import com.unanimo.party.net.HostServer
import com.unanimo.party.net.NetEvent
import com.unanimo.party.net.NetUtils
import com.unanimo.party.net.Transport
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

class GameViewModel(app: Application) : AndroidViewModel(app) {

    enum class Screen { HOME, CONNECTING, GAME }

    data class Ui(
        val screen: Screen = Screen.HOME,
        val myId: Int = -1,
        val isHost: Boolean = false,
        val hostIp: String? = null,
        val state: GameState = GameState(),
        val error: String? = null,
        val connecting: String = ""
    ) {
        val me get() = state.player(myId)
        val iAmHost get() = isHost && myId == state.hostId
    }

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui.asStateFlow()

    /** Lo que estoy escribiendo en la ronda actual. */
    val myWords = mutableStateListOf<String>()
    private var wordsForRound = -1

    private val prefs = app.getSharedPreferences("unanimo", Context.MODE_PRIVATE)

    private val discovery = Discovery(app)
    val rooms: StateFlow<List<FoundRoom>> = discovery.rooms

    private var server: HostServer? = null
    private var transport: Transport? = null
    private var pump: Job? = null

    /** Último nombre usado, para no tener que escribirlo cada vez. */
    fun lastName(): String = prefs.getString("name", "") ?: ""

    private fun rememberName(name: String) {
        prefs.edit().putString("name", name.trim()).apply()
    }

    // ------------------------------------------------------------- descubrir

    fun startScanning() = discovery.startDiscovery()
    fun stopScanning() = discovery.stopDiscovery()

    // ------------------------------------------------------------- conexión

    fun hostGame(playerName: String, roomName: String) {
        if (server != null) return
        rememberName(playerName)
        val room = roomName.trim().ifBlank { "Sala de ${playerName.trim().ifBlank { "Unánimo" }}" }
        val srv = HostServer(playerName, room)
        server = srv

        _ui.value = Ui(
            screen = Screen.CONNECTING,
            isHost = true,
            hostIp = NetUtils.localIpv4(),
            connecting = "Abriendo la sala…"
        )

        viewModelScope.launch {
            srv.events.collect { ev ->
                when (ev) {
                    is NetEvent.Connected -> {
                        discovery.register(room)
                        _ui.value = _ui.value.copy(screen = Screen.GAME)
                    }
                    is NetEvent.Failed -> {
                        _ui.value = _ui.value.copy(
                            screen = Screen.HOME,
                            error = "No se pudo abrir la sala: ${ev.reason}"
                        )
                        leave()
                    }
                    is NetEvent.Closed -> Unit
                }
            }
        }

        srv.start()
        attach(srv.localTransport)
    }

    fun joinGame(playerName: String, hostAddress: String) {
        if (transport != null) return
        rememberName(playerName)
        val address = hostAddress.trim()
        if (address.isEmpty()) {
            _ui.value = _ui.value.copy(error = "Escribí la IP del anfitrión.")
            return
        }

        val client = ClientTransport(address, Protocol.PORT, playerName)
        _ui.value = Ui(
            screen = Screen.CONNECTING,
            isHost = false,
            connecting = "Conectando con $address…"
        )

        viewModelScope.launch {
            client.events.collect { ev ->
                when (ev) {
                    is NetEvent.Connected ->
                        _ui.value = _ui.value.copy(screen = Screen.GAME)
                    is NetEvent.Failed -> {
                        _ui.value = Ui(screen = Screen.HOME, error = ev.reason)
                        cleanup()
                    }
                    is NetEvent.Closed -> {
                        _ui.value = Ui(screen = Screen.HOME, error = ev.reason)
                        cleanup()
                    }
                }
            }
        }

        attach(client)
        client.connect()
    }

    private fun attach(t: Transport) {
        transport = t
        pump?.cancel()
        pump = viewModelScope.launch {
            t.incoming.collect { msg -> onMessage(msg) }
        }
    }

    private fun onMessage(msg: JSONObject) {
        when (msg.optString("t")) {
            Protocol.S_WELCOME ->
                _ui.value = _ui.value.copy(myId = msg.optInt("id", -1), screen = Screen.GAME)

            Protocol.S_STATE -> {
                val state = GameState.fromJson(msg)
                if (state.phase == Phase.PLAYING && state.round != wordsForRound) {
                    wordsForRound = state.round
                    myWords.clear()
                    repeat(state.wordsPerPlayer) { myWords.add("") }
                }
                _ui.value = _ui.value.copy(state = state, screen = Screen.GAME)
            }

            Protocol.S_ERROR ->
                _ui.value = _ui.value.copy(error = msg.optString("msg"), screen = Screen.HOME)
        }
    }

    // ------------------------------------------------------------- acciones

    fun setWord(index: Int, value: String) {
        while (myWords.size <= index) myWords.add("")
        myWords[index] = value.take(24)
    }

    fun submit() {
        val state = _ui.value.state
        transport?.send(Protocol.submit(state.round, myWords.toList()))
    }

    fun startRound() = transport?.send(Protocol.simple(Protocol.C_START))
    fun nextRound() = transport?.send(Protocol.simple(Protocol.C_NEXT))
    fun endGame() = transport?.send(Protocol.simple(Protocol.C_END))
    fun kick(playerId: Int) = transport?.send(Protocol.kick(playerId))

    fun configure(seconds: Int, wordsPerPlayer: Int, ignorePlurals: Boolean) =
        transport?.send(Protocol.config(seconds, wordsPerPlayer, ignorePlurals))

    fun dismissError() {
        _ui.value = _ui.value.copy(error = null)
    }

    fun leave() {
        cleanup()
        _ui.value = Ui(screen = Screen.HOME, error = _ui.value.error)
    }

    private fun cleanup() {
        pump?.cancel()
        pump = null
        transport?.close()
        transport = null
        server?.stop()
        server = null
        discovery.unregister()
        myWords.clear()
        wordsForRound = -1
    }

    override fun onCleared() {
        cleanup()
        discovery.shutdown()
        super.onCleared()
    }
}

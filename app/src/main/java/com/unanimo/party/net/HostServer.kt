package com.unanimo.party.net

import com.unanimo.party.game.GameEngine
import com.unanimo.party.game.Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * Servidor de la sala. Corre en el teléfono del anfitrión: acepta conexiones
 * TCP, les pasa los mensajes al [GameEngine] y reparte los snapshots.
 */
class HostServer(
    private val hostName: String,
    val roomName: String
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Client(
        val socket: Socket,
        val writer: BufferedWriter,
        val outbox: Channel<String>,
        var playerId: Int = -1
    )

    private val clients = ConcurrentHashMap<Int, Client>()
    private var serverSocket: ServerSocket? = null

    private val _events = MutableSharedFlow<NetEvent>(replay = 1, extraBufferCapacity = 8)
    val events: Flow<NetEvent> = _events

    /** Mensajes del jugador local (el anfitrión) hacia el motor. */
    private val localInbox = Channel<JSONObject>(Channel.UNLIMITED)

    val engine = GameEngine(
        hostName = hostName,
        roomName = roomName,
        scope = scope,
        broadcast = { msg -> broadcast(msg) },
        sendTo = { id, msg -> sendTo(id, msg) },
        disconnect = { id -> closeClientOf(id) }
    )

    /** Transporte del jugador local: no pasa por la red. */
    val localTransport: Transport = object : Transport {
        override val incoming: Flow<JSONObject> = localInbox.consumeAsFlow()
        override fun send(msg: JSONObject) {
            engine.handle(engine.hostId, msg)
        }
        override fun close() = Unit
    }

    val hostId: Int get() = engine.hostId

    fun start(port: Int = Protocol.PORT): Job = scope.launch {
        try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(port))
            serverSocket = ss
            _events.tryEmit(NetEvent.Connected)

            // el anfitrión ya está adentro: mandale el estado inicial
            engine.sendWelcome(engine.hostId)

            while (isActive) {
                val socket = try {
                    ss.accept()
                } catch (e: IOException) {
                    break
                }
                handleClient(socket)
            }
        } catch (e: IOException) {
            _events.tryEmit(NetEvent.Failed(e.message ?: "No se pudo abrir la sala"))
        }
    }

    private fun handleClient(socket: Socket) {
        scope.launch {
            socket.tcpNoDelay = true
            val reader: BufferedReader
            val writer: BufferedWriter
            try {
                reader = socket.getInputStream().bufferedReader()
                writer = socket.getOutputStream().bufferedWriter()
            } catch (e: IOException) {
                runCatching { socket.close() }
                return@launch
            }

            val client = Client(socket, writer, Channel(Channel.UNLIMITED))
            val writerJob = launch { pumpOutbox(client) }

            try {
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    val msg = runCatching { JSONObject(line) }.getOrNull() ?: continue

                    if (client.playerId < 0) {
                        if (msg.optString("t") != Protocol.C_JOIN) continue
                        val id = engine.addPlayer(msg.optString("name"))
                        if (id < 0) {
                            client.outbox.trySend(Protocol.error("La sala está llena (8 jugadores).").toString())
                            break
                        }
                        client.playerId = id
                        clients[id] = client
                        engine.sendWelcome(id)
                    } else {
                        engine.handle(client.playerId, msg)
                    }
                }
            } catch (e: IOException) {
                // se cortó la conexión; se limpia abajo
            } finally {
                writerJob.cancel()
                client.outbox.close()
                runCatching { socket.close() }
                if (client.playerId >= 0) {
                    clients.remove(client.playerId, client)
                    engine.markDisconnected(client.playerId)
                }
            }
        }
    }

    private suspend fun pumpOutbox(client: Client) {
        try {
            for (line in client.outbox) {
                client.writer.write(line)
                client.writer.write("\n")
                client.writer.flush()
            }
        } catch (e: IOException) {
            runCatching { client.socket.close() }
        }
    }

    /**
     * Encola para todos. Nunca bloquea al motor: cada cliente tiene su propia
     * cola y su corutina de escritura.
     */
    private fun broadcast(msg: JSONObject) {
        val line = msg.toString()
        for (c in clients.values) c.outbox.trySend(line)
        if (msg.optString("t") != Protocol.S_WELCOME) localInbox.trySend(msg)
    }

    private fun sendTo(playerId: Int, msg: JSONObject) {
        if (playerId == engine.hostId) {
            localInbox.trySend(msg)
            return
        }
        clients[playerId]?.outbox?.trySend(msg.toString())
    }

    private fun closeClientOf(playerId: Int) {
        clients.remove(playerId)?.let { runCatching { it.socket.close() } }
    }

    fun stop() {
        engine.stop()
        runCatching { serverSocket?.close() }
        for (c in clients.values) runCatching { c.socket.close() }
        clients.clear()
        scope.cancel()
    }
}

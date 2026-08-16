package com.unanimo.party.net

import com.unanimo.party.game.Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Conexión de un jugador invitado con el teléfono anfitrión. */
class ClientTransport(
    private val host: String,
    private val port: Int = Protocol.PORT,
    private val playerName: String
) : Transport {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inbox = Channel<JSONObject>(Channel.UNLIMITED)
    private val outbox = Channel<String>(Channel.UNLIMITED)
    private var socket: Socket? = null
    private var closed = false

    private val _events = MutableSharedFlow<NetEvent>(replay = 1, extraBufferCapacity = 8)
    val events: Flow<NetEvent> = _events

    override val incoming: Flow<JSONObject> = inbox.consumeAsFlow()

    fun connect() {
        scope.launch {
            val s = Socket()
            try {
                withContext(Dispatchers.IO) {
                    s.connect(InetSocketAddress(host, port), 8000)
                }
                s.tcpNoDelay = true
                s.keepAlive = true
                socket = s
                _events.tryEmit(NetEvent.Connected)
            } catch (e: Exception) {
                _events.tryEmit(NetEvent.Failed(friendly(e)))
                runCatching { s.close() }
                return@launch
            }

            val writer = s.getOutputStream().bufferedWriter()
            val reader = s.getInputStream().bufferedReader()

            val writerJob = launch {
                try {
                    for (line in outbox) {
                        writer.write(line)
                        writer.write("\n")
                        writer.flush()
                    }
                } catch (e: IOException) {
                    runCatching { s.close() }
                }
            }

            // presentarse apenas se abre la conexión
            outbox.trySend(Protocol.join(playerName).toString())

            try {
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    runCatching { JSONObject(line) }.getOrNull()?.let { inbox.trySend(it) }
                }
                if (!closed) _events.tryEmit(NetEvent.Closed("El anfitrión cerró la sala."))
            } catch (e: IOException) {
                if (!closed) _events.tryEmit(NetEvent.Closed("Se cortó la conexión con el anfitrión."))
            } finally {
                writerJob.cancel()
                runCatching { s.close() }
            }
        }
    }

    override fun send(msg: JSONObject) {
        outbox.trySend(msg.toString())
    }

    override fun close() {
        closed = true
        outbox.close()
        runCatching { socket?.close() }
        scope.cancel()
    }

    private fun friendly(e: Exception): String = when (e) {
        is java.net.SocketTimeoutException -> "No responde. ¿Están los dos en la misma red WiFi?"
        is java.net.ConnectException -> "No se pudo conectar. Revisá la IP y que la sala esté abierta."
        is java.net.UnknownHostException -> "Dirección inválida."
        else -> e.message ?: "No se pudo conectar."
    }
}

package com.unanimo.party

import com.unanimo.party.game.GameState
import com.unanimo.party.game.Phase
import com.unanimo.party.game.Protocol
import com.unanimo.party.net.ClientTransport
import com.unanimo.party.net.HostServer
import com.unanimo.party.net.Transport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout

/**
 * Partida completa de punta a punta: un anfitrión y dos invitados hablando
 * por sockets reales (localhost), igual que dos celulares en el mismo WiFi.
 */
class NetworkIntegrationTest {

    /** Ningún test de red puede colgar el build. */
    @get:Rule
    val timeout: Timeout = Timeout.seconds(90)

    private class Watcher(scope: CoroutineScope, transport: Transport) {
        @Volatile var myId: Int = -1
        @Volatile var state: GameState? = null

        init {
            scope.launch {
                transport.incoming.collect { msg ->
                    when (msg.optString("t")) {
                        Protocol.S_WELCOME -> myId = msg.optInt("id", -1)
                        Protocol.S_STATE -> state = GameState.fromJson(msg)
                    }
                }
            }
        }
    }

    private suspend fun await(what: String, timeoutMs: Long = 10_000, cond: () -> Boolean) {
        try {
            withTimeout(timeoutMs) { while (!cond()) delay(20) }
        } catch (e: Exception) {
            throw AssertionError("Timeout esperando: $what")
        }
    }

    @Test
    fun `tres jugadores juegan una ronda por la red`() = runBlocking {
        val port = 47931
        val watchers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val server = HostServer("Ana", "Sala de prueba")
        server.start(port)

        val host = Watcher(watchers, server.localTransport)
        val bobT = ClientTransport("127.0.0.1", port, "Bob")
        val camiT = ClientTransport("127.0.0.1", port, "Cami")

        try {
            await("estado inicial del anfitrión") { host.state != null }

            val bob = Watcher(watchers, bobT).also { bobT.connect() }
            val cami = Watcher(watchers, camiT).also { camiT.connect() }

            await("que entren los tres") { host.state?.players?.size == 3 }
            await("que Bob reciba su id") { bob.myId > 0 && bob.state != null }
            await("que Cami reciba su id") { cami.myId > 0 && cami.state != null }
            assertEquals(setOf("Ana", "Bob", "Cami"), host.state!!.players.map { it.name }.toSet())

            // el anfitrión arranca la ronda
            server.localTransport.send(Protocol.simple(Protocol.C_START))
            await("que empiece la ronda en todos") {
                listOf(host.state, bob.state, cami.state).all { it?.phase == Phase.PLAYING }
            }
            val round = host.state!!.round
            assertTrue(host.state!!.topic.isNotBlank())
            assertEquals(round, bob.state!!.round)

            // un invitado no puede arrancar ni cortar la ronda
            bobT.send(Protocol.simple(Protocol.C_END))
            delay(200)
            assertEquals(Phase.PLAYING, host.state!!.phase)

            server.localTransport.send(Protocol.submit(round, listOf("gato", "perro", "loro")))
            bobT.send(Protocol.submit(round, listOf("Gato", "perros", "pez")))
            await("que se vea que Bob ya entregó") {
                host.state!!.players.first { it.name == "Bob" }.submitted
            }

            camiT.send(Protocol.submit(round, listOf("gato", "tortuga")))

            await("los resultados") {
                listOf(host.state, bob.state, cami.state).all { it?.phase == Phase.RESULTS }
            }

            val s = bob.state!!
            fun score(name: String) = s.players.first { it.name == name }.score

            // gato: los tres -> 3 puntos cada uno
            // perro/perros: Ana y Bob -> 2 puntos cada uno
            assertEquals(5, score("Ana"))
            assertEquals(5, score("Bob"))
            assertEquals(3, score("Cami"))

            val gato = s.results!!.rows.first { it.display.equals("gato", ignoreCase = true) }
            assertEquals(3, gato.points)
            assertEquals(3, gato.playerIds.size)

            // si se va un jugador, el resto sigue jugando
            camiT.close()
            await("que el anfitrión vea la desconexión") {
                host.state!!.players.first { it.name == "Cami" }.connected.not()
            }
        } finally {
            bobT.close()
            camiT.close()
            server.stop()
            watchers.cancel()
        }
    }

    @Test
    fun `la sala no deja entrar a un noveno jugador`() = runBlocking {
        val port = 47932
        val watchers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val server = HostServer("Ana", "Sala llena")
        server.start(port)
        val host = Watcher(watchers, server.localTransport)
        val clients = mutableListOf<ClientTransport>()

        try {
            await("estado inicial") { host.state != null }

            repeat(7) { i ->
                val c = ClientTransport("127.0.0.1", port, "J$i")
                clients.add(c)
                c.connect()
                await("que entre J$i") { host.state!!.players.size == i + 2 }
            }

            val extra = ClientTransport("127.0.0.1", port, "Noveno")
            clients.add(extra)
            extra.connect()
            delay(1000)

            assertEquals(8, host.state!!.players.size)
            assertTrue(host.state!!.players.none { it.name == "Noveno" })
        } finally {
            clients.forEach { it.close() }
            server.stop()
            watchers.cancel()
        }
    }
}

package com.unanimo.party

import com.unanimo.party.game.GameEngine
import com.unanimo.party.game.GameState
import com.unanimo.party.game.Phase
import com.unanimo.party.game.Protocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameEngineTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private fun engine(): Pair<GameEngine, MutableList<JSONObject>> {
        val sent = mutableListOf<JSONObject>()
        val e = GameEngine(
            hostName = "Ana",
            roomName = "Sala",
            scope = scope,
            random = Random(7),
            broadcast = { sent.add(it) },
            sendTo = { _, msg -> sent.add(msg) }
        )
        return e to sent
    }

    private fun last(sent: List<JSONObject>): GameState =
        GameState.fromJson(sent.last { it.optString("t") == Protocol.S_STATE })

    @Test
    fun `arranca en lobby con el anfitrion adentro`() {
        val (e, _) = engine()
        val s = e.snapshot()
        assertEquals(Phase.LOBBY, s.phase)
        assertEquals(1, s.players.size)
        assertEquals(e.hostId, s.hostId)
    }

    @Test
    fun `la sala se llena en 8`() {
        val (e, _) = engine()
        repeat(7) { assertTrue(e.addPlayer("J$it") > 0) }
        assertEquals(-1, e.addPlayer("Noveno"))
    }

    @Test
    fun `nombres repetidos se desambiguan`() {
        val (e, _) = engine()
        val id = e.addPlayer("Ana")
        assertEquals("Ana 2", e.snapshot().player(id)?.name)
    }

    @Test
    fun `ronda completa suma puntos y pasa a resultados`() {
        val (e, sent) = engine()
        val bob = e.addPlayer("Bob")

        e.handle(e.hostId, Protocol.simple(Protocol.C_START))
        assertEquals(Phase.PLAYING, e.snapshot().phase)
        assertTrue(e.snapshot().topic.isNotBlank())

        val round = e.snapshot().round
        e.handle(e.hostId, Protocol.submit(round, listOf("gato", "perro")))
        assertEquals(Phase.PLAYING, e.snapshot().phase)
        e.handle(bob, Protocol.submit(round, listOf("gato", "loro")))

        val s = last(sent)
        assertEquals(Phase.RESULTS, s.phase)
        assertNotNull(s.results)
        assertEquals(2, s.player(e.hostId)?.score)
        assertEquals(2, s.player(bob)?.score)
        assertEquals(1, s.results!!.rows.count { it.points > 0 })
    }

    @Test
    fun `solo el anfitrion controla la partida`() {
        val (e, _) = engine()
        val bob = e.addPlayer("Bob")
        e.handle(bob, Protocol.simple(Protocol.C_START))
        assertEquals(Phase.LOBBY, e.snapshot().phase)
    }

    @Test
    fun `el que entra tarde juega la ronda siguiente`() {
        val (e, _) = engine()
        e.handle(e.hostId, Protocol.simple(Protocol.C_START))
        val tarde = e.addPlayer("Tarde")
        assertTrue(e.snapshot().player(tarde)!!.waiting)

        // el anfitrión es el único activo: al enviar, cierra la ronda
        e.handle(e.hostId, Protocol.submit(e.snapshot().round, listOf("sol")))
        assertEquals(Phase.RESULTS, e.snapshot().phase)

        e.handle(e.hostId, Protocol.simple(Protocol.C_NEXT))
        assertEquals(Phase.PLAYING, e.snapshot().phase)
        assertTrue(!e.snapshot().player(tarde)!!.waiting)
    }

    @Test
    fun `un jugador desconectado no traba la ronda`() {
        val (e, _) = engine()
        val bob = e.addPlayer("Bob")
        e.handle(e.hostId, Protocol.simple(Protocol.C_START))
        e.handle(e.hostId, Protocol.submit(e.snapshot().round, listOf("sol")))
        assertEquals(Phase.PLAYING, e.snapshot().phase)

        e.markDisconnected(bob)
        assertEquals(Phase.RESULTS, e.snapshot().phase)
    }

    @Test
    fun `la config del anfitrion se aplica`() {
        val (e, _) = engine()
        e.handle(e.hostId, Protocol.config(90, 6, false))
        val s = e.snapshot()
        assertEquals(90, s.secondsTotal)
        assertEquals(6, s.wordsPerPlayer)
        assertTrue(!s.ignorePlurals)
    }

    @Test
    fun `terminar y volver a jugar resetea los puntajes`() {
        val (e, _) = engine()
        val bob = e.addPlayer("Bob")
        e.handle(e.hostId, Protocol.simple(Protocol.C_START))
        val r = e.snapshot().round
        e.handle(e.hostId, Protocol.submit(r, listOf("gato")))
        e.handle(bob, Protocol.submit(r, listOf("gato")))
        assertTrue(e.snapshot().player(bob)!!.score > 0)

        e.handle(e.hostId, Protocol.simple(Protocol.C_END))
        assertEquals(Phase.FINAL, e.snapshot().phase)

        e.handle(e.hostId, Protocol.simple(Protocol.C_NEXT))
        val s = e.snapshot()
        assertEquals(Phase.LOBBY, s.phase)
        assertEquals(0, s.round)
        assertTrue(s.players.all { it.score == 0 })
    }

    @Test
    fun `el snapshot va y vuelve de json sin perder nada`() {
        val (e, _) = engine()
        val bob = e.addPlayer("Bob")
        e.handle(e.hostId, Protocol.simple(Protocol.C_START))
        val r = e.snapshot().round
        e.handle(e.hostId, Protocol.submit(r, listOf("gato", "perro")))
        e.handle(bob, Protocol.submit(r, listOf("gato")))

        val original = e.snapshot()
        val roundTrip = GameState.fromJson(GameState.toJson(original))
        assertEquals(original.phase, roundTrip.phase)
        assertEquals(original.round, roundTrip.round)
        assertEquals(original.topic, roundTrip.topic)
        assertEquals(original.players, roundTrip.players)
        assertEquals(original.results!!.rows.size, roundTrip.results!!.rows.size)
        assertEquals(original.results!!.gained, roundTrip.results!!.gained)
    }
}

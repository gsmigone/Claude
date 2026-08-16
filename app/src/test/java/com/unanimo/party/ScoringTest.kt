package com.unanimo.party

import com.unanimo.party.game.Normalizer
import com.unanimo.party.game.Scoring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NormalizerTest {

    @Test
    fun `ignora mayusculas espacios y acentos`() {
        assertEquals(Normalizer.key("Perro"), Normalizer.key("  perró "))
        assertEquals(Normalizer.key("Árbol"), Normalizer.key("arbol"))
    }

    @Test
    fun `la enie se conserva`() {
        assertTrue(Normalizer.key("año") != Normalizer.key("ano"))
    }

    @Test
    fun `plurales opcionales`() {
        assertEquals(Normalizer.key("perros", true), Normalizer.key("perro", true))
        assertTrue(Normalizer.key("perros", false) != Normalizer.key("perro", false))
        assertEquals(Normalizer.key("luces", true), Normalizer.key("luz", true))
    }

    @Test
    fun `saca articulos y signos`() {
        assertEquals(Normalizer.key("la heladera"), Normalizer.key("heladera!"))
    }

    @Test
    fun `palabra sin letras es invalida`() {
        assertEquals("", Normalizer.key("!!!"))
        assertEquals("", Normalizer.key("   "))
    }
}

class ScoringTest {

    @Test
    fun `cada palabra vale la cantidad de jugadores que la escribieron`() {
        val out = Scoring.score(
            mapOf(
                1 to listOf("gato", "perro", "loro"),
                2 to listOf("gato", "perro", "pez"),
                3 to listOf("gato", "vaca")
            )
        )

        // gato la escribieron 3 -> 3 puntos a cada uno
        // perro la escribieron 2 -> 2 puntos a cada uno
        assertEquals(5, out.gained[1])
        assertEquals(5, out.gained[2])
        assertEquals(3, out.gained[3])

        val gato = out.rows.first { it.display.equals("gato", ignoreCase = true) }
        assertEquals(3, gato.points)
        assertEquals(listOf(1, 2, 3), gato.playerIds)
    }

    @Test
    fun `palabra unica no suma`() {
        val out = Scoring.score(mapOf(1 to listOf("murcielago"), 2 to listOf("jirafa")))
        assertEquals(0, out.gained[1])
        assertEquals(0, out.gained[2])
        assertTrue(out.rows.all { it.points == 0 })
    }

    @Test
    fun `repetir la misma palabra no duplica puntos`() {
        val out = Scoring.score(
            mapOf(
                1 to listOf("gato", "GATO", "gato "),
                2 to listOf("gato")
            )
        )
        assertEquals(2, out.gained[1])
        assertEquals(2, out.gained[2])
        assertEquals(1, out.rows.size)
    }

    @Test
    fun `palabras vacias se descartan`() {
        val out = Scoring.score(mapOf(1 to listOf("", "  ", "sol"), 2 to listOf("sol", "")))
        assertEquals(1, out.rows.size)
        assertEquals(2, out.gained[1])
    }

    @Test
    fun `ordena primero las mas repetidas`() {
        val out = Scoring.score(
            mapOf(
                1 to listOf("uno", "dos"),
                2 to listOf("uno", "dos"),
                3 to listOf("uno")
            )
        )
        assertEquals("Uno", out.rows.first().display)
    }
}

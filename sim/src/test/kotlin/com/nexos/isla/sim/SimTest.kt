package com.nexos.isla.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class Fixed(private val action: Action) : Brain {
    override fun decide(g: Game): Action = action
}

class SimTest {

    @Test
    fun mapa_es_determinista() {
        val a = generateIsland(7)
        val b = generateIsland(7)
        for (y in 0 until SIZE) {
            assertTrue(a[y].contentEquals(b[y]))
        }
    }

    @Test
    fun mapa_tiene_agua_bosque_e_inicio_util() {
        val map = generateIsland(7)
        val flat = map.flatMap { it.asList() }
        assertTrue(flat.contains(Tile.WATER))
        assertTrue(flat.count { it == Tile.FOREST } >= 6)
        val start = findStart(map)
        assertTrue(map[start.y][start.x] != Tile.WATER)
    }

    @Test
    fun cerebro_sobrevive_10_dias() {
        val g = Game(seed = 7)
        repeat(10 * DAY_TICKS) { g.tick() }
        assertTrue("log: ${g.log.takeLast(3)}", g.alive)
        assertEquals(11, g.day)
        assertTrue("refugio=${g.shelter}", g.shelter >= 1)
        assertTrue("descubierto=${g.discovered.size}", g.discovered.size > 9)
        assertTrue(g.log.size in 2..LOG_MAX)
    }

    @Test
    fun cerebro_sobrevive_en_varias_semillas() {
        for (seed in listOf(1L, 13L, 42L, 99L, 1234L)) {
            val g = Game(seed = seed)
            repeat(5 * DAY_TICKS) { g.tick() }
            assertTrue("semilla $seed murió: ${g.cause}", g.alive)
        }
    }

    @Test
    fun sin_comer_muere_de_inanicion() {
        val g = Game(seed = 7, brain = Fixed(Action.REST))
        repeat(200) { g.tick() }
        assertFalse(g.alive)
        assertEquals("inanición", g.cause)
    }

    @Test
    fun comer_restaura_saciedad() {
        val g = Game(seed = 7, brain = Fixed(Action.EAT))
        g.food = 2
        g.satiety = 10
        g.tick()
        assertEquals(1, g.food)
        // +30 de comer, -2 del paso del tiempo (08:00 de día).
        assertEquals(38, g.satiety)
    }

    @Test
    fun dormir_de_noche_recupera_energia() {
        val g = Game(seed = 7, brain = Fixed(Action.SLEEP))
        g.hour = 22
        g.energy = 0
        g.tick()
        assertEquals(25, g.energy)
    }

    @Test
    fun despierto_de_noche_gasta_mas_energia() {
        val sinRefugio = Game(seed = 7, brain = Fixed(Action.REST))
        sinRefugio.hour = 22
        sinRefugio.energy = 50
        sinRefugio.tick() // +8 descansar, -(6-0) noche
        assertEquals(52, sinRefugio.energy)

        val conRefugio = Game(seed = 7, brain = Fixed(Action.REST))
        conRefugio.hour = 22
        conRefugio.energy = 50
        conRefugio.shelter = 3
        conRefugio.tick() // +8 descansar, -(6-3) noche
        assertEquals(55, conRefugio.energy)
    }

    @Test
    fun construir_gasta_madera_y_sube_nivel() {
        val g = Game(seed = 7, brain = Fixed(Action.BUILD))
        g.wood = 11
        g.energy = 100
        g.tick()
        assertEquals(6, g.wood)
        assertEquals(1, g.shelter)
    }

    @Test
    fun bitacora_no_crece_sin_limite() {
        val g = Game(seed = 7)
        repeat(15 * DAY_TICKS) { g.tick() }
        assertTrue(g.log.size <= LOG_MAX)
    }
}

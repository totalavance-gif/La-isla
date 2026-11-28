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
        // Si escapó en bote, los días se congelan: también vale.
        if (!g.escaped) assertEquals(11, g.day)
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

    @Test
    fun tormenta_encarece_forrajeo() {
        val sol = Game(seed = 7, brain = Fixed(Action.FORAGE))
        sol.energy = 100
        sol.tick() // -2 forrajear, -3 día
        assertEquals(95, sol.energy)

        val tor = Game(seed = 7, brain = Fixed(Action.FORAGE))
        tor.energy = 100
        tor.weather = Weather.STORM
        tor.tick() // -5 tormenta, -3 día
        assertEquals(92, tor.energy)
    }

    @Test
    fun tormenta_manda_adentro() {
        val g = Game(seed = 7)
        g.weather = Weather.STORM
        g.hour = 10
        g.energy = 90
        g.satiety = 90
        g.food = 5
        g.wood = 0
        val a = ScriptedBrain(Personality.BALANCED).decide(g)
        assertTrue("acción=$a", a == Action.REST || a == Action.BUILD)
    }

    @Test
    fun pescar_en_orilla_da_comida() {
        val g = Game(seed = 7, brain = Fixed(Action.FISH))
        var shore: Pos? = null
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val p = Pos(x, y)
            if (g.isShore(p)) shore = p
        }
        assertTrue(shore != null)
        assertFalse(g.isShore(g.home))
        g.pos = shore!!
        g.food = 0
        repeat(5) { g.tick() }
        assertTrue("comida=${g.food}", g.food > 0)
    }

    @Test
    fun construccion_termina_en_escape() {
        val g = Game(seed = 7, brain = Fixed(Action.BUILD))
        g.wood = 60
        g.energy = 100
        g.satiety = 100
        g.food = 5
        repeat(6) { g.tick() }
        assertEquals(3, g.shelter)
        assertTrue(g.garden && g.campfire && g.boat)
        assertTrue(g.escaped && g.alive)
        val d = g.day
        g.tick()
        assertEquals(d, g.day)
    }

    @Test
    fun huerto_da_comida_al_amanecer() {
        val g = Game(seed = 7, brain = Fixed(Action.REST))
        g.garden = true
        g.food = 0
        g.hour = 23
        g.tick()
        assertEquals(2, g.day)
        assertEquals(1, g.food)
    }

    @Test
    fun fogata_abarata_la_noche() {
        val fria = Game(seed = 7, brain = Fixed(Action.REST))
        fria.hour = 22
        fria.energy = 50
        fria.tick() // +8 descansar, -6 noche
        assertEquals(52, fria.energy)

        val tibia = Game(seed = 7, brain = Fixed(Action.REST))
        tibia.hour = 22
        tibia.energy = 50
        tibia.campfire = true
        tibia.tick() // +8 descansar, -4 noche con fogata
        assertEquals(54, tibia.energy)
    }

    @Test
    fun eventos_ocurren_en_partidas_largas() {
        var seen = 0
        for (seed in 1L..60L) {
            val g = Game(seed = seed)
            repeat(3 * DAY_TICKS) { g.tick() }
            seen += g.eventsSeen()
        }
        assertTrue("eventos=$seen", seen > 0)
    }

    @Test
    fun personalidades_difieren_de_noche() {
        fun estado(p: Personality): Game {
            val g = Game(seed = 7, personality = p)
            g.hour = 23
            g.energy = 100
            g.satiety = 90
            g.food = 5
            g.shelter = 3
            g.garden = true
            g.campfire = true
            g.boat = true
            return g
        }
        val valiente = ScriptedBrain(Personality.BRAVE).decide(estado(Personality.BRAVE))
        assertEquals(Action.EXPLORE, valiente)
        val precavido = ScriptedBrain(Personality.CAUTIOUS).decide(estado(Personality.CAUTIOUS))
        assertEquals(Action.FORAGE, precavido)
    }

    @Test
    fun guardar_y_cargar_conserva_estado() {
        val g = Game(seed = 42)
        repeat(2 * DAY_TICKS + 5) { g.tick() }
        val h = gameFromSave(g.toSave())
        assertEquals(g.seed, h.seed)
        assertEquals(g.personality, h.personality)
        assertEquals(g.pos, h.pos)
        assertEquals(g.day, h.day)
        assertEquals(g.hour, h.hour)
        assertEquals(g.weather, h.weather)
        assertEquals(g.hp, h.hp)
        assertEquals(g.satiety, h.satiety)
        assertEquals(g.energy, h.energy)
        assertEquals(g.wood, h.wood)
        assertEquals(g.food, h.food)
        assertEquals(g.shelter, h.shelter)
        assertEquals(g.garden, h.garden)
        assertEquals(g.campfire, h.campfire)
        assertEquals(g.boat, h.boat)
        assertEquals(g.escaped, h.escaped)
        assertEquals(g.alive, h.alive)
        assertEquals(g.cause, h.cause)
        assertEquals(g.lastAction, h.lastAction)
        assertEquals(g.eventsSeen(), h.eventsSeen())
        assertEquals(g.discovered, h.discovered)
        assertEquals(g.log.toList(), h.log.toList())
        val d = h.day
        h.tick()
        assertTrue(h.day >= d)
    }

    @Test
    fun plan_brain_usa_plan_y_luego_fallback() {
        val b = PlanBrain(Fixed(Action.REST), listOf(Action.EAT, Action.EAT))
        val g = Game(seed = 7)
        assertEquals(2, b.remaining())
        assertEquals(Action.EAT, b.decide(g))
        assertEquals(Action.EAT, b.decide(g))
        assertEquals(0, b.remaining())
        assertEquals(Action.REST, b.decide(g))
        b.setPlan(listOf(Action.SLEEP))
        assertEquals(Action.SLEEP, b.decide(g))
    }
}

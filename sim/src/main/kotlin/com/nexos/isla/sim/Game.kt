package com.nexos.isla.sim

import kotlin.random.Random

enum class Action(val label: String) {
    FORAGE("Buscando comida"),
    GATHER("Recolectando madera"),
    EAT("Comiendo"),
    SLEEP("Durmiendo"),
    EXPLORE("Explorando"),
    REST("Descansando"),
    BUILD("Mejorando refugio"),
}

const val SHELTER_MAX = 3
const val SHELTER_WOOD_COST = 5
const val LOG_MAX = 200

/** Partida: estado mutable + un tick = 1 hora de juego. */
class Game(val seed: Long, val brain: Brain = ScriptedBrain()) {
    val island: Array<Array<Tile>> = generateIsland(seed)
    val passableTotal: Int =
        island.sumOf { row -> row.count { it != Tile.WATER } }

    val home: Pos = findStart(island)
    var pos: Pos = home
    val discovered = mutableSetOf<Pos>()

    var day = 1
    var hour = 8
    var hp = MAX_STAT
    var satiety = 80
    var energy = 90
    var wood = 0
    var food = 1
    var shelter = 0
    var alive = true
    var cause = ""
    var lastAction: Action? = null
    val log = ArrayDeque<String>()

    private val rng = Random(seed xor 0x9E3779B9)

    init {
        reveal()
        push("D1 08:00 · Náufrago en la isla (semilla $seed)")
    }

    fun tileAt(p: Pos): Tile = island[p.y][p.x]

    fun discoveryPct(): Int =
        if (passableTotal == 0) 100 else discovered.size * 100 / passableTotal

    /** Avanza 1 hora: el cerebro elige, se aplica y pasa el tiempo. */
    fun tick(): String {
        if (!alive) return log.lastOrNull() ?: ""
        val d = day
        val h = hour
        val action = brain.decide(this)
        lastAction = action
        val msg = apply(action)
        passTime(h, action)
        hour = h + 1
        if (hour >= DAY_TICKS) {
            hour = 0
            day++
            push("D$day 00:00 · Amanece el día $day")
        }
        val line = "D$d %02d:00 · %s".format(h, msg)
        push(line)
        return line
    }

    private fun apply(action: Action): String {
        return when (action) {
            Action.FORAGE -> {
                energy -= 2
                var yield = when (tileAt(pos)) {
                    Tile.GRASS, Tile.FOREST -> 1 + rng.nextInt(2)
                    Tile.SAND -> rng.nextInt(2)
                    Tile.ROCK, Tile.WATER -> 0
                }
                if (yield > 0 && rng.nextInt(100) < 15) yield = 0
                food += yield
                if (yield > 0) "Encontró comida (+$yield)" else "Buscó comida sin suerte"
            }
            Action.GATHER -> {
                if (tileAt(pos) == Tile.FOREST) {
                    val n = 2 + rng.nextInt(2)
                    wood += n
                    energy -= 2
                    "Taló madera (+$n)"
                } else {
                    energy -= 1
                    "Aquí no hay árboles"
                }
            }
            Action.EAT -> {
                if (food > 0) {
                    food--
                    satiety += 30
                    "Comió (+30 saciedad)"
                } else {
                    "Quiso comer pero no hay comida"
                }
            }
            Action.SLEEP -> "Durmió"
            Action.EXPLORE -> {
                val options = neighbors4(pos).filter { tileAt(it) != Tile.WATER }
                if (options.isEmpty()) {
                    "Rodeado de agua"
                } else {
                    pos = options[rng.nextInt(options.size)]
                    reveal()
                    energy -= 3
                    if (isNight(hour) && rng.nextInt(100) < 10) {
                        hp -= 5
                        "Exploró de noche y tropezó (-5 vida)"
                    } else {
                        "Exploró"
                    }
                }
            }
            Action.REST -> {
                energy += 8
                "Descansó"
            }
            Action.BUILD -> {
                when {
                    shelter >= SHELTER_MAX -> "Refugio al máximo"
                    wood >= SHELTER_WOOD_COST -> {
                        wood -= SHELTER_WOOD_COST
                        shelter++
                        energy -= 4
                        "Refugio nivel $shelter"
                    }
                    else -> "Le falta madera para construir"
                }
            }
        }
    }

    private fun passTime(h: Int, action: Action) {
        val night = isNight(h)
        val sleeping = action == Action.SLEEP
        satiety -= if (sleeping) 1 else 2
        if (sleeping) {
            energy += 25 + 5 * shelter
        } else if (night) {
            energy -= (6 - shelter).coerceAtLeast(2)
        } else {
            energy -= 3
        }
        when {
            satiety <= 0 -> hp -= 6
            energy <= 0 -> hp -= 3
            sleeping && satiety > 0 -> hp += 2
        }
        hp = hp.coerceIn(0, MAX_STAT)
        satiety = satiety.coerceIn(0, MAX_STAT)
        energy = energy.coerceIn(0, MAX_STAT)
        if (hp <= 0) {
            alive = false
            cause = if (satiety <= 0) "inanición" else "agotamiento"
            push("D$day %02d:00 · Murió de $cause".format(hour))
        }
    }

    private fun reveal() {
        for (dy in -1..1) for (dx in -1..1) {
            val p = Pos(pos.x + dx, pos.y + dy)
            if (inBounds(p) && island[p.y][p.x] != Tile.WATER) discovered.add(p)
        }
    }

    private fun push(line: String) {
        log.addLast(line)
        while (log.size > LOG_MAX) log.removeFirst()
    }
}

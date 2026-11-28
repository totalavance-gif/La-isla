package com.nexos.isla.sim

import kotlin.random.Random

enum class Action(val label: String) {
    FORAGE("Buscando comida"),
    GATHER("Recolectando madera"),
    EAT("Comiendo"),
    SLEEP("Durmiendo"),
    EXPLORE("Explorando"),
    REST("Descansando"),
    BUILD("Construyendo"),
    FISH("Pescando"),
}

const val SHELTER_MAX = 3
const val SHELTER_WOOD_COST = 5
const val GARDEN_WOOD_COST = 8
const val CAMPFIRE_WOOD_COST = 6
const val BOAT_WOOD_COST = 15
const val LOG_MAX = 200

/** Partida: estado mutable + un tick = 1 hora de juego. */
class Game(
    val seed: Long,
    val personality: Personality = personalityFromSeed(seed),
    var brain: Brain = ScriptedBrain(personality),
) {
    val island: Array<Array<Tile>> = generateIsland(seed)
    val passableTotal: Int =
        island.sumOf { row -> row.count { it != Tile.WATER } }

    val home: Pos = findStart(island)
    var pos: Pos = home
    val discovered = mutableSetOf<Pos>()

    var day = 1
    var hour = 8
    var weather = Weather.SUNNY
    var fullMoon = false
    var hp = MAX_STAT
    var satiety = 80
    var energy = 90
    var wood = 0
    var food = 1
    var shelter = 0
    var garden = false
    var campfire = false
    var boat = false
    var escaped = false
    var alive = true
    var cause = ""
    var lastAction: Action? = null
    var chests = 0
    var thefts = 0
    var moons = 0
    val log = ArrayDeque<String>()

    private var rng = Random(seed xor 0x9E3779B9)

    init {
        reveal()
        push("D1 08:00 · Náufrago ${personality.label} en la isla (semilla $seed)")
    }

    internal fun reseedAfterLoad() {
        rng = Random(seed xor day * 0x9E3779B9 xor hour.toLong())
    }

    fun tileAt(p: Pos): Tile = island[p.y][p.x]

    fun discoveryPct(): Int =
        if (passableTotal == 0) 100 else discovered.size * 100 / passableTotal

    fun eventsSeen(): Int = chests + thefts + moons

    fun isShore(p: Pos): Boolean =
        tileAt(p) != Tile.WATER && neighbors4(p).any { tileAt(it) == Tile.WATER }

    /** Costo en madera de lo siguiente por construir, o null si ya está todo. */
    fun nextBuildCost(): Int? = when {
        shelter < SHELTER_MAX -> SHELTER_WOOD_COST
        !garden -> GARDEN_WOOD_COST
        !campfire -> CAMPFIRE_WOOD_COST
        !boat -> BOAT_WOOD_COST
        else -> null
    }

    fun nextBuildName(): String? = when {
        shelter < SHELTER_MAX -> "Refugio nv.${shelter + 1}"
        !garden -> "Huerto"
        !campfire -> "Fogata"
        !boat -> "Bote"
        else -> null
    }

    /** Avanza 1 hora: el cerebro elige, se aplica, pasa el tiempo y rueda evento. */
    fun tick(): String {
        if (!alive || escaped) return log.lastOrNull() ?: ""
        val d = day
        val h = hour
        val action = brain.decide(this)
        lastAction = action
        val msg = apply(action)
        passTime(h, action)
        val ev = if (alive) rollEvent() else null
        hour = h + 1
        if (hour >= DAY_TICKS) {
            hour = 0
            day++
            dawn()
        }
        val line = "D$d %02d:00 · %s".format(h, msg)
        push(line)
        if (ev != null) push("D$d %02d:00 · %s".format(h, ev))
        return line
    }

    private fun apply(action: Action): String {
        val storm = weather == Weather.STORM
        return when (action) {
            Action.FORAGE -> {
                energy -= if (storm) 5 else 2
                var yield = when (tileAt(pos)) {
                    Tile.GRASS, Tile.FOREST -> 1 + rng.nextInt(2)
                    Tile.SAND -> rng.nextInt(2)
                    Tile.ROCK, Tile.WATER -> 0
                }
                if (weather == Weather.SUNNY && yield > 0) yield += 1
                if (storm && yield > 0) yield -= 1
                if (yield > 0 && rng.nextInt(100) < 15) yield = 0
                food += yield
                if (yield > 0) "Encontró comida (+$yield)" else "Buscó comida sin suerte"
            }
            Action.GATHER -> {
                if (tileAt(pos) == Tile.FOREST) {
                    val n = 2 + rng.nextInt(2)
                    wood += n
                    energy -= if (storm) 5 else 2
                    "Taló madera (+$n)"
                } else {
                    energy -= 1
                    "Aquí no hay árboles"
                }
            }
            Action.FISH -> {
                if (!isShore(pos)) {
                    energy -= 1
                    "Sin orilla cerca para pescar"
                } else {
                    energy -= if (storm) 5 else 2
                    var yield = 1 + rng.nextInt(2)
                    if (storm) yield -= 1
                    if (yield > 0 && rng.nextInt(100) < 10) yield = 0
                    food += yield
                    if (yield > 0) "Pescó (+$yield)" else "Pescó sin suerte"
                }
            }
            Action.EAT -> {
                if (food > 0) {
                    food--
                    val gain = if (campfire) 35 else 30
                    satiety += gain
                    "Comió (+$gain saciedad)"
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
                    energy -= if (storm) 6 else 3
                    if (isNight(hour) && !fullMoon && rng.nextInt(100) < 10) {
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
                val cost = nextBuildCost()
                when {
                    cost == null -> "Nada más que construir"
                    wood < cost -> "Le falta madera (${nextBuildName()}: $cost)"
                    shelter < SHELTER_MAX -> {
                        wood -= cost
                        shelter++
                        energy -= 4
                        "Refugio nivel $shelter"
                    }
                    !garden -> {
                        wood -= cost
                        garden = true
                        energy -= 4
                        "Construyó el huerto"
                    }
                    !campfire -> {
                        wood -= cost
                        campfire = true
                        energy -= 4
                        "Encendió la fogata"
                    }
                    else -> {
                        wood -= cost
                        boat = true
                        energy -= 4
                        escaped = true
                        push("D$day %02d:00 · ¡Escapó en bote!".format(hour))
                        "¡Terminó el bote y escapó!"
                    }
                }
            }
        }
    }

    private fun passTime(h: Int, action: Action) {
        val night = isNight(h)
        val sleeping = action == Action.SLEEP
        satiety -= if (sleeping) 1 else 2
        if (sleeping) {
            energy += 25 + 5 * shelter + if (campfire) 5 else 0
        } else if (night) {
            energy -= (6 - shelter - if (campfire) 2 else 0).coerceAtLeast(2)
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

    /** Evento raro (~2% por hora): cofre en playa o mono ladrón. */
    private fun rollEvent(): String? {
        if (rng.nextInt(100) >= 2) return null
        if (tileAt(pos) == Tile.SAND) {
            chests++
            food += 2
            wood += 2
            return "¡Cofre en la playa! (+2 comida, +2 madera)"
        }
        if (food >= 3) {
            thefts++
            food -= 2
            return "Un mono robó comida (-2)"
        }
        return null
    }

    private fun dawn() {
        weather = when (rng.nextInt(100)) {
            in 0..59 -> Weather.SUNNY
            in 60..84 -> Weather.CLOUDY
            else -> Weather.STORM
        }
        fullMoon = rng.nextInt(100) < 12
        if (fullMoon) moons++
        if (garden) {
            food += 1
            push("D$day 00:00 · El huerto dio comida (+1)")
        }
        push(
            "D$day 00:00 · Amanece el día $day (${weather.label}" +
                (if (fullMoon) ", luna llena" else "") + ")",
        )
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

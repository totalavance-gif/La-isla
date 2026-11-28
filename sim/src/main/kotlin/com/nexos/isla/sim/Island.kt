package com.nexos.isla.sim

import kotlin.math.sqrt
import kotlin.random.Random

const val SIZE = 12
const val DAY_TICKS = 24
const val MAX_STAT = 100

enum class Tile { WATER, SAND, GRASS, FOREST, ROCK }

data class Pos(val x: Int, val y: Int)

fun isNight(hour: Int): Boolean = hour < 6 || hour >= 21

fun inBounds(p: Pos): Boolean = p.x in 0 until SIZE && p.y in 0 until SIZE

fun neighbors4(p: Pos): List<Pos> =
    listOf(Pos(p.x + 1, p.y), Pos(p.x - 1, p.y), Pos(p.x, p.y + 1), Pos(p.x, p.y - 1))
        .filter(::inBounds)

/** Isla determinista: anillo de agua, playa, pasto y manchas de bosque/roca. */
fun generateIsland(seed: Long): Array<Array<Tile>> {
    val rng = Random(seed)
    val cx = (SIZE - 1) / 2.0
    val map = Array(SIZE) { y ->
        Array(SIZE) { x ->
            val d = sqrt((x - cx) * (x - cx) + (y - cx) * (y - cx))
            when {
                d > 4.3 -> Tile.WATER
                d > 3.4 -> Tile.SAND
                else -> Tile.GRASS
            }
        }
    }
    for (y in 0 until SIZE) {
        for (x in 0 until SIZE) {
            if (map[y][x] == Tile.GRASS) {
                val r = rng.nextInt(100)
                map[y][x] = when {
                    r < 24 -> Tile.FOREST
                    r < 32 -> Tile.ROCK
                    else -> Tile.GRASS
                }
            }
        }
    }
    // Garantiza punto de inicio útil: pasto cerca del centro.
    val start = findStart(map)
    map[start.y][start.x] = Tile.GRASS
    // Garantiza al menos 6 bosques para que la madera exista.
    var forests = map.sumOf { row -> row.count { it == Tile.FOREST } }
    val candidates = mutableListOf<Pos>()
    for (y in 0 until SIZE) for (x in 0 until SIZE) {
        if (map[y][x] == Tile.GRASS && Pos(x, y) != start) candidates.add(Pos(x, y))
    }
    candidates.shuffle(rng)
    var i = 0
    while (forests < 6 && i < candidates.size) {
        val p = candidates[i++]
        map[p.y][p.x] = Tile.FOREST
        forests++
    }
    return map
}

enum class Weather(val label: String) {
    SUNNY("soleado"),
    CLOUDY("nublado"),
    STORM("tormenta"),
}

enum class Personality(val label: String) {
    BRAVE("valiente"),
    CAUTIOUS("precavido"),
    BALANCED("equilibrado"),
}

fun personalityFromSeed(seed: Long): Personality {
    val i = ((seed % 3) + 3) % 3
    return Personality.entries[i.toInt()]
}

fun findStart(map: Array<Array<Tile>>): Pos {
    val c = SIZE / 2
    var best = Pos(c, c)
    var bestD = Int.MAX_VALUE
    for (y in 0 until SIZE) for (x in 0 until SIZE) {
        if (map[y][x] != Tile.WATER) {
            val d = (x - c) * (x - c) + (y - c) * (y - c)
            if (d < bestD) {
                bestD = d
                best = Pos(x, y)
            }
        }
    }
    return best
}

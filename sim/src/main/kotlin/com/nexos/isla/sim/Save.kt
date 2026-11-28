package com.nexos.isla.sim

private const val SAVE_VERSION = 2

/** Serializa la partida en texto (clave=valor + bitácora). */
fun Game.toSave(): String {
    val sb = StringBuilder()
    fun kv(k: String, v: Any?) {
        sb.append(k).append('=').append(v.toString()).append('\n')
    }
    kv("v", SAVE_VERSION)
    kv("seed", seed)
    kv("personality", personality.name)
    kv("pos", "${pos.x},${pos.y}")
    kv(
        "discovered",
        discovered.sortedWith(compareBy({ it.y }, { it.x }))
            .joinToString(";") { "${it.x},${it.y}" },
    )
    kv("day", day)
    kv("hour", hour)
    kv("weather", weather.name)
    kv("fullMoon", fullMoon)
    kv("hp", hp)
    kv("satiety", satiety)
    kv("energy", energy)
    kv("wood", wood)
    kv("food", food)
    kv("shelter", shelter)
    kv("garden", garden)
    kv("campfire", campfire)
    kv("boat", boat)
    kv("escaped", escaped)
    kv("alive", alive)
    kv("cause", cause.replace("\n", " "))
    kv("lastAction", lastAction?.name ?: "")
    kv("chests", chests)
    kv("thefts", thefts)
    kv("moons", moons)
    kv("logN", log.size)
    log.forEach { sb.append(it.replace("\n", " ")).append('\n') }
    return sb.toString()
}

/** Reconstruye la partida. Lanza si la versión no cuadra. */
fun gameFromSave(text: String): Game {
    val lines = text.lines()
    val kv = mutableMapOf<String, String>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val eq = line.indexOf('=')
        if (eq < 0) break
        kv[line.substring(0, eq)] = line.substring(eq + 1)
        i++
        if (line.startsWith("logN=")) break
    }
    require(kv["v"] == SAVE_VERSION.toString()) { "guardado v${kv["v"]}" }
    val seed = kv.getValue("seed").toLong()
    val g = Game(seed, Personality.valueOf(kv.getValue("personality")))
    kv.getValue("pos").split(",").map { it.toInt() }.let { g.pos = Pos(it[0], it[1]) }
    g.discovered.clear()
    kv.getValue("discovered").split(";").filter { it.isNotEmpty() }.forEach {
        val (x, y) = it.split(",").map(String::toInt)
        g.discovered.add(Pos(x, y))
    }
    g.day = kv.getValue("day").toInt()
    g.hour = kv.getValue("hour").toInt()
    g.weather = Weather.valueOf(kv.getValue("weather"))
    g.fullMoon = kv.getValue("fullMoon").toBoolean()
    g.hp = kv.getValue("hp").toInt()
    g.satiety = kv.getValue("satiety").toInt()
    g.energy = kv.getValue("energy").toInt()
    g.wood = kv.getValue("wood").toInt()
    g.food = kv.getValue("food").toInt()
    g.shelter = kv.getValue("shelter").toInt()
    g.garden = kv.getValue("garden").toBoolean()
    g.campfire = kv.getValue("campfire").toBoolean()
    g.boat = kv.getValue("boat").toBoolean()
    g.escaped = kv.getValue("escaped").toBoolean()
    g.alive = kv.getValue("alive").toBoolean()
    g.cause = kv.getValue("cause")
    g.lastAction = kv.getValue("lastAction").ifEmpty { null }?.let { Action.valueOf(it) }
    g.chests = kv.getValue("chests").toInt()
    g.thefts = kv.getValue("thefts").toInt()
    g.moons = kv.getValue("moons").toInt()
    g.log.clear()
    lines.drop(i).take(kv.getValue("logN").toInt()).forEach { g.log.addLast(it) }
    g.reseedAfterLoad()
    return g
}

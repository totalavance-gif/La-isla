package com.nexos.isla.sim

/** El cerebro elige UNA acción por hora. v1: reglas; v2: aquí se enchufa el LLM. */
interface Brain {
    fun decide(g: Game): Action
}

class ScriptedBrain : Brain {
    override fun decide(g: Game): Action {
        if (!g.alive) return Action.REST
        val night = isNight(g.hour)
        // 1. Hambre urgente con reservas: comer.
        if (g.satiety <= 30 && g.food > 0) return Action.EAT
        // 2. Hambre sin reservas: buscar.
        if (g.satiety <= 55 && g.food == 0) return Action.FORAGE
        // 3. De noche cansado: dormir.
        if (night && g.energy < 75) return Action.SLEEP
        // 4. Agotado: dormir de noche, descansar de día.
        if (g.energy <= 20) return if (night) Action.SLEEP else Action.REST
        // 5. Madera para el refugio: talar en bosque, si no explorar.
        if (g.wood < SHELTER_WOOD_COST && g.shelter < SHELTER_MAX) {
            return if (g.tileAt(g.pos) == Tile.FOREST) Action.GATHER else Action.EXPLORE
        }
        // 6. Construir si alcanza.
        if (g.wood >= SHELTER_WOOD_COST && g.shelter < SHELTER_MAX) return Action.BUILD
        // 7. Reservas bajas: buscar comida.
        if (g.food < 3 && g.satiety < 85) return Action.FORAGE
        // 8. Con energía de día: explorar.
        if (!night && g.energy > 85) return Action.EXPLORE
        // 9. Ritmo base: descansar si anda bajo, si no juntar comida.
        return if (g.energy < 50) Action.REST else Action.FORAGE
    }
}

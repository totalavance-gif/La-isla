package com.nexos.isla.sim

/** El cerebro elige UNA acción por hora. */
interface Brain {
    fun decide(g: Game): Action
}

/** Reglas programadas, con umbrales según personalidad. */
class ScriptedBrain(val personality: Personality = Personality.BALANCED) : Brain {
    override fun decide(g: Game): Action {
        if (!g.alive || g.escaped) return Action.REST
        val night = isNight(g.hour)
        val hungry = when (personality) {
            Personality.CAUTIOUS -> 40
            Personality.BALANCED -> 30
            Personality.BRAVE -> 22
        }
        val seekFood = when (personality) {
            Personality.CAUTIOUS -> 65
            Personality.BALANCED -> 55
            Personality.BRAVE -> 45
        }
        // 1. Hambre urgente con reservas: comer.
        if (g.satiety <= hungry && g.food > 0) return Action.EAT
        // 2. Hambre sin reservas: buscar (pescar si hay orilla).
        if (g.satiety <= seekFood && g.food == 0) return foodAction(g)
        // 3. Tormenta: adentro (dormir, construir o descansar).
        if (g.weather == Weather.STORM) {
            if (night && g.energy < 75) return Action.SLEEP
            val cost = g.nextBuildCost()
            if (cost != null && g.wood >= cost) return Action.BUILD
            if (g.energy <= 20) return if (night) Action.SLEEP else Action.REST
            if (g.satiety <= seekFood && g.food > 0) return Action.EAT
            return Action.REST
        }
        // 4. De noche cansado: dormir.
        if (night && g.energy < 75) return Action.SLEEP
        // 5. Agotado: dormir de noche, descansar de día.
        if (g.energy <= 20) return if (night) Action.SLEEP else Action.REST
        // 6. Madera para lo siguiente: talar en bosque, si no explorar.
        val cost = g.nextBuildCost()
        if (cost != null && g.wood < cost) {
            return if (g.tileAt(g.pos) == Tile.FOREST) Action.GATHER else Action.EXPLORE
        }
        // 7. Construir si alcanza.
        if (cost != null && g.wood >= cost) return Action.BUILD
        // 8. Reservas bajas: buscar comida.
        if (g.food < 3 && g.satiety < 85) return foodAction(g)
        // 9. Con energía: explorar (el valiente también de noche).
        if (!night && g.energy > exploreMin()) return Action.EXPLORE
        if (night && personality == Personality.BRAVE && g.energy > 70) {
            return Action.EXPLORE
        }
        // 10. Ritmo base: descansar si anda bajo, si no juntar comida.
        return if (g.energy < 50) Action.REST else foodAction(g)
    }

    private fun exploreMin(): Int = when (personality) {
        Personality.BRAVE -> 70
        Personality.BALANCED -> 85
        Personality.CAUTIOUS -> 95
    }

    private fun foodAction(g: Game): Action =
        if (g.isShore(g.pos)) Action.FISH else Action.FORAGE
}

/**
 * Sigue un plan de acciones (p. ej. del LLM) y cae al [fallback] cuando se
 * acaba. Thread-safe: el plan se rellena desde otro hilo.
 */
class PlanBrain(val fallback: Brain, plan: List<Action> = emptyList()) : Brain {
    private var queue: MutableList<Action> = plan.toMutableList()

    @Synchronized
    fun setPlan(p: List<Action>) {
        queue = p.toMutableList()
    }

    @Synchronized
    fun remaining(): Int = queue.size

    @Synchronized
    override fun decide(g: Game): Action =
        if (queue.isNotEmpty()) queue.removeAt(0) else fallback.decide(g)
}

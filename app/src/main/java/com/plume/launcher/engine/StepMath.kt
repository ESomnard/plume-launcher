package com.plume.launcher.engine

/**
 * Pas du jour à partir du compteur matériel du téléphone, qui ne fait
 * qu'augmenter et repart de zéro à chaque redémarrage.
 */
object StepMath {
    /** Objectif proposé au départ. */
    const val GOAL = 8000

    /** [day] = numéro du jour (epoch day), [counter] = dernière valeur lue, [steps] = pas de ce jour-là. */
    data class State(val day: Long, val counter: Long, val steps: Int)

    fun update(previous: State?, counter: Long, day: Long): State {
        if (previous == null) return State(day, counter, 0)
        // Compteur plus petit qu'avant : le téléphone a redémarré, tout ce qu'il affiche est nouveau.
        val walked = (if (counter >= previous.counter) counter - previous.counter else counter).toInt()
        return when (day) {
            previous.day -> State(day, counter, previous.steps + walked)
            // Premier relevé du matin : les pas faits depuis la veille au soir comptent pour aujourd'hui.
            previous.day + 1 -> State(day, counter, walked)
            else -> State(day, counter, 0)
        }
    }

    /** Pas à afficher aujourd'hui sans nouveau relevé : ceux d'hier ne comptent plus. */
    fun today(state: State?, day: Long): Int = if (state?.day == day) state.steps else 0
}

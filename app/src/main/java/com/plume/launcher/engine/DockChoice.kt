package com.plume.launcher.engine

/** Choix manuel des apps du dock. */
object DockChoice {
    const val MAX = 6

    /**
     * Ajoute ou retire [pkg] du dock. [current] = dock affiché (suggestions
     * comprises). Au-delà de [max], l'ajout est refusé pour ne pas retirer une
     * app en silence.
     */
    fun toggle(current: List<String>, pkg: String, max: Int = MAX): List<String> = when {
        pkg in current -> current - pkg
        current.size >= max -> current
        else -> current + pkg
    }
}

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

    /** Place d'une app dans le dock, en dp : largeur de sa case et taille de son icône. */
    data class Fit(val cell: Float, val icon: Int)

    /**
     * Partage la largeur [room] entre [count] apps. Chaque case mesure l'icône voulue ([wanted]) plus [spacing] ;
     * quand la ligne est pleine, les cases se serrent et les icônes rétrécissent juste assez pour tenir toutes.
     */
    fun fit(room: Float, count: Int, wanted: Float, spacing: Float): Fit {
        val cell = minOf(wanted + spacing, room / count.coerceAtLeast(1))
        return Fit(cell, minOf(wanted, cell - MARGIN).toInt())
    }

    /** Espace minimal entre deux icônes. */
    private const val MARGIN = 10f
}

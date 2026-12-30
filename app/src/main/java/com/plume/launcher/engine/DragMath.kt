package com.plume.launcher.engine

import kotlin.math.abs

/** Où poser l'élément qu'on déplace, d'après la position du doigt. */
object DragMath {

    /** Place occupée à l'écran par un élément, en pixels. */
    data class Slot(val key: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width get() = right - left
        val height get() = bottom - top
        fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
    }

    /** [group] = élément avec lequel ranger en dossier (null = simple déplacement) ; [index] = place dans la liste. */
    data class Target(val index: Int, val group: String? = null)

    /**
     * @param others éléments affichés dans l'ordre, sans celui qu'on déplace.
     * @param canGroup faux si on déplace un dossier, ou dans le dock.
     */
    fun target(x: Float, y: Float, others: List<Slot>, canGroup: Boolean): Target {
        if (others.isEmpty()) return Target(0)
        // Sous la dernière ligne, ou dans le vide qui la termine : à la fin.
        val last = others.last()
        if (y > others.maxOf { it.bottom } || (y > last.top && x > last.right && !isRow(last, others))) return Target(others.size)

        val index = others.indices.minBy { distance(x, y, others[it]) }
        val s = others[index]
        val row = isRow(s, others)
        val dx = (x - (s.left + s.right) / 2) / s.width.coerceAtLeast(1f)
        val dy = (y - (s.top + s.bottom) / 2) / s.height.coerceAtLeast(1f)
        // Le milieu de l'élément sert à ranger en dossier, ses bords à le décaler.
        val middle = if (row) abs(dy) < 0.22f else abs(dx) < 0.26f && abs(dy) < 0.32f
        if (canGroup && middle && s.contains(x, y)) return Target(index, s.key)
        val after = if (row) dy > 0 else dx > 0
        return Target(if (after) index + 1 else index)
    }

    /** Élément seul sur sa ligne (style liste) : on compare en hauteur plutôt qu'en largeur. */
    private fun isRow(s: Slot, all: List<Slot>): Boolean =
        s.width > s.height * 3f && all.none { it !== s && it.top < s.bottom && it.bottom > s.top }

    /** Distance au rectangle, au carré (0 à l'intérieur) ; la hauteur compte double pour rester sur la bonne ligne. */
    private fun distance(x: Float, y: Float, s: Slot): Float {
        val dx = maxOf(s.left - x, 0f, x - s.right)
        val dy = maxOf(s.top - y, 0f, y - s.bottom)
        return dx * dx + 4f * dy * dy
    }
}

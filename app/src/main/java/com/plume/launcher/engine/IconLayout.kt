package com.plume.launcher.engine

import com.plume.launcher.model.IconSpot
import com.plume.launcher.model.PhotoAnalysis
import kotlin.math.sqrt

/**
 * Place les icônes librement sur une photo pour qu'elles « collent » à l'image :
 * elles évitent le sujet (zones qui attirent l'œil) et viennent se poser le long
 * de ses contours, comme si elles l'encadraient. Sans sujet net, elles se
 * regroupent dans les zones calmes en suivant les lignes de l'image.
 */
object IconLayout {

    enum class Strategy(val label: String) {
        AROUND_SUBJECT("autour du sujet de ta photo, sans le cacher"),
        ALONG_LINES("le long des lignes de ta photo, dans ses zones calmes"),
    }

    data class Result(val spots: List<IconSpot>, val strategy: Strategy)

    /**
     * @param packages apps à placer, de la plus importante à la moins importante.
     * @param top / bottom bande verticale utilisable (fraction de l'écran) : on laisse
     *        la place à l'horloge en haut et au dock en bas.
     * @param minDist distance minimale entre deux icônes, en cases de la grille.
     */
    fun place(
        saliency: List<Float>,
        packages: List<String>,
        top: Float = 0.30f,
        bottom: Float = 0.74f,
        minDist: Float = 2.6f,
        cols: Int = PhotoAnalysis.GRID_W,
        rows: Int = PhotoAnalysis.GRID_H,
    ): Result {
        if (packages.isEmpty() || saliency.size < cols * rows) return Result(emptyList(), Strategy.ALONG_LINES)
        fun s(x: Int, y: Int) = saliency[y.coerceIn(0, rows - 1) * cols + x.coerceIn(0, cols - 1)]

        val subjectCells = saliency.count { it >= 0.6f }
        val hasSubject = subjectCells in (cols * rows * 0.02f).toInt()..(cols * rows * 0.5f).toInt()
        val strategy = if (hasSubject) Strategy.AROUND_SUBJECT else Strategy.ALONG_LINES

        // Score de chaque case candidate.
        data class Cand(val x: Int, val y: Int, val score: Float, val sal: Float)
        val cands = mutableListOf<Cand>()
        for (y in 0 until rows) for (x in 1 until cols - 1) {
            val fy = (y + 0.5f) / rows
            if (fy < top || fy > bottom) continue
            val own = s(x, y)
            // Saillance la plus forte dans un rayon de 2 cases : « suis-je au bord du sujet ? »
            var near = 0f
            for (dy in -2..2) for (dx in -2..2) if (dx != 0 || dy != 0) near = maxOf(near, s(x + dx, y + dy))
            val edge = (near - own).coerceAtLeast(0f)
            val score = if (hasSubject) {
                (1f - own) + 1.6f * edge - if (own > 0.45f) 3f else 0f
            } else {
                (1f - own) * 1.5f + 0.6f * edge - if (own > 0.7f) 2f else 0f
            }
            cands += Cand(x, y, score, own)
        }

        // Choix glouton : la meilleure case, puis on écarte les cases trop proches.
        val picked = mutableListOf<Cand>()
        val sorted = cands.sortedByDescending { it.score }
        for (pass in 0..1) {
            for (c in sorted) {
                if (picked.size >= packages.size) break
                if (pass == 0 && c.sal > 0.45f) continue // 1er passage : jamais sur le sujet
                val free = picked.none { p ->
                    val dx = (p.x - c.x).toFloat()
                    val dy = (p.y - c.y).toFloat()
                    sqrt(dx * dx + dy * dy) < minDist
                }
                if (free && c !in picked) picked += c
            }
        }

        // Ordre de lecture (haut → bas, gauche → droite) : l'app la plus utile en premier.
        val bandRows = minDist.toInt().coerceAtLeast(1)
        val ordered = picked.sortedWith(compareBy<Cand> { it.y / bandRows }.thenBy { it.x })
        val spots = ordered.mapIndexed { i, c ->
            IconSpot(packages[i], (c.x + 0.5f) / cols, (c.y + 0.5f) / rows)
        }
        return Result(spots, strategy)
    }
}

package com.plume.launcher.engine

/**
 * Temps passé dans chaque app, calculé à partir des ouvertures et fermetures.
 * Plus juste que les totaux d'Android, dont les journées ne commencent pas à minuit.
 */
object ScreenTime {
    enum class Kind { RESUME, PAUSE, SCREEN_OFF }

    data class Event(val pkg: String, val kind: Kind, val time: Long)

    private const val DAY_MS = 86_400_000.0

    /** Nombre de jours de statistiques entre ces deux dates, un au minimum. */
    fun daysCovered(from: Long, to: Long): Int = Math.round((to - from) / DAY_MS).toInt().coerceAtLeast(1)

    /** Durée au premier plan par app entre [start] et [end], en ms. [events] est trié par heure. */
    fun byApp(events: List<Event>, start: Long, end: Long): Map<String, Long> {
        val total = HashMap<String, Long>()
        fun add(pkg: String, from: Long, to: Long) {
            val ms = minOf(to, end) - maxOf(from, start)
            if (ms > 0) total[pkg] = (total[pkg] ?: 0L) + ms
        }
        var current: String? = null
        var since = start
        var seen = false
        for (e in events) {
            when (e.kind) {
                Kind.RESUME -> {
                    current?.let { add(it, since, e.time) }
                    current = e.pkg
                    since = e.time
                }
                Kind.PAUSE -> {
                    // Première nouvelle de cette app : elle était déjà ouverte au début de la période.
                    if (current == e.pkg) { add(e.pkg, since, e.time); current = null } else if (!seen) add(e.pkg, start, e.time)
                }
                Kind.SCREEN_OFF -> { current?.let { add(it, since, e.time) }; current = null }
            }
            seen = true
        }
        current?.let { add(it, since, end) }
        return total
    }
}

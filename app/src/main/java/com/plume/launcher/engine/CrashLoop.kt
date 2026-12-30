package com.plume.launcher.engine

/** Un accueil qui plante sans arrêt rend le téléphone inutilisable : on le repère pour ouvrir l'écran de secours. */
object CrashLoop {
    /**
     * Le deuxième plantage en deux minutes déclenche le secours. Pas plus tard : après deux plantages
     * rapprochés, Android n'ouvre plus Plume tout seul, et le troisième n'arriverait jamais.
     */
    const val LIMIT = 2
    private const val WINDOW_MS = 2 * 60_000L

    fun add(crashes: List<Long>, now: Long): List<Long> = (crashes + now).takeLast(LIMIT)

    /** Une heure « dans le futur » vient d'une horloge remise à l'heure : elle ne compte pas. */
    fun looping(crashes: List<Long>, now: Long): Boolean = crashes.count { now - it in 0..WINDOW_MS } >= LIMIT
}

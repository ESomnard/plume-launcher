package com.plume.launcher.engine

import java.time.Instant
import java.time.ZoneId

/** Un launcher reste ouvert des jours entiers : dit si ce qu'il a lu des apps et des statistiques a trop vieilli. */
enum class Freshness {
    FRESH,

    /** Les statistiques décident du classement et des suggestions : à relire plusieurs fois par jour. */
    OLD_USAGE,

    /** Nouveau jour : les icônes aussi, celle de l'agenda affiche la date. */
    NEW_DAY;

    companion object {
        private const val USAGE_MS = 6 * 3_600_000L

        fun of(readAt: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Freshness {
            fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            return when {
                day(readAt) != day(now) -> NEW_DAY
                now - readAt >= USAGE_MS -> OLD_USAGE
                else -> FRESH
            }
        }
    }
}

package com.plume.launcher.engine

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** Une ville des horloges du monde : son nom et son fuseau horaire (« Asia/Tokyo »). */
data class WorldCity(val name: String, val zone: String)

object WorldClocks {
    /** Au-delà, les heures ne tiennent plus côte à côte. */
    const val MAX = 4

    val DEFAULT = listOf(
        WorldCity("Paris", "Europe/Paris"), WorldCity("New York", "America/New_York"),
        WorldCity("Tokyo", "Asia/Tokyo"), WorldCity("Sydney", "Australia/Sydney"),
    )

    fun format(cities: List<WorldCity>): String = cities.joinToString("\n") { it.name.replace('|', ' ').replace('\n', ' ') + "|" + it.zone }

    /** Relit [format] ; une ville au fuseau inconnu de ce téléphone est ignorée. */
    fun parse(raw: String): List<WorldCity> = raw.split('\n').mapNotNull { line ->
        val (name, zone) = line.split('|').takeIf { it.size == 2 } ?: return@mapNotNull null
        WorldCity(name, zone).takeIf { name.isNotBlank() && isZone(zone) }
    }.take(MAX)

    fun isZone(zone: String) = runCatching { ZoneId.of(zone) }.isSuccess

    /** Décalage avec [here] : « +7 h », « −5 h 30 » ; vide s'il est la même heure. */
    fun shift(zone: ZoneId, here: ZoneId, now: Instant): String {
        val minutes = (zone.rules.getOffset(now).totalSeconds - here.rules.getOffset(now).totalSeconds) / 60
        if (minutes == 0) return ""
        val rest = abs(minutes) % 60
        return (if (minutes > 0) "+" else "−") + abs(minutes) / 60 + " h" + if (rest > 0) " $rest" else ""
    }
}

package com.plume.launcher.engine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Libellés de l'agenda, calculés en jours du calendrier (et non en tranches de 24 h). */
object AgendaMath {
    private val hour = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)
    private val weekday = DateTimeFormatter.ofPattern("EEE", Locale.FRANCE)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)

    /** Android enregistre les journées entières à minuit UTC, quel que soit le fuseau du téléphone. */
    private fun date(ms: Long, allDay: Boolean, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(ms).atZone(if (allDay) ZoneOffset.UTC else zone).toLocalDate()

    /** L'événement est-il terminé ? */
    fun isOver(end: Long, allDay: Boolean, now: Long, zone: ZoneId): Boolean =
        if (allDay) !date(end, true, zone).isAfter(date(now, false, zone)) else end <= now

    /** « Auj. 14:30 », « Demain », « Ven. 09:00 », « En cours »… */
    fun whenLabel(begin: Long, end: Long, allDay: Boolean, now: Long, zone: ZoneId): String {
        val start = date(begin, allDay, zone)
        val days = ChronoUnit.DAYS.between(date(now, false, zone), start)
        if (!allDay && begin <= now && now < end) return "En cours"
        val day = when {
            days <= 0 -> "Auj."
            days == 1L -> "Demain"
            days < 7 -> weekday.format(start).replaceFirstChar { it.uppercase() }
            else -> dayMonth.format(start)
        }
        return if (allDay) day else day + " " + hour.format(Instant.ofEpochMilli(begin).atZone(zone))
    }
}

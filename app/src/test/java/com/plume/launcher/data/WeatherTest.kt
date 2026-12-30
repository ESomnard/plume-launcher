package com.plume.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherTest {

    /** Réponse d'Open-Meteo réduite à ce que Plume lit : une journée, 14 h 15 sur place. */
    private fun answer(rain: List<Int>?): String {
        val times = (0 until 24).joinToString(",") { "\"2026-12-25T%02d:00\"".format(it) }
        val temps = (0 until 24).joinToString(",") { "${it / 2.0}" }
        val wet = rain?.let { ""","precipitation_probability":[${it.joinToString(",")}]""" }.orEmpty()
        return """{"current":{"time":"2026-12-25T14:15","temperature_2m":7.4,"weather_code":3,"is_day":1},
            "daily":{"temperature_2m_min":[2.6],"temperature_2m_max":[8.5]},"hourly":{"time":[$times],"temperature_2m":[$temps]$wet}}"""
    }

    @Test
    fun readsTheNextHoursOnly() {
        val w = WeatherRepository.parse(answer(null), "Lyon")
        assertEquals(7, w.temp)
        assertEquals(3, w.min)
        assertEquals(9, w.max)
        assertEquals(listOf(15, 16, 17, 18, 19, 20), w.hourly.map { it.first })
        assertNull("sans prévision de pluie, rien n'est annoncé", w.rainHour)
    }

    @Test
    fun announcesTheFirstRainyHourToCome() {
        // Pluie sûre ce matin (passée), possible à 16 h, probable à 18 h.
        val rain = List(24) { h -> when (h) { in 6..9 -> 100; 16 -> 40; in 18..20 -> 80; else -> 0 } }
        assertEquals(18, WeatherRepository.parse(answer(rain), "Lyon").rainHour)
    }
}

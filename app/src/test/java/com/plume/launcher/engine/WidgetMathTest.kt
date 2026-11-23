package com.plume.launcher.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WidgetMathTest {
    private fun utc(y: Int, m: Int, d: Int, h: Int = 12) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear(); set(y, m - 1, d, h, 0, 0)
    }

    @Test
    fun knownMoonPhases() {
        // Pleine lune le 25 décembre 2023, nouvelle lune le 11 janvier 2024.
        assertEquals("🌕", WidgetMath.moonPhase(utc(2023, 12, 27, 0).timeInMillis).emoji)
        assertTrue(WidgetMath.moonPhase(utc(2023, 12, 27, 0).timeInMillis).illumination > 90)
        assertEquals("🌑", WidgetMath.moonPhase(utc(2024, 1, 11, 12).timeInMillis).emoji)
        assertTrue(WidgetMath.moonPhase(utc(2024, 1, 11, 12).timeInMillis).illumination < 5)
    }

    @Test
    fun progressValues() {
        val p = WidgetMath.progress(utc(2025, 1, 1, 12))
        assertEquals(0.5f, p.day, 0.001f)
        assertEquals(0.5f / 365f, p.year, 0.0001f)
        // Mercredi 1er janvier 2025 midi : 2,5 jours écoulés sur 7.
        assertEquals(2.5f / 7f, p.week, 0.001f)
        val end = WidgetMath.progress(utc(2025, 12, 31, 23))
        assertTrue(end.year > 0.99f)
    }

    @Test
    fun quotesChangeEveryDay() {
        assertNotEquals(WidgetMath.quoteOfDay(10), WidgetMath.quoteOfDay(11))
        assertEquals(WidgetMath.quoteOfDay(5), WidgetMath.quoteOfDay(5))
        WidgetMath.quoteOfDay(-3) // ne plante pas
    }

    @Test
    fun weatherCodes() {
        assertEquals("Pluie", WidgetMath.weather(63).second)
        assertEquals("🌙", WidgetMath.weather(0, night = true).first)
        assertEquals("Orage", WidgetMath.weather(95).second)
    }

    @Test
    fun dynamicText() {
        val v = mapOf("batterie" to "87 %", "pas" to "4 210")
        assertEquals("Batterie : 87 % · 4 210 pas", WidgetMath.resolve("Batterie : {batterie} · {pas} pas", v))
        assertEquals("{inconnu} reste", WidgetMath.resolve("{inconnu} reste", v))
        assertEquals("87 %", WidgetMath.resolve("{ BATTERIE }", v))
    }
}

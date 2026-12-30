package com.plume.launcher.engine

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class WorldClocksTest {
    private val paris = ZoneId.of("Europe/Paris")

    private fun shift(zone: String, day: String = "2026-01-15") = WorldClocks.shift(ZoneId.of(zone), paris, Instant.parse("${day}T12:00:00Z"))

    @Test
    fun saysHowFarEachCityIs() {
        assertEquals("+8 h", shift("Asia/Tokyo"))
        assertEquals("−6 h", shift("America/New_York"))
        assertEquals("+4 h 30", shift("Asia/Kolkata"))
        assertEquals("−4 h 30", shift("America/St_Johns"))
        assertEquals("", shift("Europe/Berlin"))
    }

    @Test
    fun followsSummerTime() = assertEquals("+7 h", shift("Asia/Tokyo", "2026-07-15"))

    @Test
    fun citiesSurviveARestart() {
        assertEquals(WorldClocks.DEFAULT, WorldClocks.parse(WorldClocks.format(WorldClocks.DEFAULT)))
        assertEquals(emptyList<WorldCity>(), WorldClocks.parse(WorldClocks.format(emptyList())))
        assertEquals(listOf(WorldCity("A B", "Asia/Tokyo")), WorldClocks.parse(WorldClocks.format(listOf(WorldCity("A|B", "Asia/Tokyo")))))
    }

    @Test
    fun unreadableCitiesAreIgnored() =
        assertEquals(listOf(WorldCity("Tokyo", "Asia/Tokyo")), WorldClocks.parse("Atlantide|Mer/Atlantide\nTokyo|Asia/Tokyo\nn'importe quoi\n|Asia/Tokyo"))
}

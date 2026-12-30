package com.plume.launcher.engine

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class FreshnessTest {
    private val paris = ZoneId.of("Europe/Paris")
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute).atZone(paris).toInstant().toEpochMilli()
    private fun of(read: Long, now: Long) = Freshness.of(read, now, paris)

    @Test
    fun usageIsReadAgainAfterSixHours() {
        assertEquals(Freshness.FRESH, of(at(25, 8), at(25, 13, 59)))
        assertEquals(Freshness.OLD_USAGE, of(at(25, 8), at(25, 14)))
    }

    @Test
    fun aNewDayReloadsEverythingEvenAfterAFewMinutes() {
        assertEquals(Freshness.NEW_DAY, of(at(25, 23, 50), at(26, 0, 5)))
        // Jamais lu, ou horloge du téléphone reculée d'un jour.
        assertEquals(Freshness.NEW_DAY, of(0, at(25, 12)))
        assertEquals(Freshness.NEW_DAY, of(at(26, 9), at(25, 9)))
    }
}

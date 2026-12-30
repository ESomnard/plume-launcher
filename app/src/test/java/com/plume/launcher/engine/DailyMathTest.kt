package com.plume.launcher.engine

import com.plume.launcher.engine.ScreenTime.Event
import com.plume.launcher.engine.ScreenTime.Kind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pas, temps d'écran et agenda. */
class DailyMathTest {

    // ------------------------------------------------------------------ Pas
    @Test
    fun stepsAddUpDuringTheDay() {
        var s = StepMath.update(null, 5000, 10)
        assertEquals(0, s.steps)
        s = StepMath.update(s, 5300, 10)
        assertEquals(300, s.steps)
        s = StepMath.update(s, 5450, 10)
        assertEquals(450, s.steps)
    }

    @Test
    fun rebootDoesNotEraseSteps() {
        val s = StepMath.update(StepMath.State(10, 9000, 4000), 120, 10)
        assertEquals(4120, s.steps)
    }

    @Test
    fun newDayStartsOver() {
        val evening = StepMath.State(10, 9000, 7000)
        assertEquals(250, StepMath.update(evening, 9250, 11).steps)
        assertEquals(0, StepMath.update(evening, 20000, 15).steps)
        assertEquals(0, StepMath.today(evening, 11))
        assertEquals(7000, StepMath.today(evening, 10))
    }

    // ------------------------------------------------------------------ Temps d'écran
    @Test
    fun screenTimeFollowsOpeningsAndClosings() {
        val t = ScreenTime.byApp(
            listOf(
                Event("a", Kind.RESUME, 100), Event("a", Kind.PAUSE, 160),
                Event("b", Kind.RESUME, 170), Event("a", Kind.RESUME, 200),
                Event("a", Kind.SCREEN_OFF, 250), Event("a", Kind.PAUSE, 260),
            ), 0, 1000,
        )
        assertEquals(mapOf("a" to 110L, "b" to 30L), t)
    }

    @Test
    fun screenTimeCoversTheEdges() {
        // Déjà ouverte à minuit, puis une app encore ouverte maintenant.
        val t = ScreenTime.byApp(listOf(Event("a", Kind.PAUSE, 50), Event("b", Kind.RESUME, 900)), 0, 1000)
        assertEquals(mapOf("a" to 50L, "b" to 100L), t)
        assertTrue(ScreenTime.byApp(emptyList(), 0, 1000).isEmpty())
    }

    @Test
    fun averageUsesTheDaysReallyCovered() {
        val day = 86_400_000L
        assertEquals(14, ScreenTime.daysCovered(0, 14 * day))
        assertEquals(3, ScreenTime.daysCovered(5 * day, 8 * day - 3_600_000))
        // Téléphone neuf, ou dates sans queue ni tête : jamais de division par zéro.
        assertEquals(1, ScreenTime.daysCovered(0, 3_600_000))
        assertEquals(1, ScreenTime.daysCovered(day, 0))
    }

    // ------------------------------------------------------------------ Agenda
    private val paris = ZoneId.of("Europe/Paris")
    private val newYork = ZoneId.of("America/New_York")
    private fun at(z: ZoneId, d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(z).toInstant().toEpochMilli()
    private fun utcDay(d: Int) = LocalDate.of(2026, 12, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private fun label(b: Long, e: Long, now: Long, allDay: Boolean = false, z: ZoneId = paris) = AgendaMath.whenLabel(b, e, allDay, now, z)

    @Test
    fun timedEvents() {
        val now = at(paris, 25, 23, 30)
        assertEquals("Auj. 23:45", label(at(paris, 25, 23, 45), at(paris, 26, 0), now))
        // Dans moins d'une heure, mais demain.
        assertEquals("Demain 00:15", label(at(paris, 26, 0, 15), at(paris, 26, 1), now))
        assertEquals("Dim. 09:00", label(at(paris, 27, 9), at(paris, 27, 10), now))
        assertEquals("En cours", label(at(paris, 25, 22), at(paris, 26, 2), now))
    }

    @Test
    fun allDayEventsUseUtc() {
        val now = at(newYork, 25, 21)
        assertEquals("Auj.", label(utcDay(25), utcDay(26), now, allDay = true, z = newYork))
        assertEquals("Demain", label(utcDay(26), utcDay(27), now, allDay = true, z = newYork))
        // Voyage commencé il y a trois jours : aujourd'hui, pas « demain ».
        assertEquals("Auj.", label(utcDay(22), utcDay(28), at(paris, 25, 8), allDay = true))
    }

    @Test
    fun finishedEventsAreHidden() {
        val now = at(paris, 25, 0, 30)
        assertTrue(AgendaMath.isOver(utcDay(25), true, now, paris))
        assertFalse(AgendaMath.isOver(utcDay(26), true, now, paris))
        assertTrue(AgendaMath.isOver(at(paris, 25, 0, 15), false, now, paris))
        assertFalse(AgendaMath.isOver(at(paris, 25, 1), false, now, paris))
    }
}

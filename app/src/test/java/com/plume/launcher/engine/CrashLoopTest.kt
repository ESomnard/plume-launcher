package com.plume.launcher.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLoopTest {
    private val now = 1_800_000_000_000L

    private fun crashes(vararg secondsAgo: Int) = secondsAgo.fold(emptyList<Long>()) { all, s -> CrashLoop.add(all, now - s * 1000L) }

    @Test
    fun twoCrashesInARowOpenTheSafeScreen() {
        assertFalse(CrashLoop.looping(crashes(), now))
        assertFalse(CrashLoop.looping(crashes(5), now))
        assertTrue(CrashLoop.looping(crashes(10, 5), now))
    }

    @Test
    fun oldCrashesDoNotCount() {
        assertFalse(CrashLoop.looping(crashes(3600, 5), now))
        assertFalse("une fois le calme revenu, l'accueil a de nouveau sa chance", CrashLoop.looping(crashes(10, 5), now + 180_000))
        assertFalse("horloge reculée", CrashLoop.looping(crashes(10, 5), now - 3_600_000))
    }

    @Test
    fun keepsOnlyTheLastOnes() = assertEquals(listOf(now - 2000, now - 1000), crashes(9, 8, 2, 1))
}

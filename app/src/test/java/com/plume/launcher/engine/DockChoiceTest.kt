package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.Customization
import com.plume.launcher.model.UsageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockChoiceTest {
    @Test
    fun addsAndRemoves() {
        assertEquals(listOf("a", "b", "c"), DockChoice.toggle(listOf("a", "b"), "c"))
        assertEquals(listOf("a"), DockChoice.toggle(listOf("a", "b"), "b"))
    }

    @Test
    fun refusesBeyondMax() {
        val full = listOf("a", "b", "c")
        assertEquals(full, DockChoice.toggle(full, "d", max = 3))
        assertEquals(listOf("a", "c"), DockChoice.toggle(full, "b", max = 3))
    }

    @Test
    fun everyAppFitsInTheDock() {
        for (room in listOf(270f, 328f, 368f, 540f)) for (scale in listOf(0.6f, 1f, 1.2f, 1.5f)) for (spacing in listOf(22f, 36f)) {
            for (n in 1..DockChoice.MAX) {
                val fit = DockChoice.fit(room, n, 52 * scale, spacing)
                assertTrue("$n apps dans $room dp", fit.cell * n <= room + 0.01f && fit.icon < fit.cell && fit.icon <= 52 * scale)
            }
        }
    }

    @Test
    fun iconsShrinkOnlyWhenTheDockIsFull() {
        assertEquals(DockChoice.Fit(74f, 52), DockChoice.fit(368f, 4, 52f, 22f))
        assertEquals(51, DockChoice.fit(368f, 6, 62.4f, 22f).icon)
    }

    @Test
    fun chosenDockReplacesSuggestions() {
        val apps = (1..10).map { AppEntry("app$it", "App $it", AppCategory.OTHER, null) }
        val d = DesignEngine.build(Answers(), apps, UsageSnapshot(), null, Customization(dockPinned = listOf("app9", "app2", "absente")))
        assertEquals(listOf("app9", "app2"), d.dockApps)
        assertEquals(false, "app9" in d.homeApps)
    }
}

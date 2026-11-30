package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.Customization
import com.plume.launcher.model.UsageSnapshot
import org.junit.Assert.assertEquals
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
    fun chosenDockReplacesSuggestions() {
        val apps = (1..10).map { AppEntry("app$it", "App $it", AppCategory.OTHER, null) }
        val d = DesignEngine.build(Answers(), apps, UsageSnapshot(), null, Customization(dockPinned = listOf("app9", "app2", "absente")))
        assertEquals(listOf("app9", "app2"), d.dockApps)
        assertEquals(false, "app9" in d.homeApps)
    }
}

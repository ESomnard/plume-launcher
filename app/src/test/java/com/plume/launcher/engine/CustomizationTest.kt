package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.Customization
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.Interest
import com.plume.launcher.model.Style
import com.plume.launcher.model.UsageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomizationTest {
    private val apps = (1..14).map { AppEntry("app$it", "App $it", AppCategory.OTHER, null) }
    private fun build(c: Customization = Customization(), a: Answers = Answers()) =
        DesignEngine.build(a, apps, UsageSnapshot(), null, c)

    @Test
    fun layoutPresetsProvideDefaults() {
        val d = build(Customization(layout = HomeLayout.TERMINAL))
        assertEquals(HomeLayout.TERMINAL, d.layout)
        assertEquals(FontStyle.MONO, d.font)
        assertEquals(ClockStyle.TERMINAL, d.clock)
        assertEquals(DockStyle.NONE, d.dock)
        // Couleur signature verte du terminal.
        assertTrue(ColorUtils.toHsv(d.accent)[0] in 90f..130f)
    }

    @Test
    fun manualSettingsOverridePreset() {
        val d = build(
            Customization(
                layout = HomeLayout.TERMINAL, font = FontStyle.SERIF, clock = ClockStyle.ANALOG,
                iconShape = IconShape.DROP, columns = 6, iconSize = 1.3f, corner = 4, accent = 0xFFFF0000.toInt(),
            )
        )
        assertEquals(FontStyle.SERIF, d.font)
        assertEquals(ClockStyle.ANALOG, d.clock)
        assertEquals(IconShape.DROP, d.iconShape)
        assertEquals(6, d.columns)
        assertEquals(1.3f, d.iconScale)
        assertEquals(4, d.cornerRadius)
        assertEquals(0f, ColorUtils.toHsv(d.accent)[0], 5f)
    }

    @Test
    fun hiddenAppsDisappearEverywhere() {
        val d = build(Customization(hidden = setOf("app1", "app2")))
        assertFalse("app1" in d.dockApps || "app1" in d.homeApps || "app1" in d.ranking)
        assertEquals(setOf("app1", "app2"), d.hidden)
    }

    @Test
    fun pinnedAppsAreRespected() {
        val d = build(Customization(pinned = listOf("app14", "app13"), dockPinned = listOf("app12")))
        assertEquals(listOf("app12"), d.dockApps)
        assertEquals(listOf("app14", "app13"), d.homeApps)
    }

    @Test
    fun columnsAreClamped() {
        assertEquals(7, build(Customization(columns = 42)).columns)
        assertEquals(3, build(Customization(columns = 1)).columns)
    }

    @Test
    fun renamedLabelsAreExposed() {
        assertEquals("Boulot", build(Customization(renamed = mapOf("app1" to "Boulot"))).labels["app1"])
    }

    @Test
    fun recommendLayoutFollowsProfile() {
        assertEquals(HomeLayout.TEXT, DesignEngine.recommendLayout(Answers(focusMode = true)).first)
        assertEquals(HomeLayout.LIST, DesignEngine.recommendLayout(Answers(style = Style.MINIMAL)).first)
        assertEquals(HomeLayout.BENTO, DesignEngine.recommendLayout(Answers(interests = setOf(Interest.WORK))).first)
        assertEquals(HomeLayout.TILES, DesignEngine.recommendLayout(Answers(interests = setOf(Interest.CREATIVE), style = Style.COLORFUL)).first)
        assertEquals(HomeLayout.ORBIT, DesignEngine.recommendLayout(Answers(interests = setOf(Interest.MEDIA))).first)
        assertEquals(HomeLayout.GLASS, DesignEngine.recommendLayout(Answers()).first)
    }

    @Test
    fun autoLayoutIsRecommended() {
        val d = build(a = Answers(style = Style.MINIMAL))
        assertEquals(HomeLayout.LIST, d.layout)
        assertTrue(d.insights.any { it.contains("Niagara") })
    }
}

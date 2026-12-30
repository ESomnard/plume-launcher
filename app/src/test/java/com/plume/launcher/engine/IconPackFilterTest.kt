package com.plume.launcher.engine

import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.Customization
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.Answers
import com.plume.launcher.model.UsageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconPackFilterTest {
    private fun tag(name: String, vararg attrs: Pair<String, String>) = name to attrs.toMap()

    @Test
    fun componentKeyNormalizesFormats() {
        assertEquals("com.a/com.a.Main", IconPackFilter.componentKey("ComponentInfo{com.a/com.a.Main}"))
        assertEquals("com.a/com.a.Main", IconPackFilter.componentKey("ComponentInfo{com.a/.Main}"))
        assertEquals("com.a/com.a.Main", IconPackFilter.componentKey("  ComponentInfo{ com.a/com.a.Main } "))
        assertNull(IconPackFilter.componentKey("ComponentInfo{com.a}"))
        assertNull(IconPackFilter.componentKey("ComponentInfo{/x}"))
        assertNull(IconPackFilter.componentKey("ComponentInfo{com.a/}"))
        assertNull(IconPackFilter.componentKey(null))
    }

    @Test
    fun parsesItemsAndWrapping() {
        val f = IconPackFilter.parse(sequenceOf(
            tag("resources"),
            tag("iconback", "img2" to "back2", "img1" to "back1"),
            tag("iconmask", "img1" to "mask"),
            tag("iconupon", "img1" to "upon"),
            tag("scale", "factor" to "0.75"),
            tag("item", "component" to "ComponentInfo{com.whatsapp/com.whatsapp.Main}", "drawable" to "whatsapp"),
            tag("item", "component" to "ComponentInfo{com.whatsapp/com.whatsapp.Main}", "drawable" to "doublon"),
            tag("item", "component" to ":CALENDAR", "drawable" to "calendar"),
            tag("item", "component" to "ComponentInfo{com.x/.A}", "drawable" to ""),
        ))
        assertEquals(mapOf("com.whatsapp/com.whatsapp.Main" to "whatsapp"), f.icons)
        assertEquals(listOf("back1", "back2"), f.backs)
        assertEquals("mask", f.mask)
        assertEquals("upon", f.upon)
        assertEquals(0.75f, f.scale, 0.001f)
        assertTrue(f.canWrap)
    }

    @Test
    fun fallsBackToSamePackage() {
        val f = IconPackFilter.parse(sequenceOf(tag("item", "component" to "ComponentInfo{com.a/com.a.Old}", "drawable" to "a")))
        assertEquals("a", f.drawableFor("com.a", "com.a.Old"))
        assertEquals("a", f.drawableFor("com.a", "com.a.New"))
        assertNull(f.drawableFor("com.b", "com.b.Main"))
        assertFalse(f.canWrap)
    }

    @Test
    fun calendarIconsFollowTheDay() {
        val f = IconPackFilter.parse(sequenceOf(
            tag("item", "component" to "ComponentInfo{com.agenda/com.agenda.Main}", "drawable" to "agenda"),
            tag("calendar", "component" to "ComponentInfo{com.agenda/.Main}", "prefix" to "agenda_"),
            tag("calendar", "component" to "ComponentInfo{com.autre/.Main}", "prefix" to " "),
        ))
        assertEquals("agenda_25", f.calendarFor("com.agenda", "com.agenda.Main", 25))
        assertEquals("agenda_1", f.calendarFor("com.agenda", "com.agenda.Nouvelle", 1))
        // Le dessin fixe reste connu : il sert si celui du jour manque dans le pack.
        assertEquals("agenda", f.drawableFor("com.agenda", "com.agenda.Main"))
        assertNull(f.calendarFor("com.autre", "com.autre.Main", 25))
    }

    @Test
    fun invalidScaleIgnored() {
        assertEquals(1f, IconPackFilter.parse(sequenceOf(tag("scale", "factor" to "abc"))).scale, 0f)
        assertEquals(1f, IconPackFilter.parse(sequenceOf(tag("scale", "factor" to "9"))).scale, 0f)
    }

    @Test
    fun packKeepsIconsUncutUnlessShapeChosen() {
        val apps = (1..8).map { AppEntry("app$it", "App $it", AppCategory.OTHER, null) }
        fun shape(c: Customization) = DesignEngine.build(Answers(), apps, UsageSnapshot(), null, c).iconShape
        assertEquals(IconShape.CIRCLE, shape(Customization(layout = HomeLayout.LIST)))
        assertEquals(IconShape.ORIGINAL, shape(Customization(layout = HomeLayout.LIST, iconPack = "pack")))
        assertEquals(IconShape.DROP, shape(Customization(layout = HomeLayout.LIST, iconPack = "pack", iconShape = IconShape.DROP)))
    }
}

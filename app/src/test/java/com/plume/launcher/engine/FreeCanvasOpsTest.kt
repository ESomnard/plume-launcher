package com.plume.launcher.engine

import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FreeCanvas
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.LauncherDesign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeCanvasOpsTest {
    private fun el(id: String, z: Int = 0) = FreeElement(id, ElementKind.SHAPE, 0.5f, 0.5f, 0.4f, 0.2f, z = z)

    private val design = LauncherDesign(
        accent = 0xFF6C63FF.toInt(), dark = true, columns = 4, iconScale = 1f, leftHanded = false, cornerRadius = 18,
        colorfulBackground = true, dockApps = listOf("d1", "d2", "d3", "d4"), homeApps = (1..8).map { "h$it" },
        widgets = emptyList(), musicApp = null, drawerCategories = emptyList(), ranking = emptyList(), insights = emptyList(),
    )

    @Test
    fun starterCopiesCurrentHome() {
        val c = FreeCanvasOps.starter(design)
        assertEquals(1, c.elements.count { it.kind == ElementKind.CLOCK })
        assertEquals(12, c.elements.count { it.kind == ElementKind.APP })
        assertTrue(c.elements.all { it.x in 0f..1f && it.y in 0f..1f })
        assertEquals(c.elements.size, c.elements.map { it.id }.toSet().size)
    }

    @Test
    fun addPutsOnTop() {
        val c = FreeCanvasOps.add(FreeCanvas(listOf(el("a", 5))), el("b"))
        assertEquals(6, c.find("b")!!.z)
        assertEquals("b", c.sorted.last().id)
    }

    @Test
    fun layering() {
        var c = FreeCanvas(listOf(el("a", 0), el("b", 1), el("c", 2)))
        c = FreeCanvasOps.bringToFront(c, "a")
        assertEquals("a", c.sorted.last().id)
        c = FreeCanvasOps.sendToBack(c, "c")
        assertEquals("c", c.sorted.first().id)
    }

    @Test
    fun duplicateAndRemove() {
        val (c, id) = FreeCanvasOps.duplicate(FreeCanvas(listOf(el("a"))), "a")
        assertNotNull(id)
        assertEquals(2, c.elements.size)
        assertNotEquals(c.find("a")!!.x, c.find(id)!!.x)
        val r = FreeCanvasOps.remove(c, "a")
        assertNull(r.find("a"))
        assertEquals(1, r.elements.size)
    }

    @Test
    fun transformMovesScalesAndRotates() {
        val e = el("a")
        val t = FreeCanvasOps.transform(e, 100f, 0f, 2f, 30f, 1000f, 2000f)
        assertEquals(0.6f, t.x, 0.001f)
        assertEquals(0.8f, t.w, 0.001f)
        assertEquals(30f, t.rotation, 0.001f)
        // Un élément tourné de 90° : glisser « vers sa droite » le fait descendre à l'écran.
        val r = FreeCanvasOps.transform(e.copy(rotation = 90f), 100f, 0f, 1f, 0f, 1000f, 1000f)
        assertEquals(0.5f, r.x, 0.001f)
        assertEquals(0.6f, r.y, 0.001f)
    }

    @Test
    fun transformKeepsElementOnScreenAndSizeSane() {
        val t = FreeCanvasOps.transform(el("a"), 99999f, -99999f, 100f, 0f, 1000f, 1000f)
        assertEquals(1f, t.x)
        assertEquals(0f, t.y)
        assertTrue(t.w <= 2f)
    }

    @Test
    fun snapping() {
        assertEquals(0.5f, FreeCanvasOps.snap(0.51f), 0.0001f)
        val s = FreeCanvasOps.snapElement(el("a").copy(x = 0.33f, rotation = 44f))
        assertEquals(45f, s.rotation, 0.001f)
        assertEquals(8f / 24f, s.x, 0.0001f)
        // Loin d'un multiple de 15° : l'angle libre est conservé.
        assertEquals(37f, FreeCanvasOps.snapElement(el("a").copy(rotation = 37f)).rotation, 0.001f)
    }

    @Test
    fun hitTestFindsTopmostAndHandlesRotation() {
        // Rectangle large et plat au centre (400×100 px sur un écran 1000×2000).
        val wide = FreeElement("w", ElementKind.SHAPE, 0.5f, 0.5f, 0.4f, 0.1f, z = 0)
        val c = FreeCanvas(listOf(wide, FreeElement("top", ElementKind.SHAPE, 0.5f, 0.5f, 0.1f, 0.1f, z = 3)))
        assertEquals("top", FreeCanvasOps.hitTest(c, 500f, 1000f, 1000f, 2000f, margin = 0f))
        assertEquals("w", FreeCanvasOps.hitTest(c, 680f, 1000f, 1000f, 2000f, margin = 0f))
        assertNull(FreeCanvasOps.hitTest(c, 500f, 1180f, 1000f, 2000f, margin = 0f))
        // Tourné de 90°, le rectangle devient vertical.
        val r = FreeCanvas(listOf(wide.copy(rotation = 90f)))
        assertEquals("w", FreeCanvasOps.hitTest(r, 500f, 1180f, 1000f, 2000f, margin = 0f))
        assertNull(FreeCanvasOps.hitTest(r, 680f, 1000f, 1000f, 2000f, margin = 0f))
    }

    @Test
    fun screenSpacePanIgnoresRotation() {
        val t = FreeCanvasOps.transform(el("a").copy(rotation = 90f), 100f, 0f, 1f, 0f, 1000f, 1000f, screenSpace = true)
        assertEquals(0.6f, t.x, 0.001f)
        assertEquals(0.5f, t.y, 0.001f)
    }

    @Test
    fun normalizeAngles() {
        assertEquals(-170f, FreeCanvasOps.normalize(190f), 0.001f)
        assertEquals(10f, FreeCanvasOps.normalize(370f), 0.001f)
    }
}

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
    fun starterTextsUseTheReadableColor() {
        val black = 0xFF000000.toInt()
        val c = FreeCanvasOps.starter(design, ink = black)
        val texts = c.elements.filter { it.kind == ElementKind.DATE || (it.kind == ElementKind.APP && it.showLabel) }
        assertEquals(9, texts.size)
        assertTrue(texts.all { it.color == black })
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
    fun gridIsSquareAndCentred() {
        // Écran deux fois plus haut que large : un cran vertical = la moitié d'un cran horizontal, en part d'écran.
        val e = FreeCanvasOps.snapElement(el("a").copy(x = 0.52f, y = 0.512f), aspect = 2f)
        assertEquals(0.5f + 0f, e.x, 0.0001f)
        assertEquals(0.5f + FreeCanvasOps.GRID / 2, e.y, 0.0001f)
        // Agrandir avec la poignée ne doit pas déplacer l'élément.
        val resized = FreeCanvasOps.snapElement(el("a").copy(x = 0.513f, y = 0.507f, rotation = 2f), aspect = 2f, position = false)
        assertEquals(0.513f, resized.x, 0.0001f)
        assertEquals(0f, resized.rotation, 0.0001f)
    }

    @Test
    fun handleFollowsRotationAndStaysOnScreen() {
        // 400 × 200 px au centre d'un écran 1000 × 2000 : coin bas droit en (700, 1100).
        val (x, y) = FreeCanvasOps.handle(el("a"), 1000f, 2000f, 0f)
        assertEquals(700f, x, 0.5f)
        assertEquals(1100f, y, 0.5f)
        // Tourné de 90°, ce coin passe en bas à gauche.
        val (rx, ry) = FreeCanvasOps.handle(el("a").copy(rotation = 90f), 1000f, 2000f, 0f)
        assertEquals(400f, rx, 0.5f)
        assertEquals(1200f, ry, 0.5f)
        // Un élément plus grand que l'écran garde une poignée attrapable.
        val (bx, by) = FreeCanvasOps.handle(el("a").copy(w = 2f, h = 3f, y = 0.9f), 1000f, 2000f, 40f)
        assertEquals(960f, bx, 0.5f)
        assertEquals(1960f, by, 0.5f)
    }

    @Test
    fun pullingTheHandleResizesAndTurns() {
        // Deux fois plus loin du centre (500, 1000), dans la même direction.
        val (zoom, turn) = FreeCanvasOps.pull(el("a"), 600f, 1000f, 700f, 1000f, 1000f, 2000f)
        assertEquals(2f, zoom, 0.001f)
        assertEquals(0f, turn, 0.001f)
        // Un quart de tour dans le sens des aiguilles d'une montre.
        assertEquals(90f, FreeCanvasOps.pull(el("a"), 600f, 1000f, 500f, 1100f, 1000f, 2000f).second, 0.01f)
        // De part et d'autre de la gauche (±180°), l'angle ne fait pas un tour complet.
        assertEquals(-20f, FreeCanvasOps.pull(el("a"), 401.5f, 1017.4f, 401.5f, 982.6f, 1000f, 2000f).second.let { -kotlin.math.abs(it) }, 0.5f)
        // Doigt sur le centre : rien ne bouge.
        assertEquals(1f to 0f, FreeCanvasOps.pull(el("a"), 500f, 1000f, 700f, 1000f, 1000f, 2000f))
    }

    @Test
    fun newElementsNeverCoverOldOnes() {
        fun overlap(a: FreeElement, b: FreeElement) =
            kotlin.math.abs(a.x - b.x) < (a.w + b.w) * 0.46f && kotlin.math.abs(a.y - b.y) * 2.2f < (a.h + b.h) * 0.46f
        var c = FreeCanvas()
        repeat(16) { i ->
            val (x, y) = FreeCanvasOps.freeSpot(c, 0.18f, 0.22f, 2.2f, columns = 4)
            c = FreeCanvasOps.add(c, FreeElement("a$i", ElementKind.APP, x, y, 0.18f, 0.22f))
        }
        val els = c.elements
        els.forEachIndexed { i, a -> els.drop(i + 1).forEach { b -> assertTrue("${a.id} et ${b.id}", !overlap(a, b)) } }
        // La première ligne est au milieu, bien alignée.
        assertEquals(listOf(0.125f, 0.375f, 0.625f, 0.875f), els.take(4).map { it.x })
        assertEquals(1, els.take(4).map { it.y }.toSet().size)
        // Un décor n'empêche pas de poser quelque chose dessus.
        val decor = FreeCanvas(listOf(FreeElement("d", ElementKind.SHAPE, 0.5f, 0.5f, 1f, 2.2f)))
        assertEquals(0.5f to 0.5f, FreeCanvasOps.freeSpot(decor, 0.2f, 0.2f, 2.2f))
        // Écran plein : au milieu plutôt que nulle part.
        val full = FreeCanvas(listOf(FreeElement("f", ElementKind.WIDGET, 0.5f, 0.5f, 1f, 2.2f)))
        assertEquals(0.5f to 0.5f, FreeCanvasOps.freeSpot(full, 0.2f, 0.2f, 2.2f))
    }

    @Test
    fun normalizeAngles() {
        assertEquals(-170f, FreeCanvasOps.normalize(190f), 0.001f)
        assertEquals(10f, FreeCanvasOps.normalize(370f), 0.001f)
    }

    /** Fond sombre → clair → sombre : les textes restent lisibles, puis retrouvent exactement leurs couleurs. */
    @Test
    fun inkFollowsTheBackground() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val red = 0xFFFF0000.toInt()
        val c = FreeCanvas(listOf(
            FreeElement("a", ElementKind.TEXT, 0.5f, 0.5f, 0.5f, 0.1f, color = white),
            FreeElement("b", ElementKind.SHAPE, 0.5f, 0.5f, 0.5f, 0.1f, color = black, color2 = red),
            FreeElement("c", ElementKind.CLOCK, 0.5f, 0.5f, 0.5f, 0.1f, color = red, color2 = white),
        ))
        val light = FreeCanvasOps.invertInk(c)
        assertEquals(listOf(black to null, white to red, red to black), light.elements.map { it.color to it.color2 })
        assertEquals(c, FreeCanvasOps.invertInk(light))
    }
}

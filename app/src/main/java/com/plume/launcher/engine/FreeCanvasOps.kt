package com.plume.launcher.engine

import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FreeCanvas
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.LauncherDesign
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Opérations d'édition de la création libre (pures, testables). */
object FreeCanvasOps {

    /** Grille d'aimantation : 1/24 de l'écran. */
    const val GRID = 1f / 24f

    private var counter = 0
    fun newId(): String = "e" + System.nanoTime().toString(36) + (counter++)

    /**
     * Point de départ : l'accueil actuel (horloge, date, apps, dock) recopié en
     * éléments libres, pour que l'utilisateur parte de son design et le déforme.
     * @param aspect hauteur / largeur de l'écran.
     */
    fun starter(design: LauncherDesign, aspect: Float = 2.2f): FreeCanvas {
        val els = mutableListOf<FreeElement>()
        var z = 0
        val accent = design.accent
        els += FreeElement(newId(), ElementKind.CLOCK, 0.5f, 0.14f, 0.8f, 0.24f, z = z++, color = accent)
        els += FreeElement(newId(), ElementKind.DATE, 0.5f, 0.24f, 0.7f, 0.08f, z = z++, color = 0xFFFFFFFF.toInt())
        val cols = 4
        design.homeApps.take(8).forEachIndexed { i, pkg ->
            val c = i % cols
            val r = i / cols
            els += FreeElement(
                newId(), ElementKind.APP, (c + 0.5f) / cols, 0.42f + r * (0.25f / aspect) * 1.25f, 0.17f, 0.21f,
                z = z++, packageName = pkg,
            )
        }
        // Le dock devient une forme « verre » avec les apps posées dessus.
        els += FreeElement(newId(), ElementKind.SHAPE, 0.5f, 0.88f, 0.92f, 0.22f, z = z++, color = 0xFFFFFFFF.toInt(), alpha = 0.18f, corner = 0.35f, glass = true)
        design.dockApps.take(5).forEachIndexed { i, pkg ->
            val n = design.dockApps.size.coerceIn(1, 5)
            els += FreeElement(
                newId(), ElementKind.APP, (i + 0.5f) / n * 0.86f + 0.07f, 0.88f, 0.15f, 0.15f,
                z = z++, packageName = pkg, showLabel = false,
            )
        }
        return FreeCanvas(els)
    }

    fun add(canvas: FreeCanvas, element: FreeElement): FreeCanvas {
        val top = (canvas.elements.maxOfOrNull { it.z } ?: 0) + 1
        return canvas.copy(elements = canvas.elements + element.copy(z = top))
    }

    fun update(canvas: FreeCanvas, id: String, change: (FreeElement) -> FreeElement): FreeCanvas =
        canvas.copy(elements = canvas.elements.map { if (it.id == id) change(it) else it })

    fun remove(canvas: FreeCanvas, id: String): FreeCanvas = canvas.copy(elements = canvas.elements.filter { it.id != id })

    fun duplicate(canvas: FreeCanvas, id: String): Pair<FreeCanvas, String?> {
        val e = canvas.find(id) ?: return canvas to null
        val copy = e.copy(id = newId(), x = (e.x + 0.04f).coerceAtMost(1f), y = (e.y + 0.03f).coerceAtMost(1f))
        return add(canvas, copy) to copy.id
    }

    fun bringToFront(canvas: FreeCanvas, id: String): FreeCanvas {
        val top = (canvas.elements.maxOfOrNull { it.z } ?: 0) + 1
        return update(canvas, id) { it.copy(z = top) }
    }

    fun sendToBack(canvas: FreeCanvas, id: String): FreeCanvas {
        val bottom = (canvas.elements.minOfOrNull { it.z } ?: 0) - 1
        return update(canvas, id) { it.copy(z = bottom) }
    }

    /**
     * Applique un geste : déplacement (en pixels), zoom et rotation.
     * Le déplacement est exprimé dans le repère de l'élément tourné, on le remet
     * dans le repère de l'écran.
     */
    fun transform(
        e: FreeElement, panX: Float, panY: Float, zoom: Float, rotation: Float, screenW: Float, screenH: Float,
        screenSpace: Boolean = false,
    ): FreeElement {
        val rad = if (screenSpace) 0.0 else Math.toRadians(e.rotation.toDouble())
        val dx = (panX * cos(rad) - panY * sin(rad)).toFloat()
        val dy = (panX * sin(rad) + panY * cos(rad)).toFloat()
        val k = zoom.coerceIn(0.5f, 2f)
        return e.copy(
            x = (e.x + dx / screenW).coerceIn(0f, 1f),
            y = (e.y + dy / screenH).coerceIn(0f, 1f),
            w = (e.w * k).coerceIn(0.03f, 2f),
            h = (e.h * k).coerceIn(0.02f, 3f),
            rotation = normalize(e.rotation + rotation),
        )
    }

    /**
     * Élément le plus au-dessus sous le point (px, py) en pixels écran, en tenant
     * compte de la rotation. [margin] agrandit un peu la zone pour les petits éléments.
     */
    fun hitTest(canvas: FreeCanvas, px: Float, py: Float, screenW: Float, screenH: Float, margin: Float = 12f): String? =
        canvas.sorted.reversed().firstOrNull { e ->
            val cx = e.x * screenW
            val cy = e.y * screenH
            val rad = Math.toRadians(-e.rotation.toDouble())
            val dx = px - cx
            val dy = py - cy
            val lx = dx * cos(rad) - dy * sin(rad)
            val ly = dx * sin(rad) + dy * cos(rad)
            kotlin.math.abs(lx) <= e.w * screenW / 2 + margin && kotlin.math.abs(ly) <= e.h * screenW / 2 + margin
        }?.id

    fun normalize(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    fun snap(v: Float, grid: Float = GRID): Float = ((v / grid).roundToInt() * grid).coerceIn(0f, 1f)

    /** Aimante position et rotation (multiples de 15° si proche). */
    fun snapElement(e: FreeElement): FreeElement {
        val r = (e.rotation / 15f).roundToInt() * 15f
        return e.copy(
            x = snap(e.x), y = snap(e.y),
            rotation = if (kotlin.math.abs(r - e.rotation) < 4f) normalize(r) else e.rotation,
        )
    }
}

package com.plume.launcher.engine

import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FreeCanvas
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.LauncherDesign
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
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
     * @param ink couleur lisible sur le fond, pour les textes et le dock.
     */
    fun starter(design: LauncherDesign, aspect: Float = 2.2f, ink: Int = 0xFFFFFFFF.toInt()): FreeCanvas {
        val els = mutableListOf<FreeElement>()
        var z = 0
        val accent = design.accent
        els += FreeElement(newId(), ElementKind.CLOCK, 0.5f, 0.14f, 0.8f, 0.24f, z = z++, color = accent)
        els += FreeElement(newId(), ElementKind.DATE, 0.5f, 0.24f, 0.7f, 0.08f, z = z++, color = ink)
        val cols = 4
        design.homeApps.take(8).forEachIndexed { i, pkg ->
            val c = i % cols
            val r = i / cols
            els += FreeElement(
                newId(), ElementKind.APP, (c + 0.5f) / cols, 0.42f + r * (0.25f / aspect) * 1.25f, 0.17f, 0.21f,
                z = z++, color = ink, packageName = pkg,
            )
        }
        // Le dock devient une forme « verre » avec les apps posées dessus.
        els += FreeElement(newId(), ElementKind.SHAPE, 0.5f, 0.88f, 0.92f, 0.22f, z = z++, color = ink, alpha = 0.18f, corner = 0.35f, glass = true)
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

    /** Échange le blanc et le noir : ce qui se lisait sur un fond sombre se lit sur un fond clair. Les autres couleurs restent. */
    fun invertInk(canvas: FreeCanvas): FreeCanvas {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        fun swap(c: Int) = when (c) { white -> black; black -> white; else -> c }
        return canvas.copy(elements = canvas.elements.map { it.copy(color = swap(it.color), color2 = it.color2?.let(::swap)) })
    }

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
            abs(lx) <= e.w * screenW / 2 + margin && abs(ly) <= e.h * screenW / 2 + margin
        }?.id

    fun normalize(deg: Float): Float {
        var d = deg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    /** Cale une position sur la grille, qui part du milieu de l'écran (le centre est toujours un cran). */
    fun snap(v: Float, grid: Float = GRID): Float = (0.5f + ((v - 0.5f) / grid).roundToInt() * grid).coerceIn(0f, 1f)

    /**
     * Aimante la position (cases carrées : [aspect] = hauteur / largeur) et la rotation
     * (multiples de 15° si elle en est proche).
     */
    fun snapElement(e: FreeElement, aspect: Float = 1f, position: Boolean = true): FreeElement {
        val r = (e.rotation / 15f).roundToInt() * 15f
        return e.copy(
            x = if (position) snap(e.x) else e.x,
            y = if (position) snap(e.y, GRID / aspect) else e.y,
            rotation = if (abs(r - e.rotation) < 4f) normalize(r) else e.rotation,
        )
    }

    /** Poignée d'un élément (pixels) : à [gap] de son coin bas droit, même tourné, et toujours dans l'écran. */
    fun handle(e: FreeElement, screenW: Float, screenH: Float, gap: Float): Pair<Float, Float> {
        val hw = e.w * screenW / 2 + gap
        val hh = e.h * screenW / 2 + gap
        val rad = Math.toRadians(e.rotation.toDouble())
        val x = e.x * screenW + hw * cos(rad) - hh * sin(rad)
        val y = e.y * screenH + hw * sin(rad) + hh * cos(rad)
        return x.toFloat().coerceIn(gap, screenW - gap) to y.toFloat().coerceIn(gap, screenH - gap)
    }

    /** Agrandissement et rotation (degrés) quand le doigt tire la poignée de (ax, ay) à (bx, by). */
    fun pull(e: FreeElement, ax: Float, ay: Float, bx: Float, by: Float, screenW: Float, screenH: Float): Pair<Float, Float> {
        val cx = e.x * screenW
        val cy = e.y * screenH
        val before = hypot(ax - cx, ay - cy)
        val after = hypot(bx - cx, by - cy)
        // Trop près du centre, l'angle n'a plus de sens.
        if (before < 8f || after < 8f) return 1f to 0f
        val turn = Math.toDegrees((atan2(by - cy, bx - cx) - atan2(ay - cy, ax - cx)).toDouble()).toFloat()
        return after / before to normalize(turn)
    }

    /** Ceux-là servent de décor : on peut poser des choses dessus. */
    private val DECOR = setOf(ElementKind.SHAPE, ElementKind.CIRCLE, ElementKind.IMAGE)

    /**
     * Place libre la plus proche du milieu pour un élément de taille w × h (en largeurs d'écran).
     * Avec [columns], les éléments se rangent en lignes de ce nombre de colonnes. Tout est pris : le milieu.
     */
    fun freeSpot(canvas: FreeCanvas, w: Float, h: Float, aspect: Float, columns: Int? = null): Pair<Float, Float> {
        val taken = canvas.elements.filter { it.kind !in DECOR }
        fun free(x: Float, y: Float) = taken.none { abs(it.x - x) < (it.w + w) * 0.47f && abs(it.y - y) * aspect < (it.h + h) * 0.47f }
        val xs = if (columns != null) (0 until columns).map { (it + 0.5f) / columns }
        else (0..24).map { it * GRID }.filter { it - w / 2 >= -0.001f && it + w / 2 <= 1.001f }.ifEmpty { listOf(0.5f) }
        val step = GRID / aspect
        val rows = (0.5f / step).toInt()
        // Ni sous la barre d'état, ni sous la barre de navigation.
        val ys = (-rows..rows).map { 0.5f + it * step }.filter { it - h / aspect / 2 >= 0.06f && it + h / aspect / 2 <= 0.95f }.ifEmpty { listOf(0.5f) }
        val spots = ys.flatMap { y -> xs.map { x -> x to y } }
        val sorted = if (columns != null) spots.sortedWith(compareBy({ abs(it.second - 0.5f) }, { it.second }, { it.first }))
        else spots.sortedBy { (x, y) -> hypot(x - 0.5f, (y - 0.5f) * aspect) }
        return sorted.firstOrNull { free(it.first, it.second) } ?: (0.5f to 0.5f)
    }
}

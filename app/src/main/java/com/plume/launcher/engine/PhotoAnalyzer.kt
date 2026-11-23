package com.plume.launcher.engine

import com.plume.launcher.model.Mood
import com.plume.launcher.model.PhotoAnalysis
import com.plume.launcher.model.Zone
import kotlin.math.abs

/**
 * Analyse une photo choisie comme fond d'écran (pixels réduits, ex. 48×96) pour
 * construire un design adapté : palette, clair/sombre, zones chargées ou calmes,
 * ambiance (qui détermine l'effet animé posé par-dessus).
 */
object PhotoAnalyzer {

    fun analyze(pixels: IntArray, width: Int, height: Int): PhotoAnalysis {
        require(pixels.size >= width * height && width > 0 && height > 0)
        val palette = palette(pixels)
        val lum = pixels.map { ColorUtils.luminance(it) }.average().toFloat()

        // Densité de détails : écart de luminosité entre pixels voisins.
        val lumGrid = FloatArray(width * height) { ColorUtils.luminance(pixels[it]).toFloat() }
        fun busy(x0: Int, x1: Int, y0: Int, y1: Int): Float {
            var sum = 0f
            var n = 0
            for (y in y0 until y1) for (x in x0 until minOf(x1, width - 1)) {
                sum += abs(lumGrid[y * width + x] - lumGrid[y * width + x + 1])
                if (y + 1 < height) sum += abs(lumGrid[y * width + x] - lumGrid[(y + 1) * width + x])
                n++
            }
            return if (n == 0) 0f else sum / n
        }
        val busyness = (busy(0, width, 0, height) * 4f).coerceIn(0f, 1f)

        // L'horloge va dans le tiers (gauche / centre / droite) le plus calme du haut de l'image.
        val top = (height * 0.35f).toInt().coerceAtLeast(1)
        val third = width / 3
        val zones = listOf(
            Zone.START to busy(0, third, 0, top),
            Zone.CENTER to busy(third, 2 * third, 0, top),
            Zone.END to busy(2 * third, width, 0, top),
        )
        val clockAlign = zones.minBy { it.second }.first

        val main = ColorUtils.toHsv(palette.first())
        val avgSat = pixels.map { ColorUtils.toHsv(it)[1] }.average().toFloat()
        val mood = when {
            lum < 0.08f -> Mood.NIGHT
            avgSat < 0.18f -> Mood.SOFT
            avgSat > 0.55f -> Mood.VIVID
            main[0] < 70f || main[0] >= 300f -> Mood.WARM
            else -> Mood.COOL
        }
        return PhotoAnalysis(palette, lum, busyness, clockAlign, mood, saliency(pixels, width, height))
    }

    /**
     * Saillance par case : contraste local + couleur qui se distingue du reste + saturation.
     * Le sujet d'une photo (personne, objet, soleil…) ressort avec des valeurs élevées.
     */
    fun saliency(pixels: IntArray, width: Int, height: Int): List<Float> {
        val gw = PhotoAnalysis.GRID_W
        val gh = PhotoAnalysis.GRID_H
        val mr = pixels.map { ColorUtils.red(it) }.average()
        val mg = pixels.map { ColorUtils.green(it) }.average()
        val mb = pixels.map { ColorUtils.blue(it) }.average()
        val raw = FloatArray(gw * gh)
        for (cy in 0 until gh) for (cx in 0 until gw) {
            val x0 = cx * width / gw
            val x1 = maxOf(x0 + 1, (cx + 1) * width / gw)
            val y0 = cy * height / gh
            val y1 = maxOf(y0 + 1, (cy + 1) * height / gh)
            var r = 0.0; var g = 0.0; var b = 0.0; var sat = 0.0; var contrast = 0.0; var n = 0
            for (y in y0 until minOf(y1, height)) for (x in x0 until minOf(x1, width)) {
                val c = pixels[y * width + x]
                r += ColorUtils.red(c); g += ColorUtils.green(c); b += ColorUtils.blue(c)
                sat += ColorUtils.toHsv(c)[1]
                if (x + 1 < width) contrast += abs(ColorUtils.luminance(c) - ColorUtils.luminance(pixels[y * width + x + 1]))
                if (y + 1 < height) contrast += abs(ColorUtils.luminance(c) - ColorUtils.luminance(pixels[(y + 1) * width + x]))
                n++
            }
            if (n == 0) continue
            r /= n; g /= n; b /= n
            val distinct = kotlin.math.sqrt((r - mr) * (r - mr) + (g - mg) * (g - mg) + (b - mb) * (b - mb)) / 441.7
            raw[cy * gw + cx] = (0.45 * (contrast / n * 6).coerceAtMost(1.0) + 0.4 * (distinct * 2.2).coerceAtMost(1.0) + 0.15 * sat / n).toFloat()
        }
        // Lissage 3×3 pour obtenir des « taches » plutôt que du bruit.
        val smooth = FloatArray(gw * gh)
        for (cy in 0 until gh) for (cx in 0 until gw) {
            var s = 0f; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val x = cx + dx; val y = cy + dy
                if (x in 0 until gw && y in 0 until gh) { s += raw[y * gw + x] * if (dx == 0 && dy == 0) 2f else 1f; n += if (dx == 0 && dy == 0) 2 else 1 }
            }
            smooth[cy * gw + cx] = s / n
        }
        val max = smooth.maxOrNull()?.takeIf { it > 1e-4f } ?: return smooth.map { 0f }
        return smooth.map { it / max }
    }

    /** Jusqu'à 3 couleurs dominantes de teintes différentes ; complétées si la photo est peu colorée. */
    fun palette(pixels: IntArray): List<Int> {
        val weights = DoubleArray(12)
        val rs = DoubleArray(12)
        val gs = DoubleArray(12)
        val bs = DoubleArray(12)
        for (c in pixels) {
            val hsv = ColorUtils.toHsv(c)
            if (hsv[1] < 0.2f || hsv[2] < 0.15f) continue
            val k = (hsv[0] / 30f).toInt().coerceIn(0, 11)
            // Les couleurs vives comptent plus : ce sont elles qui « font » l'image.
            val w = (hsv[1] * hsv[2]).toDouble()
            weights[k] += w
            rs[k] += ColorUtils.red(c) * w
            gs[k] += ColorUtils.green(c) * w
            bs[k] += ColorUtils.blue(c) * w
        }
        val total = weights.sum()
        val picked = weights.indices
            .filter { weights[it] > total * 0.04 }
            .sortedByDescending { weights[it] }
            .take(3)
            .map { k ->
                val w = weights[k]
                // Couleur moyenne de la tranche, ravivée pour faire un bel accent.
                val avg = ColorUtils.argb(255, (rs[k] / w).toInt(), (gs[k] / w).toInt(), (bs[k] / w).toInt())
                val hsv = ColorUtils.toHsv(avg)
                ColorUtils.fromHsv(hsv[0], maxOf(hsv[1], 0.55f), maxOf(hsv[2], 0.75f))
            }
            .toMutableList()
        if (picked.isEmpty()) return listOf(0xFFE0E0E8.toInt(), 0xFFB8B8C8.toInt(), 0xFFFFFFFF.toInt())
        while (picked.size < 3) {
            val hsv = ColorUtils.toHsv(picked.first())
            picked += ColorUtils.fromHsv(hsv[0] + 35f * picked.size, hsv[1] * 0.8f, minOf(1f, hsv[2] + 0.1f))
        }
        return picked
    }
}

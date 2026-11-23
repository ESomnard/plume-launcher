package com.plume.launcher.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Manipulation de couleurs ARGB en Kotlin pur (testable sans Android). */
object ColorUtils {
    fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun alpha(c: Int) = (c ushr 24) and 0xFF
    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF

    /** Retourne [teinte 0..360, saturation 0..1, valeur 0..1]. */
    fun toHsv(c: Int): FloatArray {
        val r = red(c) / 255f
        val g = green(c) / 255f
        val b = blue(c) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        val h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val s = if (mx == 0f) 0f else d / mx
        return floatArrayOf(h, s, mx)
    }

    fun fromHsv(h: Float, s: Float, v: Float): Int {
        val hh = ((h % 360f) + 360f) % 360f
        val ss = s.coerceIn(0f, 1f)
        val vv = v.coerceIn(0f, 1f)
        val c = vv * ss
        val x = c * (1 - abs((hh / 60f) % 2f - 1))
        val m = vv - c
        val (r, g, b) = when {
            hh < 60 -> Triple(c, x, 0f)
            hh < 120 -> Triple(x, c, 0f)
            hh < 180 -> Triple(0f, c, x)
            hh < 240 -> Triple(0f, x, c)
            hh < 300 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(255, ((r + m) * 255).toInt(), ((g + m) * 255).toInt(), ((b + m) * 255).toInt())
    }

    private fun isColorful(c: Int): Boolean {
        if (alpha(c) < 128) return false
        val hsv = toHsv(c)
        return hsv[1] >= 0.25f && hsv[2] >= 0.2f
    }

    private fun hueBucket(c: Int): Int = (toHsv(c)[0] / 30f).toInt().coerceIn(0, 11)

    /**
     * Couleur dominante d'une liste de pixels : on regroupe les pixels colorés par
     * tranche de teinte (12 tranches de 30°) et on fait la moyenne de la tranche la
     * plus représentée. Si l'image est en niveaux de gris, null.
     */
    fun dominantColor(pixels: IntArray): Int? =
        weightedDominant(pixels.map { it to 1.0 })

    /** Comme [dominantColor] mais chaque couleur a un poids (ex : temps d'utilisation). */
    fun weightedDominant(colors: List<Pair<Int, Double>>): Int? {
        val weights = DoubleArray(12)
        val rs = DoubleArray(12)
        val gs = DoubleArray(12)
        val bs = DoubleArray(12)
        for ((c, w) in colors) {
            if (w <= 0.0 || !isColorful(c)) continue
            val k = hueBucket(c)
            weights[k] += w
            rs[k] += red(c) * w
            gs[k] += green(c) * w
            bs[k] += blue(c) * w
        }
        val best = weights.indices.maxByOrNull { weights[it] } ?: return null
        if (weights[best] <= 0.0) return null
        val w = weights[best]
        return argb(255, (rs[best] / w).toInt(), (gs[best] / w).toInt(), (bs[best] / w).toInt())
    }

    /** Luminance relative WCAG. */
    fun luminance(c: Int): Double {
        fun ch(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(red(c)) + 0.7152 * ch(green(c)) + 0.0722 * ch(blue(c))
    }

    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** Ajuste la luminosité de [accent] pour qu'il reste lisible sur un fond sombre ou clair. */
    fun readableOn(accent: Int, darkBackground: Boolean, minContrast: Double = 3.0): Int {
        val bg = if (darkBackground) 0xFF121212.toInt() else 0xFFFAFAFA.toInt()
        val hsv = toHsv(accent)
        var v = hsv[2]
        var s = hsv[1]
        var color = accent
        var guard = 0
        while (contrast(color, bg) < minContrast && guard < 40) {
            if (darkBackground) {
                v = min(1f, v + 0.05f)
                if (v >= 1f) s = max(0f, s - 0.05f)
            } else {
                v = max(0f, v - 0.05f)
            }
            color = fromHsv(hsv[0], s, v)
            guard++
        }
        return color
    }

    fun withSaturation(c: Int, s: Float): Int {
        val hsv = toHsv(c)
        return fromHsv(hsv[0], s, hsv[2])
    }

    fun toHex(c: Int): String = "#%06X".format(c and 0xFFFFFF)
}

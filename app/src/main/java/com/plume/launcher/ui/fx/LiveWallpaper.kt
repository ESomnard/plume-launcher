package com.plume.launcher.ui.fx

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.plume.launcher.model.Mood
import com.plume.launcher.model.PhotoAnalysis
import com.plume.launcher.model.WallpaperStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Points pseudo-aléatoires stables (même graine = même ciel à chaque lancement). */
private class Seeds(n: Int, seed: Int) {
    private val r = Random(seed)
    val x = FloatArray(n) { r.nextFloat() }
    val y = FloatArray(n) { r.nextFloat() }
    val a = FloatArray(n) { r.nextFloat() }
    val b = FloatArray(n) { r.nextFloat() }
    val size = n
}

private fun Int.c(alpha: Float = 1f) = Color(this).copy(alpha = alpha)

/**
 * Fond d'écran animé dessiné en temps réel.
 * [tilt] décale les couches selon l'inclinaison du téléphone (parallaxe),
 * [touch] permet aux particules de réagir au doigt.
 */
@Composable
fun LiveWallpaper(
    style: WallpaperStyle,
    modifier: Modifier = Modifier,
    time: State<Float> = rememberTime(),
    tilt: State<Offset>? = null,
    touch: TouchState? = null,
    density: Float = 1f,
    photo: ImageBitmap? = null,
    analysis: PhotoAnalysis? = null,
) {
    if (style == WallpaperStyle.SYSTEM) return
    if (style == WallpaperStyle.PHOTO) {
        PhotoWallpaper(photo, analysis, modifier, time, tilt)
        return
    }
    val stars = remember(style) { Seeds(160, style.ordinal * 31 + 7) }
    val extra = remember(style) { Seeds(80, style.ordinal * 17 + 3) }
    Canvas(modifier) {
        val t = time.value
        val p = tilt?.value ?: Offset.Zero
        val bg = style.background
        drawRect(Brush.verticalGradient(bg.map { Color(it) }))
        when (style) {
            WallpaperStyle.AURORA -> aurora(t, p, style, stars)
            WallpaperStyle.NEBULA -> nebula(t, p, style, stars)
            WallpaperStyle.SYNTHWAVE -> synthwave(t, p, style, stars)
            WallpaperStyle.OCEAN -> ocean(t, p, style, extra)
            WallpaperStyle.LAVA -> lava(t, p, style)
            WallpaperStyle.CONSTELLATION -> constellation(t, p, style, extra, touch, density)
            WallpaperStyle.PASTEL -> pastel(t, p, style, extra)
            WallpaperStyle.SYSTEM, WallpaperStyle.PHOTO -> Unit
        }
    }
}

// ---------------------------------------------------------------------------------------------
/**
 * Photo perso : léger zoom lent (Ken Burns), parallaxe, puis un effet animé
 * choisi selon l'ambiance détectée, aux couleurs extraites de la photo.
 */
@Composable
private fun PhotoWallpaper(photo: ImageBitmap?, analysis: PhotoAnalysis?, modifier: Modifier, time: State<Float>, tilt: State<Offset>?) {
    val seeds = remember { Seeds(90, 42) }
    Canvas(modifier) {
        val t = time.value
        val p = tilt?.value ?: Offset.Zero
        val w = size.width
        val h = size.height
        if (photo == null) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF202030), Color(0xFF101018))))
            return@Canvas
        }
        // Recadrage « cover » + zoom qui respire + décalage de parallaxe.
        val kb = 1.06f + 0.04f * sin(t * 0.08f)
        val scale = maxOf(w / photo.width, h / photo.height) * kb
        val srcW = (w / scale).coerceAtMost(photo.width.toFloat())
        val srcH = (h / scale).coerceAtMost(photo.height.toFloat())
        val maxPanX = (photo.width - srcW) / 2f
        val maxPanY = (photo.height - srcH) / 2f
        val sx = (photo.width - srcW) / 2f + (sin(t * 0.05f) * 0.4f - p.x * 0.6f) * maxPanX
        val sy = (photo.height - srcH) / 2f + (-p.y * 0.6f) * maxPanY
        drawImage(
            photo,
            srcOffset = IntOffset(sx.coerceIn(0f, photo.width - srcW).toInt(), sy.coerceIn(0f, photo.height - srcH).toInt()),
            srcSize = IntSize(srcW.toInt(), srcH.toInt()),
            dstSize = IntSize(w.toInt(), h.toInt()),
        )
        val a = analysis ?: return@Canvas
        val cols = a.palette.map { Color(it) }
        val scrim = if (a.isLight) Color.White else Color.Black
        // Voile de lisibilité en haut (horloge) et en bas (dock), plus fort si l'image est chargée.
        val k = 0.25f + a.busyness * 0.35f
        drawRect(Brush.verticalGradient(listOf(scrim.copy(alpha = k), Color.Transparent, Color.Transparent, scrim.copy(alpha = k * 1.2f))))
        when (a.mood) {
            Mood.WARM -> for (i in 0 until 45) { // Braises qui montent en vacillant.
                val prog = (seeds.y[i] + t * (0.04f + seeds.a[i] * 0.06f)) % 1f
                val x = seeds.x[i] * w + sin(t * 1.5f + i) * 25f
                val y = h * (1.05f - prog * 1.1f)
                val fade = sin(prog * PI.toFloat())
                val c = cols[i % cols.size]
                drawCircle(c.copy(alpha = 0.35f * fade), 10f + seeds.b[i] * 8f, Offset(x, y), blendMode = BlendMode.Plus)
                drawCircle(Color(0xFFFFE6B0).copy(alpha = fade), 2f + seeds.b[i] * 2.5f, Offset(x, y))
            }
            Mood.COOL -> for (i in 0 until 70) { // Neige légère.
                val prog = (seeds.y[i] + t * (0.03f + seeds.a[i] * 0.05f)) % 1f
                val x = (seeds.x[i] * w + sin(t * 0.8f + i) * 30f + p.x * 30f * seeds.b[i]).mod(w)
                val y = prog * h * 1.05f
                drawCircle(Color.White.copy(alpha = 0.5f + 0.4f * seeds.b[i]), 1.5f + seeds.b[i] * 3.5f, Offset(x, y))
            }
            Mood.NIGHT -> for (i in 0 until 80) { // Étoiles.
                val tw = 0.2f + 0.8f * abs(sin(t * (0.7f + seeds.a[i] * 2f) + i))
                drawCircle(Color.White.copy(alpha = tw), 1f + seeds.b[i] * 2f, Offset(seeds.x[i] * w + p.x * 20f, seeds.y[i] * h * 0.7f + p.y * 20f))
            }
            Mood.SOFT -> for (i in 0 until 14) { // Bokeh doux.
                val c = cols[i % cols.size]
                val cx = seeds.x[i] * w + sin(t * 0.2f + i) * w * 0.08f + p.x * 40f
                val cy = seeds.y[i] * h + cos(t * 0.15f + i) * h * 0.05f + p.y * 40f
                val r = w * (0.05f + seeds.b[i] * 0.09f)
                val pulse = 0.5f + 0.5f * sin(t * 0.6f + i)
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = 0.35f * pulse), Color.Transparent), Offset(cx, cy), r),
                    r, Offset(cx, cy), blendMode = BlendMode.Plus,
                )
            }
            Mood.VIVID -> for (i in 0 until 60) { // Paillettes en croix.
                val tw = abs(sin(t * (1.2f + seeds.a[i] * 2.5f) + i * 1.3f))
                val x = seeds.x[i] * w + p.x * 25f
                val y = seeds.y[i] * h + p.y * 25f
                val l = 2f + 9f * tw * tw
                val c = cols[i % cols.size].copy(alpha = tw)
                drawLine(c, Offset(x - l, y), Offset(x + l, y), strokeWidth = 2f, blendMode = BlendMode.Plus)
                drawLine(c, Offset(x, y - l), Offset(x, y + l), strokeWidth = 2f, blendMode = BlendMode.Plus)
                drawCircle(Color.White.copy(alpha = tw), 1.6f, Offset(x, y))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Étoiles scintillantes, partagées par plusieurs fonds.
private fun DrawScope.starField(t: Float, tilt: Offset, s: Seeds, count: Int, maxY: Float = 1f, tint: Color = Color.White) {
    val w = size.width
    val h = size.height
    for (i in 0 until minOf(count, s.size)) {
        val depth = 0.3f + s.a[i] * 0.7f
        val x = (s.x[i] * w + tilt.x * 25f * depth).mod(w)
        val y = s.y[i] * h * maxY + tilt.y * 25f * depth
        val twinkle = 0.25f + 0.75f * abs(sin(t * (0.6f + s.b[i] * 2.2f) + i))
        val r = (0.6f + depth * 1.8f) * (size.minDimension / 1000f).coerceAtLeast(0.4f)
        drawCircle(tint.copy(alpha = twinkle * depth), radius = r * 1.6f, center = Offset(x, y))
        if (s.b[i] > 0.93f) {
            // Quelques étoiles plus brillantes avec un halo en croix.
            val l = r * 6f * twinkle
            drawLine(tint.copy(alpha = 0.5f * twinkle), Offset(x - l, y), Offset(x + l, y), strokeWidth = 1f)
            drawLine(tint.copy(alpha = 0.5f * twinkle), Offset(x, y - l), Offset(x, y + l), strokeWidth = 1f)
        }
    }
}

// ---------------------------------------------------------------------------------------------
private fun DrawScope.aurora(t: Float, tilt: Offset, st: WallpaperStyle, s: Seeds) {
    val w = size.width
    val h = size.height
    starField(t, tilt, s, 120, maxY = 0.7f)
    val colors = st.palette
    for (k in 0 until 3) {
        val color = Color(colors[k % colors.size])
        val base = h * (0.22f + 0.1f * k) + tilt.y * 40f * (k + 1)
        fun yAt(x: Float): Float {
            val u = x / w
            return base + sin(u * 2f * PI.toFloat() * 1.1f + t * 0.45f + k * 1.7f) * h * 0.06f +
                sin(u * 2f * PI.toFloat() * 2.6f - t * (0.3f + 0.1f * k)) * h * 0.025f
        }
        // Rideau : traits verticaux qui montent depuis le ruban.
        val curtain = Brush.verticalGradient(
            listOf(Color.Transparent, color.copy(alpha = 0.12f), color.copy(alpha = 0.32f)),
            startY = base - h * 0.22f, endY = base + h * 0.02f,
        )
        var x = -20f
        while (x < w + 20f) {
            val y = yAt(x + tilt.x * 30f)
            val len = h * (0.10f + 0.10f * (0.5f + 0.5f * sin(x * 0.013f + t * 1.3f + k)))
            drawLine(curtain, Offset(x, y), Offset(x, y - len), strokeWidth = 7f, blendMode = BlendMode.Plus)
            x += 6f
        }
        // Ruban lumineux.
        val path = Path()
        x = -20f
        path.moveTo(x, yAt(x))
        while (x < w + 20f) {
            x += 14f
            path.lineTo(x, yAt(x + tilt.x * 30f))
        }
        drawPath(path, color.copy(alpha = 0.25f), style = Stroke(width = 26f, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
        drawPath(path, color.copy(alpha = 0.8f), style = Stroke(width = 3f, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
    }
    // Reflet au sol.
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, Color(colors[0]).copy(alpha = 0.10f)), startY = h * 0.7f, endY = h),
        topLeft = Offset(0f, h * 0.7f), size = Size(w, h * 0.3f),
    )
}

// ---------------------------------------------------------------------------------------------
private fun DrawScope.nebula(t: Float, tilt: Offset, st: WallpaperStyle, s: Seeds) {
    val w = size.width
    val h = size.height
    val cols = st.palette
    // Nuages de gaz colorés qui dérivent lentement.
    for (k in 0 until 4) {
        val c = Color(cols[k % cols.size])
        val cx = w * (0.5f + 0.35f * sin(t * 0.05f + k * 2.1f)) + tilt.x * 20f
        val cy = h * (0.35f + 0.25f * cos(t * 0.04f + k * 1.3f)) + tilt.y * 20f
        val r = w * (0.55f + 0.15f * sin(t * 0.1f + k))
        drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = 0.55f), c.copy(alpha = 0.18f), Color.Transparent), Offset(cx, cy), r),
            radius = r, center = Offset(cx, cy), blendMode = BlendMode.Plus,
        )
    }
    starField(t, tilt * 2f, s, 160)
    // Étoile filante toutes les 3,5 s.
    val period = 3.5f
    val n = floor(t / period).toInt()
    val ph = (t / period) - n
    if (ph < 0.3f) {
        val r = Random(n * 977)
        val sx = w * (0.2f + r.nextFloat() * 0.9f)
        val sy = h * (r.nextFloat() * 0.4f)
        val prog = ph / 0.3f
        val dir = Offset(-0.8f, 0.6f)
        val head = Offset(sx, sy) + dir * (prog * w * 0.7f)
        val tail = head - dir * (w * 0.25f)
        val alpha = sin(prog * PI.toFloat())
        drawLine(
            Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = alpha)), tail, head),
            tail, head, strokeWidth = 3f, cap = StrokeCap.Round,
        )
        drawCircle(Color.White.copy(alpha = alpha), 4f, head)
        drawCircle(Color(cols[0]).copy(alpha = alpha * 0.4f), 14f, head, blendMode = BlendMode.Plus)
    }
}

// ---------------------------------------------------------------------------------------------
private fun DrawScope.synthwave(t: Float, tilt: Offset, st: WallpaperStyle, s: Seeds) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.56f + tilt.y * 20f
    val pink = Color(st.palette[0])
    val orange = Color(st.palette[1])
    val cyan = Color(st.palette[2])
    starField(t, tilt, s, 90, maxY = 0.5f)

    // Soleil rétro rayé.
    val r = w * 0.30f
    val center = Offset(w / 2f + tilt.x * 15f, horizon - r * 0.35f)
    drawCircle(
        Brush.radialGradient(listOf(pink.copy(alpha = 0.55f), Color.Transparent), center, r * 2.2f),
        radius = r * 2.2f, center = center, blendMode = BlendMode.Plus,
    )
    clipRect(bottom = horizon) {
        drawCircle(
            Brush.verticalGradient(listOf(Color(0xFFFFF27A), orange, pink), startY = center.y - r, endY = center.y + r),
            radius = r, center = center,
        )
        // Bandes qui défilent vers le bas sur la moitié inférieure.
        val stripeBg = Color(st.background[2])
        val shift = (t * 12f) % 26f
        var y = center.y - r * 0.25f + shift
        var i = 0
        while (y < center.y + r) {
            val thick = 2f + i * 1.6f
            drawRect(stripeBg, Offset(center.x - r, y), Size(2 * r, thick))
            y += 26f
            i++
        }
    }
    // Montagnes en silhouette.
    val mountain = Path().apply {
        moveTo(0f, horizon)
        var x = 0f
        val rr = Random(5)
        while (x <= w) {
            lineTo(x, horizon - h * (0.01f + rr.nextFloat() * 0.03f))
            x += w / 9f
        }
        lineTo(w, horizon)
        close()
    }
    drawPath(mountain, Color(0xFF14052B))
    drawPath(mountain, cyan.copy(alpha = 0.6f), style = Stroke(2f))

    // Sol et grille néon en perspective qui avance.
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF1A0436), Color(0xFF05010F)), startY = horizon, endY = h),
        topLeft = Offset(0f, horizon), size = Size(w, h - horizon),
    )
    val lines = 14
    for (i in 0 until lines) {
        val z = ((i + (t * 0.9f) % 1f) / lines)
        val y = horizon + (h - horizon) * z * z
        val a = (z * 1.2f).coerceIn(0f, 1f)
        drawLine(pink.copy(alpha = 0.35f * a), Offset(0f, y), Offset(w, y), strokeWidth = 7f, blendMode = BlendMode.Plus)
        drawLine(pink.copy(alpha = a), Offset(0f, y), Offset(w, y), strokeWidth = 2f)
    }
    val vx = w / 2f + tilt.x * 15f
    for (j in -10..10) {
        val bx = vx + j * w * 0.16f
        drawLine(pink.copy(alpha = 0.3f), Offset(vx + j * w * 0.012f, horizon), Offset(bx, h), strokeWidth = 6f, blendMode = BlendMode.Plus)
        drawLine(pink.copy(alpha = 0.9f), Offset(vx + j * w * 0.012f, horizon), Offset(bx, h), strokeWidth = 1.6f)
    }
    // Lueur sur l'horizon.
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, pink.copy(alpha = 0.5f), Color.Transparent), startY = horizon - 30f, endY = horizon + 30f),
        topLeft = Offset(0f, horizon - 30f), size = Size(w, 60f), blendMode = BlendMode.Plus,
    )
}

// ---------------------------------------------------------------------------------------------
private fun DrawScope.ocean(t: Float, tilt: Offset, st: WallpaperStyle, s: Seeds) {
    val w = size.width
    val h = size.height
    val cols = st.palette
    // Rayons de lumière qui tombent de la surface.
    for (k in 0 until 6) {
        val x = w * (k / 5f) + sin(t * 0.3f + k) * w * 0.08f + tilt.x * 30f
        val spread = w * (0.06f + 0.04f * sin(t * 0.5f + k * 2f))
        val ray = Path().apply {
            moveTo(x - spread * 0.3f, 0f)
            lineTo(x + spread * 0.3f, 0f)
            lineTo(x + spread * 2f, h * 0.85f)
            lineTo(x - spread * 2f, h * 0.85f)
            close()
        }
        drawPath(
            ray,
            Brush.verticalGradient(listOf(Color(cols[2]).copy(alpha = 0.16f), Color.Transparent), startY = 0f, endY = h * 0.85f),
            blendMode = BlendMode.Plus,
        )
    }
    // Couches de vagues.
    for (k in 0 until 4) {
        val c = Color(cols[k % cols.size])
        val base = h * (0.55f + k * 0.1f) + tilt.y * 25f * (k + 1)
        val amp = h * (0.025f + 0.01f * k)
        val path = Path().apply {
            moveTo(0f, h)
            var x = 0f
            while (x <= w + 10f) {
                val y = base + sin(x / w * 2f * PI.toFloat() * (1.2f + k * 0.4f) + t * (0.8f + k * 0.25f) + k) * amp +
                    sin(x / w * 7f - t * 1.3f) * amp * 0.3f
                lineTo(x + tilt.x * 10f * k, y)
                x += 12f
            }
            lineTo(w, h)
            close()
        }
        drawPath(path, Brush.verticalGradient(listOf(c.copy(alpha = 0.35f), Color(st.background[0]).copy(alpha = 0.9f)), startY = base - amp, endY = h))
    }
    // Bulles qui remontent.
    for (i in 0 until 40) {
        val speed = 0.03f + s.a[i] * 0.06f
        val prog = (s.y[i] + t * speed) % 1f
        val y = h * 1.05f - prog * h * 1.1f
        val x = s.x[i] * w + sin(t * 2f + i) * 12f + tilt.x * 40f * s.b[i]
        val r = 2f + s.b[i] * 7f
        drawCircle(Color.White.copy(alpha = 0.35f * (1f - prog)), r, Offset(x, y), style = Stroke(1.5f))
        drawCircle(Color.White.copy(alpha = 0.5f * (1f - prog)), r * 0.3f, Offset(x - r * 0.3f, y - r * 0.3f))
    }
}

// ---------------------------------------------------------------------------------------------
private fun DrawScope.lava(t: Float, tilt: Offset, st: WallpaperStyle) {
    val w = size.width
    val h = size.height
    val cols = st.palette
    // Blobs en mouvement de Lissajous, additionnés : ils « fusionnent » en lumière.
    for (k in 0 until 7) {
        val c = Color(cols[k % cols.size])
        val cx = w * (0.5f + 0.42f * sin(t * (0.13f + k * 0.03f) + k * 1.9f)) + tilt.x * 40f
        val cy = h * (0.5f + 0.42f * sin(t * (0.09f + k * 0.025f) + k * 0.7f)) + tilt.y * 40f
        val r = w * (0.38f + 0.12f * sin(t * 0.4f + k))
        drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = 0.75f), c.copy(alpha = 0.25f), Color.Transparent), Offset(cx, cy), r),
            radius = r, center = Offset(cx, cy), blendMode = BlendMode.Plus,
        )
    }
    // Vignette pour la profondeur.
    drawRect(
        Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.4f)), Offset(w / 2, h / 2), maxOf(w, h) * 0.75f),
    )
}

// ---------------------------------------------------------------------------------------------
private fun DrawScope.constellation(t: Float, tilt: Offset, st: WallpaperStyle, s: Seeds, touch: TouchState?, density: Float) {
    val w = size.width
    val h = size.height
    val n = 70
    val px = FloatArray(n)
    val py = FloatArray(n)
    val finger = touch?.position
    // Un toucher « dans le futur » date d'avant la remise à zéro de l'horloge : il est oublié.
    val strength = if (touch != null && t >= touch.time) exp(-(t - touch.time) * 1.5f) else 0f
    val repel = 160f * density
    for (i in 0 until n) {
        var x = (s.x[i] * w + (s.a[i] - 0.5f) * t * 30f + tilt.x * 40f * s.b[i]).mod(w)
        var y = (s.y[i] * h + (s.b[i] - 0.5f) * t * 30f + tilt.y * 40f * s.a[i]).mod(h)
        if (finger != null && strength > 0.01f) {
            val dx = x - finger.x
            val dy = y - finger.y
            val d = sqrt(dx * dx + dy * dy)
            if (d < repel && d > 0.1f) {
                val push = (1f - d / repel) * repel * 0.6f * strength
                x += dx / d * push
                y += dy / d * push
            }
        }
        px[i] = x
        py[i] = y
    }
    val link = 130f * density
    for (i in 0 until n) for (j in i + 1 until n) {
        val dx = px[i] - px[j]
        val dy = py[i] - py[j]
        val d = sqrt(dx * dx + dy * dy)
        if (d < link) {
            drawLine(Color(st.palette[(i + j) % 3]).copy(alpha = (1f - d / link) * 0.5f), Offset(px[i], py[i]), Offset(px[j], py[j]), strokeWidth = 1.2f)
        }
    }
    for (i in 0 until n) {
        val c = Color(st.palette[i % 3])
        val pulse = 0.6f + 0.4f * sin(t * 2f + i)
        drawCircle(c.copy(alpha = 0.25f * pulse), 9f, Offset(px[i], py[i]), blendMode = BlendMode.Plus)
        drawCircle(c.copy(alpha = pulse), 2.6f, Offset(px[i], py[i]))
    }
}

// ---------------------------------------------------------------------------------------------
private fun DrawScope.pastel(t: Float, tilt: Offset, st: WallpaperStyle, s: Seeds) {
    val w = size.width
    val h = size.height
    for (k in 0 until 9) {
        val c = Color(st.palette[k % 3])
        val prog = (s.y[k] + t * (0.015f + s.a[k] * 0.02f)) % 1f
        val cx = w * s.x[k] + sin(t * 0.3f + k) * w * 0.1f + tilt.x * 30f
        val cy = h * 1.2f - prog * h * 1.5f + tilt.y * 30f
        val r = w * (0.18f + s.b[k] * 0.22f)
        drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = 0.35f), c.copy(alpha = 0.12f), Color.Transparent), Offset(cx, cy), r),
            radius = r, center = Offset(cx, cy),
        )
        drawCircle(Color.White.copy(alpha = 0.35f), r * 0.75f, Offset(cx, cy), style = Stroke(1.5f))
    }
    // Paillettes.
    for (i in 0 until 50) {
        val tw = abs(sin(t * (1f + s.a[i] * 2f) + i))
        val x = s.x[i] * w + tilt.x * 15f
        val y = s.y[i] * h + tilt.y * 15f
        translate(x, y) {
            val l = 3f + 5f * tw
            drawLine(Color(st.palette[i % 3]).copy(alpha = tw * 0.8f), Offset(-l, 0f), Offset(l, 0f), strokeWidth = 1.5f)
            drawLine(Color(st.palette[i % 3]).copy(alpha = tw * 0.8f), Offset(0f, -l), Offset(0f, l), strokeWidth = 1.5f)
        }
    }
}

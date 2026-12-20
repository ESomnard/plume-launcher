package com.plume.launcher.ui

import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.ui.fx.AnimatedClock
import com.plume.launcher.ui.fx.LocalAnimTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Police choisie, accessible partout dans l'accueil. */
val LocalPlumeFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

fun FontStyle.family(): FontFamily = when (this) {
    FontStyle.DEFAULT -> FontFamily.Default
    FontStyle.SERIF -> FontFamily.Serif
    FontStyle.MONO -> FontFamily.Monospace
    FontStyle.CONDENSED -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
    FontStyle.CURSIVE -> FontFamily.Cursive
}

fun IconShape.shape(): Shape? = when (this) {
    IconShape.ORIGINAL -> null
    IconShape.CIRCLE -> CircleShape
    IconShape.SQUIRCLE -> RoundedCornerShape(32)
    IconShape.SQUARE -> RoundedCornerShape(10)
    IconShape.DROP -> RoundedCornerShape(50, 50, 50, 12)
}

/** Filtre « monochrome » : icônes en niveaux de gris. */
val MonochromeFilter: ColorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

// -------------------------------------------------------------------------------------------
// Horloges

@Composable
fun StyledClock(design: LauncherDesign, time: String, seconds: Int, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val colors = design.palette.map { Color(it) }
    val k = design.clockScale
    val font = LocalPlumeFont.current
    when (design.clock) {
        ClockStyle.NEON -> {
            val onPhoto = design.photo != null
            val contrast = if (isDark(design)) Color.Black else Color.White
            AnimatedClock(
                time,
                if (onPhoto) listOf(cs.onSurface, colors.first(), cs.onSurface) else colors + Color.White,
                (80 * k).sp,
                glow = if (onPhoto) contrast.copy(alpha = 0.75f) else colors.first().copy(alpha = 0.9f),
                weight = if (onPhoto) FontWeight.Normal else FontWeight.Thin,
            )
        }
        ClockStyle.BOLD -> Text(
            time,
            modifier = modifier,
            style = TextStyle(
                fontFamily = font, fontSize = (96 * k).sp, fontWeight = FontWeight.Black, letterSpacing = (-4).sp,
                brush = Brush.verticalGradient(listOf(cs.onSurface, colors.first())),
                shadow = Shadow(Color.Black.copy(alpha = if (isDark(design)) 0.4f else 0f), Offset(0f, 6f), 16f),
            ),
        )
        ClockStyle.MINIMAL -> Text(
            time, modifier = modifier,
            style = TextStyle(fontFamily = font, fontSize = (44 * k).sp, fontWeight = FontWeight.Light, color = cs.onSurface),
        )
        ClockStyle.DOTS -> DotMatrixText(time, (9 * k).dp, cs.onSurface, Color(design.accent), modifier)
        ClockStyle.TERMINAL -> TerminalClock(time, design, modifier)
        ClockStyle.ANALOG -> AnalogClock(design, seconds, (170 * k).dp, modifier)
    }
}

/** Glyphes 5×7 façon écran à points (chiffres et deux-points). */
private val DOT_GLYPHS = mapOf(
    '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
    '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    ':' to listOf("0", "0", "1", "0", "1", "0", "0"),
)

/** Texte dessiné en points, comme les afficheurs Nothing : points éteints visibles en fond. */
@Composable
fun DotMatrixText(text: String, dot: Dp, on: Color, accent: Color, modifier: Modifier = Modifier) {
    val glyphs = text.map { DOT_GLYPHS[it] ?: DOT_GLYPHS.getValue('0') }
    val cols = glyphs.sumOf { it[0].length + 1 } - 1
    val time = LocalAnimTime.current
    Canvas(modifier.size(dot * cols, dot * 7)) {
        val step = size.height / 7f
        val r = step * 0.38f
        var x0 = 0
        glyphs.forEachIndexed { gi, g ->
            for (row in 0 until 7) for (col in g[row].indices) {
                val c = Offset((x0 + col + 0.5f) * step, (row + 0.5f) * step)
                val lit = g[row][col] == '1'
                if (lit) {
                    // Le deux-points clignote en rouge, à la Nothing.
                    val isColon = text[gi] == ':'
                    val blink = if (isColon) (0.35f + 0.65f * ((sin(time.value * PI.toFloat()) + 1f) / 2f)) else 1f
                    drawCircle((if (isColon) accent else on).copy(alpha = blink), r, c)
                } else {
                    drawCircle(on.copy(alpha = 0.08f), r * 0.8f, c)
                }
            }
            x0 += g[0].length + 1
        }
    }
}

@Composable
private fun TerminalClock(time: String, design: LauncherDesign, modifier: Modifier) {
    val green = Color(design.accent)
    val t = LocalAnimTime.current
    Column(modifier, horizontalAlignment = Alignment.Start) {
        Text("plume@android:~$ date +%H:%M", color = green.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        Text(
            time + if ((t.value * 2).toInt() % 2 == 0) "█" else " ",
            style = TextStyle(
                fontFamily = FontFamily.Monospace, fontSize = (64 * design.clockScale).sp, color = green,
                shadow = Shadow(green.copy(alpha = 0.8f), blurRadius = 24f),
            ),
        )
    }
}

/** Horloge à aiguilles, aiguille des secondes fluide, couleurs du thème. */
@Composable
fun AnalogClock(design: LauncherDesign, seconds: Int, size: Dp, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val colors = design.palette.map { Color(it) }
    val time = LocalAnimTime.current
    val start = androidx.compose.runtime.remember { System.currentTimeMillis() to time.value }
    Canvas(modifier.size(size)) {
        val now = start.first + ((time.value - start.second) * 1000).toLong()
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val s = cal.get(java.util.Calendar.SECOND) + cal.get(java.util.Calendar.MILLISECOND) / 1000f
        val m = cal.get(java.util.Calendar.MINUTE) + s / 60f
        val h = cal.get(java.util.Calendar.HOUR) + m / 60f
        val c = center
        val r = this.size.minDimension / 2f
        drawCircle(Brush.radialGradient(listOf(cs.surface.copy(alpha = 0.55f), cs.surface.copy(alpha = 0.15f)), c, r), r, c)
        drawCircle(Brush.sweepGradient(colors + colors.first(), c), r, c, style = Stroke(3.dp.toPx()))
        for (i in 0 until 60) {
            val a = (i / 60f) * 2 * PI.toFloat() - PI.toFloat() / 2
            val len = if (i % 5 == 0) r * 0.12f else r * 0.05f
            val p1 = c + Offset(cos(a), sin(a)) * (r * 0.9f)
            val p2 = c + Offset(cos(a), sin(a)) * (r * 0.9f - len)
            drawLine(cs.onSurface.copy(alpha = if (i % 5 == 0) 0.9f else 0.35f), p1, p2, if (i % 5 == 0) 3f else 1.5f, StrokeCap.Round)
        }
        fun hand(fraction: Float, length: Float, width: Float, color: Color) {
            val a = fraction * 2 * PI.toFloat() - PI.toFloat() / 2
            drawLine(color, c, c + Offset(cos(a), sin(a)) * length, width, StrokeCap.Round)
        }
        hand(h / 12f, r * 0.5f, 7.dp.toPx(), cs.onSurface)
        hand(m / 60f, r * 0.72f, 4.dp.toPx(), colors.getOrElse(1) { cs.onSurface })
        hand(s / 60f, r * 0.82f, 1.5.dp.toPx(), colors.first())
        drawCircle(colors.first(), 5.dp.toPx(), c)
    }
}

fun Modifier.clipIcon(shape: IconShape): Modifier = shape.shape()?.let { this.clip(it) } ?: this

/**
 * Icône d'app dans la forme choisie. Comme les icônes Android sont déjà rondes,
 * on la pose sur une tuile teintée de sa propre couleur qui prend la forme
 * (même principe que les « Anycons » de Niagara).
 */
@Composable
fun ShapedIcon(app: com.plume.launcher.data.InstalledApp, design: LauncherDesign, size: Dp, modifier: Modifier = Modifier) {
    val unread = rememberUnread(listOf(app.entry.packageName))
    androidx.compose.foundation.layout.Box(modifier) {
        ShapedIconBody(app, design, size)
        NotificationBadge(unread, design, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun ShapedIconBody(app: com.plume.launcher.data.InstalledApp, design: LauncherDesign, size: Dp) {
    val modifier = Modifier
    val filter = if (design.monochrome) MonochromeFilter else null
    val shape = design.iconShape.shape()
    if (shape == null) {
        androidx.compose.foundation.Image(app.icon, app.entry.label, modifier.size(size), colorFilter = filter)
        return
    }
    val tint = app.entry.iconColor?.let { Color(it) } ?: Color(design.accent)
    val bg = if (design.monochrome) Color(0xFF2A2A2E) else tint.copy(alpha = 0.35f)
    androidx.compose.foundation.layout.Box(
        modifier.size(size).clip(shape)
            .background(Brush.linearGradient(listOf(bg, bg.copy(alpha = bg.alpha * 0.55f))))
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(app.icon, app.entry.label, Modifier.size(size * 0.78f), colorFilter = filter)
    }
}

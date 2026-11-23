package com.plume.launcher.ui.fx

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Horloge d'animation partagée par tous les éléments de l'accueil. */
val LocalAnimTime = androidx.compose.runtime.staticCompositionLocalOf<State<Float>> { androidx.compose.runtime.mutableFloatStateOf(0f) }

private class Ripple(val pos: Offset, val start: Float, val seed: Int)

/**
 * Chaque contact avec l'écran déclenche une onde et une gerbe d'étincelles
 * aux couleurs du thème. Les touches ne sont jamais consommées : les boutons
 * et icônes en dessous fonctionnent normalement.
 */
fun Modifier.touchFx(time: State<Float>, touch: TouchState, colors: List<Color>): Modifier = composed {
    val ripples = remember { mutableStateListOf<Ripple>() }
    var counter by remember { mutableIntStateOf(0) }
    this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val now = time.value
                touch.position = down.position
                touch.time = now
                ripples.removeAll { now - it.start > 1.2f }
                ripples.add(Ripple(down.position, now, counter++))
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull() ?: break
                    touch.position = c.position
                    touch.time = time.value
                    if (!c.pressed) break
                }
            }
        }
        .drawWithContent {
            drawContent()
            val t = time.value
            val unit = density
            for (r in ripples) {
                val p = ((t - r.start) / 0.9f)
                if (p < 0f || p > 1f) continue
                val ease = 1f - (1f - p) * (1f - p) * (1f - p)
                val c0 = colors[r.seed % colors.size]
                // Flash.
                if (p < 0.25f) drawCircle(c0.copy(alpha = 0.35f * (1f - p * 4f)), 40f * unit * ease + 10f, r.pos, blendMode = BlendMode.Plus)
                // Onde.
                drawCircle(
                    c0.copy(alpha = 1f - p), radius = 16f * unit + ease * 90f * unit, center = r.pos,
                    style = Stroke(width = (1f - p) * 4f * unit),
                )
                // Étincelles.
                for (i in 0 until 12) {
                    val a = i * (2 * PI.toFloat() / 12) + r.seed
                    val dist = ease * (50f + (i % 3) * 22f) * unit
                    val pos = r.pos + Offset(cos(a), sin(a)) * dist
                    drawCircle(colors[(i + r.seed) % colors.size].copy(alpha = 1f - p), (1f - p) * 3.5f * unit, pos, blendMode = BlendMode.Plus)
                }
            }
        }
}

/** Bordure en dégradé qui tourne lentement autour d'une carte. */
fun Modifier.glowBorder(time: State<Float>, colors: List<Color>, corner: Dp, width: Dp = 1.5.dp, speed: Float = 0.6f): Modifier =
    this.drawWithContent {
        drawContent()
        val t = time.value * speed
        val c = Offset(size.width / 2, size.height / 2)
        val r = maxOf(size.width, size.height) / 2
        val dir = Offset(cos(t), sin(t)) * r
        val sw = width.toPx()
        drawRoundRect(
            brush = Brush.linearGradient(colors + colors.first().copy(alpha = 0.1f), c - dir, c + dir),
            topLeft = Offset(sw / 2, sw / 2),
            size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw),
            cornerRadius = CornerRadius(corner.toPx()),
            style = Stroke(sw),
        )
    }

/** Apparition « pop » avec rebond, décalée selon [index] pour un effet cascade. */
fun Modifier.popIn(index: Int, key: Any? = Unit, stepMs: Long = 35): Modifier = composed {
    val anim = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(index * stepMs)
        anim.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        val v = anim.value
        scaleX = 0.3f + 0.7f * v
        scaleY = 0.3f + 0.7f * v
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 60f
    }
}

/** Glissement depuis le bas + fondu, décalé selon [index]. */
fun Modifier.riseIn(index: Int, key: Any? = Unit): Modifier = composed {
    val anim = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(120L + index * 90L)
        anim.animateTo(1f, tween(650, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    graphicsLayer {
        alpha = anim.value
        translationY = (1f - anim.value) * 120f
        rotationX = (1f - anim.value) * 25f
    }
}

/** Légère oscillation pour donner vie à un élément (flèche, badge…). */
fun Modifier.floaty(time: State<Float>, amplitude: Float = 8f, speed: Float = 2.5f): Modifier =
    graphicsLayer { translationY = sin(time.value * speed) * amplitude }

/** Horloge dont chaque chiffre défile quand il change, avec dégradé et halo néon. */
@Composable
fun AnimatedClock(text: String, colors: List<Color>, fontSize: TextUnit, glow: Color, weight: FontWeight = FontWeight.Thin) {
    Row {
        text.forEachIndexed { i, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (slideInVertically(spring(dampingRatio = 0.6f, stiffness = 200f)) { -it } + fadeIn()) togetherWith
                        (slideOutVertically { it } + fadeOut())
                },
                label = "digit$i",
            ) { c ->
                Text(
                    c.toString(),
                    style = TextStyle(
                        brush = Brush.verticalGradient(listOf(colors[i % colors.size], colors[(i + 1) % colors.size])),
                        fontSize = fontSize,
                        fontWeight = weight,
                        shadow = Shadow(glow, Offset.Zero, blurRadius = 28f),
                    ),
                )
            }
        }
    }
}

/** Texte qui s'écrit lettre par lettre, avec un curseur clignotant. */
@Composable
fun TypewriterText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    var shown by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        delay(400)
        while (shown < text.length) {
            delay(45)
            shown++
        }
    }
    Box(modifier) {
        Text(text.take(shown) + if (shown < text.length) "▍" else "", style = style)
    }
}

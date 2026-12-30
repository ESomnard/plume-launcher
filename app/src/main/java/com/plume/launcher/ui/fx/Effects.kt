package com.plume.launcher.ui.fx

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Horloge d'animation partagée par tous les éléments de l'accueil. */
val LocalAnimTime = androidx.compose.runtime.staticCompositionLocalOf<State<Float>> { androidx.compose.runtime.mutableFloatStateOf(0f) }

/** Faux quand l'utilisateur a choisi « Effets : aucun » : les éléments apparaissent sans animation. */
val LocalEntrances = androidx.compose.runtime.staticCompositionLocalOf { true }

/** [start] en nanosecondes, comme l'heure des images. */
private class Ripple(val pos: Offset, val start: Long, val seed: Int)

private const val RIPPLE_NANOS = 900_000_000L

/**
 * Chaque contact avec l'écran déclenche une onde et une gerbe d'étincelles
 * aux couleurs du thème. Les touches ne sont jamais consommées : les boutons
 * et icônes en dessous fonctionnent normalement.
 */
fun Modifier.touchFx(motion: Motion, touch: TouchState, colors: List<Color>): Modifier = composed {
    val time = motion.time
    val ripples = remember { mutableStateListOf<Ripple>() }
    var counter by remember { mutableIntStateOf(0) }
    // Horloge propre aux étincelles : elles finissent même quand l'accueil est en pause (panneau ouvert).
    var frame by remember { mutableLongStateOf(0L) }
    val active = ripples.isNotEmpty()
    LaunchedEffect(active) {
        while (ripples.isNotEmpty()) withFrameNanos { now ->
            frame = now
            ripples.removeAll { now - it.start > RIPPLE_NANOS }
        }
    }
    this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val now = time.value
                motion.touched()
                touch.position = down.position
                touch.time = now
                if (motion.allowed) ripples.add(Ripple(down.position, System.nanoTime(), counter++))
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull() ?: break
                    motion.touched()
                    touch.position = c.position
                    touch.time = time.value
                    if (!c.pressed) break
                }
            }
        }
        .drawWithContent {
            drawContent()
            val t = frame
            val unit = density
            for (r in ripples) {
                val p = (t - r.start) / RIPPLE_NANOS.toFloat()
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

/** Signale chaque toucher à [motion], sans effet visible et sans rien consommer. */
fun Modifier.wakes(motion: Motion): Modifier = pointerInput(motion) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            motion.touched()
        }
    }
}

/** Horloge arrêtée : dessine un effet sans l'animer. */
val StillTime: State<Float> = mutableFloatStateOf(0f)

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

/** Au-delà de ce rang, tout apparaît en même temps : l'accueil est prêt en moins d'une demi-seconde. */
private const val CASCADE = 12

/** Apparition « pop » avec rebond, décalée selon [index] pour un effet cascade. */
fun Modifier.popIn(index: Int, key: Any? = Unit, stepMs: Long = 25): Modifier = composed {
    if (!LocalEntrances.current) return@composed this
    val anim = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(index.coerceIn(0, CASCADE) * stepMs)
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
    if (!LocalEntrances.current) return@composed this
    val anim = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(60L + index.coerceIn(0, CASCADE) * 45L)
        anim.animateTo(1f, tween(500, easing = androidx.compose.animation.core.FastOutSlowInEasing))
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
    val rolls = LocalEntrances.current
    Row {
        text.forEachIndexed { i, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    if (!rolls) EnterTransition.None togetherWith ExitTransition.None
                    else (slideInVertically(spring(dampingRatio = 0.6f, stiffness = 200f)) { -it } + fadeIn()) togetherWith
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

/** Texte qui s'écrit lettre par lettre, avec un curseur ; affiché d'un coup si les effets sont coupés. */
@Composable
fun TypewriterText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    if (!LocalEntrances.current) return Text(text, modifier, style = style)
    var shown by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        delay(400)
        while (shown < text.length) {
            delay(45)
            shown++
        }
    }
    Box(modifier.clearAndSetSemantics { contentDescription = text }) {
        Text(text.take(shown) + if (shown < text.length) "▍" else "", style = style)
    }
}

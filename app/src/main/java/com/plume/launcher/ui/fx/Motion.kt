package com.plume.launcher.ui.fx

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.exp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Après ce délai sans toucher l'écran, le fond ralentit. */
private const val CALM_AFTER_MS = 1500L

/** Au-delà d'une demi-heure d'animation cumulée, l'horloge repart de zéro au prochain retour. */
private const val REWIND_AFTER_S = 1800f

/** Pause ajoutée entre deux images au repos : environ 30 images par seconde. */
private const val REST_MS = 24L

/** Un accueil qui s'endort s'immobilise après ce délai sans toucher l'écran, en ralentissant sur la fin. */
private const val SLEEP_AFTER_MS = 10_000L
private const val SLOWING_MS = 2000f

/**
 * Mouvement de l'accueil : horloge d'animation (en secondes) et inclinaison du
 * téléphone (-1..1 sur chaque axe). À lire uniquement dans une phase de dessin
 * (Canvas, drawBehind, graphicsLayer) pour ne redessiner que ce qui bouge, sans
 * recomposer l'écran à chaque image.
 */
@Stable
class Motion {
    private val clock = mutableFloatStateOf(0f)
    private val lean = mutableStateOf(Offset.Zero)
    val time: State<Float> get() = clock
    val tilt: State<Offset> get() = lean

    /** Faux en économie d'énergie, ou si Android n'anime plus rien : aucun effet ne doit se lancer. */
    var allowed by mutableStateOf(true)
        internal set

    internal var target = Offset.Zero
    private var lastTouch = SystemClock.uptimeMillis()

    /** Plus rien ne bouge jusqu'au prochain toucher. */
    internal var asleep by mutableStateOf(false)

    /** L'utilisateur vient de toucher l'écran : pleine vitesse pour des effets fluides. */
    fun touched() {
        lastTouch = SystemClock.uptimeMillis()
        if (asleep) asleep = false
    }

    private val idle get() = SystemClock.uptimeMillis() - lastTouch
    internal val calm get() = idle > CALM_AFTER_MS

    /** Vitesse d'un accueil qui s'endort : normale, puis de plus en plus lente ; 0 = endormi. */
    internal val pace get() = ((SLEEP_AFTER_MS - idle) / SLOWING_MS).coerceIn(0f, 1f)

    /** L'accueil revient : un compteur trop grand perd en précision, et les animations finiraient par saccader. */
    internal fun rewind() { if (clock.floatValue > REWIND_AFTER_S) clock.floatValue = 0f }

    internal fun step(seconds: Float) {
        clock.floatValue += seconds
        val next = lean.value + (target - lean.value) * (1f - exp(-seconds * 7f))
        // Téléphone posé : inutile de redessiner pour un tremblement invisible.
        if ((next - lean.value).getDistanceSquared() > 1e-7f) lean.value = next
    }
}

/**
 * Fait vivre le fond et les effets quand [enabled]. Pour ménager la batterie, tout
 * s'arrête (capteur compris) dès que l'accueil n'est plus au premier plan, en
 * économie d'énergie ou si les animations d'Android sont coupées. Au repos, le fond
 * tourne à ~30 images par seconde et repasse à pleine vitesse dès qu'on touche l'écran.
 * Avec [sleeps], il finit même par s'immobiliser : l'écran n'est plus redessiné du tout.
 */
@Composable
fun rememberMotion(enabled: Boolean = true, tilt: Boolean = true, sleeps: Boolean = false): Motion {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val motion = remember { Motion() }
    val allowed = rememberAnimationsAllowed()
    SideEffect { motion.allowed = allowed }
    val running = enabled && allowed
    LaunchedEffect(motion, owner, running, tilt, sleeps) {
        if (!running) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            motion.rewind()
            motion.touched()
            // S'endormir annule la boucle (et coupe le capteur) ; un toucher la relance.
            snapshotFlow { motion.asleep }.collectLatest { asleep ->
                if (asleep) return@collectLatest
                val sensor = if (tilt) TiltSensor(context, motion).also { it.start() } else null
                try {
                    var last = 0L
                    while (true) {
                        val pace = if (sleeps) motion.pace else 1f
                        if (pace == 0f) motion.asleep = true
                        withFrameNanos { now ->
                            motion.step(if (last == 0L) 0f else pace * ((now - last) / 1_000_000_000f).coerceAtMost(0.1f))
                            last = now
                        }
                        if (motion.calm) delay(REST_MS)
                    }
                } finally {
                    sensor?.stop()
                }
            }
        }
    }
    return motion
}

/** Horloge d'animation seule, sans capteur d'inclinaison. */
@Composable
fun rememberTime(): State<Float> = rememberMotion(tilt = false).time

/** Lit l'inclinaison ; la position de repos se recale doucement, seule l'inclinaison récente compte. */
private class TiltSensor(context: Context, private val motion: Motion) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var base: Offset? = null

    fun start() { sensor?.let { manager?.registerListener(this, it, PERIOD_US) } }
    fun stop() { manager?.unregisterListener(this) }

    override fun onSensorChanged(e: SensorEvent) {
        val raw = Offset(-e.values[0] / 9.81f, e.values[1] / 9.81f)
        val b = base ?: raw
        base = b + (raw - b) * 0.02f
        motion.target = Offset((raw.x - b.x).coerceIn(-1f, 1f), (raw.y - b.y).coerceIn(-1f, 1f))
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit

    private companion object {
        const val PERIOD_US = 40_000
    }
}

/** Faux en économie d'énergie, ou si l'utilisateur a supprimé les animations dans les réglages d'Android. */
@Composable
fun rememberAnimationsAllowed(): Boolean {
    val context = LocalContext.current
    fun check(): Boolean {
        val saver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        return !saver && Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    var allowed by remember { mutableStateOf(check()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { allowed = check() }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    OnResume { allowed = check() }
    return allowed
}

/** Exécute [block] à chaque retour sur l'écran (après un passage dans les réglages, par exemple). */
@Composable
fun OnResume(block: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by androidx.compose.runtime.rememberUpdatedState(block)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) current() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

/**
 * L'heure actuelle, mise à jour toutes les [periodMs] pile au changement (une
 * période d'une minute tombe à la seconde 0). S'arrête quand l'accueil n'est plus
 * visible et se remet à l'heure dès qu'il revient.
 */
@Composable
fun rememberTick(periodMs: Long): Long {
    val owner = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(owner, periodMs) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(periodMs - now % periodMs)
            }
        }
    }
    return now
}

/** Dernier point touché sur l'écran, partagé entre le fond et les effets. */
@Stable
class TouchState {
    var position by mutableStateOf<Offset?>(null)
    var time by mutableFloatStateOf(-10f)
}

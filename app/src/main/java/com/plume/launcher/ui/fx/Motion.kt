package com.plume.launcher.ui.fx

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.withFrameNanos

/**
 * Horloge d'animation en secondes. À lire uniquement dans une phase de dessin
 * (Canvas, drawBehind, graphicsLayer) pour ne redessiner que ce qui bouge,
 * sans recomposer l'écran à chaque image.
 */
@Composable
fun rememberTime(): State<Float> = produceState(0f) {
    val start = withFrameNanos { it }
    while (true) {
        withFrameNanos { value = (it - start) / 1_000_000_000f }
    }
}

/** Inclinaison du téléphone (-1..1 sur chaque axe), lissée, pour l'effet de parallaxe. */
@Composable
fun rememberTilt(): State<Offset> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var base: Offset? = null
        var smooth = Offset.Zero
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val raw = Offset(-e.values[0] / 9.81f, e.values[1] / 9.81f)
                val b = base ?: raw.also { base = it }
                // La position de repos se recale doucement : seule l'inclinaison récente compte.
                base = b + (raw - b) * 0.01f
                val target = Offset((raw.x - b.x).coerceIn(-1f, 1f), (raw.y - b.y).coerceIn(-1f, 1f))
                smooth += (target - smooth) * 0.12f
                state.value = smooth
            }

            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }
    return state
}

/** Dernier point touché sur l'écran, partagé entre le fond et les effets. */
class TouchState {
    var position by mutableStateOf<Offset?>(null)
    var time by mutableFloatStateOf(-10f)
}

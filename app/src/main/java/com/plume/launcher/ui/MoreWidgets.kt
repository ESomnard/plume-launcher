package com.plume.launcher.ui

import android.Manifest
import android.app.SearchManager
import android.content.ContentUris
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.CalendarContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle as ComposeFontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.CalEvent
import com.plume.launcher.data.CalendarRepository
import com.plume.launcher.data.NotificationCounts
import com.plume.launcher.data.Weather
import com.plume.launcher.data.WeatherRepository
import com.plume.launcher.data.hasPermission
import com.plume.launcher.engine.WidgetMath
import com.plume.launcher.model.LauncherDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
private fun Title(icon: String, text: String) {
    Text("$icon  $text", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontFamily = LocalPlumeFont.current)
}

@Composable
private fun Hint(text: String) = Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Demande une permission Android au toucher, puis relance [onGranted]. */
@Composable
private fun rememberPermissionAsk(permission: String, onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { launcher.launch(permission) }
}

/** Valeur qui se met à jour toutes les [periodMs]. */
@Composable
fun rememberTick(periodMs: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) { while (true) { delay(periodMs); now = System.currentTimeMillis() } }
    return now
}

// ------------------------------------------------------------------------------- Agenda
@Composable
fun CalendarWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ctx.hasPermission(Manifest.permission.READ_CALENDAR)) }
    val ask = rememberPermissionAsk(Manifest.permission.READ_CALENDAR) { granted = it }
    var events by remember { mutableStateOf<List<CalEvent>>(emptyList()) }
    val tick = rememberTick(5 * 60_000)
    LaunchedEffect(granted, tick) {
        if (granted) events = withContext(Dispatchers.IO) { CalendarRepository.upcoming(ctx) } ?: emptyList()
    }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design, onClick = {
        if (!granted) ask() else vm.apps.safeStart(
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), System.currentTimeMillis()))
        )
    }) {
        Column {
            Title("📅", "Agenda")
            Spacer(Modifier.height(6.dp))
            when {
                !granted -> Hint("Touche pour afficher tes rendez-vous")
                events.isEmpty() -> Hint("Rien de prévu cette semaine 🌿")
                else -> events.forEach { e ->
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (e.color != 0) Color(e.color) else cs.primary))
                        Spacer(Modifier.width(10.dp))
                        Text(whenLabel(e), fontSize = 12.sp, color = cs.primary, modifier = Modifier.width(78.dp))
                        Text(e.title, color = cs.onSurface, maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun whenLabel(e: CalEvent): String {
    val c = Calendar.getInstance().apply { timeInMillis = e.begin }
    val today = Calendar.getInstance()
    val days = ((e.begin / 86_400_000) - (today.timeInMillis / 86_400_000)).toInt()
    val dayTxt = when {
        c.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Auj."
        days <= 1 -> "Demain"
        else -> SimpleDateFormat("EEE", Locale.FRANCE).format(Date(e.begin)).replaceFirstChar { it.uppercase() }
    }
    return if (e.allDay) dayTxt else dayTxt + " " + SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(e.begin))
}

// ------------------------------------------------------------------------------- Météo
@Composable
fun WeatherWidget(design: LauncherDesign) {
    val ctx = LocalContext.current
    var located by remember { mutableStateOf(ctx.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) }
    val ask = rememberPermissionAsk(Manifest.permission.ACCESS_COARSE_LOCATION) { located = it }
    var weather by remember { mutableStateOf<Weather?>(null) }
    var failed by remember { mutableStateOf(false) }
    val tick = rememberTick(30 * 60_000)
    LaunchedEffect(located, tick) {
        val w = withContext(Dispatchers.IO) { WeatherRepository.fetch(ctx) }
        failed = w == null
        if (w != null) weather = w
    }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design) {
        val w = weather
        if (w == null) {
            Column {
                Title("🌡", "Météo")
                Hint(if (failed) "Pas de connexion pour l'instant" else "Chargement…")
            }
            return@WidgetCard
        }
        val (emoji, label) = WidgetMath.weather(w.code, night = !w.isDay)
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 44.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${w.temp}°", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, fontFamily = LocalPlumeFont.current)
                    Text("$label · ${w.min}° / ${w.max}°", fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
                Text(
                    if (located) "📍 ${w.place}" else "📍 Ma position",
                    fontSize = 12.sp, color = cs.primary,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(enabled = !located) { ask() }.padding(6.dp),
                )
            }
            if (w.hourly.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    w.hourly.forEach { (h, t) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${h}h", fontSize = 11.sp, color = cs.onSurfaceVariant)
                            Text("$t°", fontSize = 14.sp, color = cs.onSurface, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------- Notifications
@Composable
fun NotificationsWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    val counts by NotificationCounts.counts.collectAsState()
    val tick = rememberTick(3000)
    val enabled = remember(tick) { NotificationCounts.isEnabled(ctx) }
    val map = vm.byPackage
    val cs = MaterialTheme.colorScheme
    WidgetCard(design, onClick = if (!enabled) ({ vm.apps.safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) else null) {
        Column {
            Title("🔔", "Notifications" + if (enabled && counts.isNotEmpty()) " · ${counts.values.sum()}" else "")
            Spacer(Modifier.height(8.dp))
            when {
                !enabled -> Hint("Touche puis active « Plume Launcher » pour voir tes messages non lus par appli (le contenu n'est jamais lu)")
                counts.isEmpty() -> Hint("Aucune notification ✨")
                else -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    counts.entries.sortedByDescending { it.value }.take(5).forEach { (pkg, n) ->
                        val app = map[pkg]
                        Box(Modifier.clickable { app?.let { vm.apps.launch(it) } }) {
                            if (app != null) Image(app.icon, app.entry.label, Modifier.size(44.dp))
                            else Box(Modifier.size(44.dp).clip(CircleShape).background(cs.surfaceVariant))
                            Text(
                                "$n", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Color(0xFFFF3B30))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------- Pas
@Composable
fun StepsWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    val needsPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    var granted by remember { mutableStateOf(!needsPerm || ctx.hasPermission(Manifest.permission.ACTIVITY_RECOGNITION)) }
    val ask = if (needsPerm) rememberPermissionAsk(Manifest.permission.ACTIVITY_RECOGNITION) { granted = it } else ({})
    var steps by remember { mutableIntStateOf(-1) }
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensor = remember { sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    DisposableEffect(granted) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { steps = vm.prefs.stepsToday(e.values[0].toLong()) }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (granted && sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm?.unregisterListener(l) }
    }
    val goal = 8000
    val cs = MaterialTheme.colorScheme
    val colors = design.palette.map { Color(it) }
    WidgetCard(design, onClick = if (!granted) ask else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(64.dp)) {
                    drawArc(cs.onSurface.copy(alpha = 0.12f), -90f, 360f, false, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                    drawArc(Brush.sweepGradient(colors + colors.first()), -90f, 360f * (steps.coerceAtLeast(0) / goal.toFloat()).coerceAtMost(1f), false,
                        style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                }
                Text("👟", fontSize = 22.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Pas du jour", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    when {
                        sensor == null -> "Pas de capteur de pas"
                        !granted -> "Touche pour autoriser"
                        steps < 0 -> "Marche un peu…"
                        else -> "%,d".format(Locale.FRANCE, steps).replace(',', ' ') + " / $goal"
                    },
                    fontSize = if (steps >= 0 && granted) 22.sp else 13.sp, color = cs.primary, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ------------------------------------------------------------------------------- Horloges du monde
@Composable
fun WorldClockWidget(design: LauncherDesign) {
    val now = rememberTick(30_000)
    val cs = MaterialTheme.colorScheme
    val cities = listOf("Paris" to "Europe/Paris", "New York" to "America/New_York", "Tokyo" to "Asia/Tokyo", "Sydney" to "Australia/Sydney")
    WidgetCard(design) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            cities.forEach { (name, tz) ->
                val cal = Calendar.getInstance(TimeZone.getTimeZone(tz)).apply { timeInMillis = now }
                val h = cal.get(Calendar.HOUR_OF_DAY)
                val fmt = SimpleDateFormat("HH:mm", Locale.FRANCE).apply { timeZone = TimeZone.getTimeZone(tz) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (h in 7..19) "☀️" else "🌙", fontSize = 18.sp)
                    Text(fmt.format(Date(now)), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, fontFamily = LocalPlumeFont.current)
                    Text(name, fontSize = 11.sp, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------- Progression
@Composable
fun ProgressWidget(design: LauncherDesign) {
    val now = rememberTick(60_000)
    val p = WidgetMath.progress(Calendar.getInstance().apply { timeInMillis = now })
    val cs = MaterialTheme.colorScheme
    val colors = design.palette.map { Color(it) }
    WidgetCard(design) {
        Column {
            listOf("Jour" to p.day, "Semaine" to p.week, "Mois" to p.month, "Année" to p.year).forEachIndexed { i, (label, v) ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, fontSize = 13.sp, color = cs.onSurface, modifier = Modifier.width(70.dp))
                    Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)).background(cs.onSurface.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(v).height(8.dp).clip(RoundedCornerShape(50)).background(colors[i % colors.size]))
                    }
                    Text("${(v * 100).toInt()} %", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.width(48.dp).padding(start = 8.dp))
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------- Lune
@Composable
fun MoonWidget(design: LauncherDesign) {
    val now = rememberTick(30 * 60_000)
    val m = WidgetMath.moonPhase(now)
    val cs = MaterialTheme.colorScheme
    WidgetCard(design) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.emoji, fontSize = 46.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(m.name, fontWeight = FontWeight.SemiBold, color = cs.onSurface, fontFamily = LocalPlumeFont.current)
                Hint("Éclairée à ${m.illumination} % · ${m.age.toInt()} jours")
            }
        }
    }
}

// ------------------------------------------------------------------------------- Citation
@Composable
fun QuoteWidget(design: LauncherDesign) {
    val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
    val (q, author) = WidgetMath.quoteOfDay(day)
    val cs = MaterialTheme.colorScheme
    WidgetCard(design) {
        Column {
            Text("« $q »", color = cs.onSurface, fontSize = 16.sp, fontStyle = ComposeFontStyle.Italic, fontFamily = LocalPlumeFont.current)
            Spacer(Modifier.height(6.dp))
            Text("— $author", color = cs.primary, fontSize = 13.sp)
        }
    }
}

// ------------------------------------------------------------------------------- Stockage
@Composable
fun StorageWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val tick = rememberTick(10 * 60_000)
    val (free, total) = remember(tick) {
        val s = StatFs(Environment.getDataDirectory().path)
        s.availableBytes to s.totalBytes
    }
    val used = 1f - free.toFloat() / total.coerceAtLeast(1)
    val cs = MaterialTheme.colorScheme
    WidgetCard(design, onClick = { vm.apps.safeStart(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) }) {
        Column {
            Title("💾", "Stockage")
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(cs.onSurface.copy(alpha = 0.12f))) {
                Box(Modifier.fillMaxWidth(used).height(10.dp).clip(RoundedCornerShape(50)).background(if (used > 0.9f) Color(0xFFFF6B6B) else cs.primary))
            }
            Spacer(Modifier.height(4.dp))
            Hint("%.1f Go libres sur %.0f Go".format(Locale.FRANCE, free / 1e9, total / 1e9))
        }
    }
}

// ------------------------------------------------------------------------------- Lampe torche
@Composable
fun FlashlightWidget(design: LauncherDesign) {
    val ctx = LocalContext.current
    val cm = remember { ctx.getSystemService(CameraManager::class.java) }
    val camId = remember {
        runCatching { cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull()
    }
    var on by remember { mutableStateOf(false) }
    DisposableEffect(camId) {
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(id: String, enabled: Boolean) { if (id == camId) on = enabled }
        }
        runCatching { cm.registerTorchCallback(cb, null) }
        onDispose { runCatching { cm.unregisterTorchCallback(cb) } }
    }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design, onClick = { camId?.let { id -> runCatching { cm.setTorchMode(id, !on) } } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(CircleShape)
                    .background(if (on) Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFC107))) else SolidColor(cs.onSurface.copy(alpha = 0.1f))),
                contentAlignment = Alignment.Center,
            ) { Text("🔦", fontSize = 24.sp) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Lampe torche", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Hint(if (camId == null) "Pas de flash sur cet appareil" else if (on) "Allumée — touche pour éteindre" else "Éteinte — touche pour allumer")
            }
        }
    }
}

// ------------------------------------------------------------------------------- Recherche
@Composable
fun SearchWidget(vm: LauncherViewModel, design: LauncherDesign) {
    var q by remember { mutableStateOf("") }
    val cs = MaterialTheme.colorScheme
    fun go() {
        if (q.isBlank()) return
        val ok = vm.apps.safeStart(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))
        if (!ok) vm.apps.safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))
        q = ""
    }
    WidgetCard(design) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔍", fontSize = 20.sp)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (q.isEmpty()) Text("Rechercher sur le web…", color = cs.onSurfaceVariant)
                BasicTextField(
                    q, { q = it }, singleLine = true,
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 16.sp),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { go() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("→", color = cs.primary, fontSize = 20.sp, modifier = Modifier.clickable { go() }.padding(start = 8.dp))
        }
    }
}

package com.plume.launcher.ui

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle as ComposeFontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.plume.launcher.data.CalEvent
import com.plume.launcher.data.CalendarRepository
import com.plume.launcher.data.NotificationCounts
import com.plume.launcher.data.SystemActions
import com.plume.launcher.data.Weather
import com.plume.launcher.data.WeatherRepository
import com.plume.launcher.data.hasPermission
import com.plume.launcher.engine.AgendaMath
import com.plume.launcher.engine.WidgetMath
import com.plume.launcher.engine.WorldCity
import com.plume.launcher.engine.WorldClocks
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.ui.fx.OnResume
import com.plume.launcher.ui.fx.rememberTick
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
private fun Title(icon: String, text: String) {
    Text("$icon  $text", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontFamily = LocalPlumeFont.current)
}

@Composable
private fun Hint(text: String) = Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Une réponse plus rapide que ça ne vient pas d'un humain : Android n'a rien affiché. */
private const val NO_DIALOG_MS = 400L

/** Permission accordée ? Relue à chaque retour sur l'accueil : elle peut changer dans les réglages d'Android. */
@Composable
internal fun rememberGranted(permission: String): MutableState<Boolean> {
    val ctx = LocalContext.current
    val granted = remember { mutableStateOf(ctx.hasPermission(permission)) }
    OnResume { granted.value = ctx.hasPermission(permission) }
    return granted
}

/** Demande une permission Android au toucher. Refusée pour de bon, Android ne montre plus rien : on ouvre les infos de Plume. */
@Composable
internal fun rememberPermissionAsk(vm: LauncherViewModel, permission: String, onResult: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    var askedAt by remember { mutableLongStateOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        onResult(ok)
        if (!ok && SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MS) vm.apps.safeStart(SystemActions.appInfo(ctx))
    }
    return { askedAt = SystemClock.elapsedRealtime(); launcher.launch(permission) }
}

// ------------------------------------------------------------------------------- Agenda
@Composable
fun CalendarWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    var granted by rememberGranted(Manifest.permission.READ_CALENDAR)
    val ask = rememberPermissionAsk(vm, Manifest.permission.READ_CALENDAR) { granted = it }
    var events by remember { mutableStateOf<List<CalEvent>>(emptyList()) }
    val now = rememberTick(60_000)
    // Relu toutes les 5 minutes, et dès qu'on revient de l'appli Agenda.
    var visits by remember { mutableIntStateOf(0) }
    OnResume { visits++ }
    LaunchedEffect(granted, now / 300_000, visits) {
        if (granted) events = withContext(Dispatchers.IO) { CalendarRepository.upcoming(ctx) } ?: emptyList()
    }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design, onClick = {
        if (!granted) ask() else vm.apps.safeStart(
            Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), System.currentTimeMillis()))
        )
    }) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Title("📅", "Agenda") }
                if (granted) Icon(
                    PlumeIcons.Add, "Ajouter un rendez-vous", tint = cs.primary,
                    modifier = Modifier.clip(CircleShape).widgetTouch { vm.apps.safeStart(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)) }.padding(8.dp),
                )
            }
            if (!granted) Spacer(Modifier.height(6.dp))
            when {
                !granted -> Hint("Touche pour afficher tes rendez-vous")
                events.isEmpty() -> Hint("Rien de prévu cette semaine 🌿")
                else -> {
                    // Colonne juste assez large pour l'heure la plus longue, quelle que soit la police.
                    val hours = events.map { AgendaMath.whenLabel(it.begin, it.end, it.allDay, now, ZoneId.systemDefault()) }
                    val style = LocalTextStyle.current.copy(fontSize = 12.sp)
                    val measurer = rememberTextMeasurer()
                    val widest = with(LocalDensity.current) { hours.maxOf { measurer.measure(it, style, maxLines = 1).size.width }.toDp() }
                    events.zip(hours) { e, hour ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).widgetTouch(label = "Ouvrir") { vm.apps.safeStart(viewEvent(e)) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(if (e.color != 0) Color(e.color) else cs.primary))
                            Spacer(Modifier.width(10.dp))
                            Text(hour, fontSize = 12.sp, color = cs.primary, maxLines = 1, modifier = Modifier.width(widest + 1.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(e.title, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** Ouvre ce rendez-vous dans l'appli Agenda, au bon jour s'il se répète. */
private fun viewEvent(e: CalEvent) = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)

// ------------------------------------------------------------------------------- Météo
@Composable
fun WeatherWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    val city = vm.weatherCity
    var located by rememberGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
    var choosing by remember { mutableStateOf(false) }
    var weather by remember { mutableStateOf<Weather?>(null) }
    var failed by remember { mutableStateOf(false) }
    val now = rememberTick(60_000)
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(city, located, now / 1_800_000) {
        // Dernière météo connue tout de suite, puis celle du moment.
        weather = withContext(Dispatchers.IO) { WeatherRepository.last(ctx, city) }
        var found = false
        // Sans réseau, nouvel essai chaque minute, mais seulement quand l'accueil est à l'écran.
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (!found) {
                val fresh = WeatherRepository.fetch(ctx, city)
                found = fresh != null
                failed = !found
                if (fresh != null) weather = fresh else delay(60_000)
            }
        }
    }
    val cs = MaterialTheme.colorScheme
    val w = weather
    val town = w?.place?.substringBefore(',')?.substringBefore(" (")
    // Le détail : l'appli météo du téléphone, sinon une recherche.
    WidgetCard(design, onClick = {
        val app = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, "android.intent.category.APP_WEATHER")
        if (!vm.apps.safeStart(app)) vm.apps.searchWeb("météo " + town?.takeIf { it != "Ici" }.orEmpty())
    }) {
        if (w == null) Column {
            Title("🌡", "Météo")
            Hint(if (failed) "Pas de connexion pour l'instant" else "Chargement…")
        } else Column {
            val (emoji, label) = WidgetMath.weather(w.code, night = !w.isDay)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, fontSize = 40.sp)
                Spacer(Modifier.width(12.dp))
                Text("${w.temp}°", Modifier.weight(1f), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, fontFamily = LocalPlumeFont.current)
                Text(
                    "📍 $town" + if (WeatherRepository.isDefault(w)) " · changer" else "",
                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 190.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.08f))
                        .widgetTouch(label = "Choisir la ville") { choosing = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            Text("$label · ${w.min}° / ${w.max}°", fontSize = 14.sp, color = cs.onSurfaceVariant)
            if (w.rainHour != null && !WidgetMath.isWet(w.code)) Text(
                "☔ Pluie probable vers ${w.rainHour} h", fontSize = 14.sp, color = cs.onSurface, modifier = Modifier.padding(top = 4.dp),
            )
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
    if (choosing) CityDialog(vm, located, onLocated = { located = it }) { choosing = false }
}

/** Ville de la météo : cherchée par son nom, ou la position du téléphone. */
@Composable
private fun CityDialog(vm: LauncherViewModel, located: Boolean, onLocated: (Boolean) -> Unit, close: () -> Unit) {
    val ask = rememberPermissionAsk(vm, Manifest.permission.ACCESS_COARSE_LOCATION) { ok -> onLocated(ok); if (ok) { vm.chooseCity(null); close() } }
    InputDialog(
        "Météo de quelle ville ?", close,
        text = {
            Column {
                CitySearch { vm.chooseCity(it.place); close() }
                Text(
                    "📍 Là où je suis", color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { if (located) { vm.chooseCity(null); close() } else ask() }.padding(12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Annuler") } },
    )
}

/** Cherche une ville par son nom ; [onPick] reçoit celle qu'on touche. */
@Composable
private fun CitySearch(onPick: (WeatherRepository.City) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<WeatherRepository.City>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        message = null
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(400) // on attend la fin de la frappe
        runCatching { WeatherRepository.searchCity(query) }
            .onSuccess { results = it; if (it.isEmpty()) message = "Aucune ville trouvée" }
            .onFailure { if (it is CancellationException) throw it; message = "Pas de connexion pour l'instant" }
    }
    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Nom de la ville") }, modifier = Modifier.fillMaxWidth())
    Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
        results.forEach { city ->
            Text(
                city.place.name, color = cs.onSurface,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { query = ""; onPick(city) }.padding(12.dp),
            )
        }
    }
    message?.let { Text(it, color = cs.onSurfaceVariant, modifier = Modifier.padding(12.dp)) }
}

// ------------------------------------------------------------------------------- Notifications
@Composable
fun NotificationsWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    val counts by NotificationCounts.counts.collectAsState()
    var enabled by remember { mutableStateOf(NotificationCounts.isEnabled(ctx)) }
    OnResume { enabled = NotificationCounts.isEnabled(ctx) }
    val map = vm.byPackage
    // Seulement les apps du tiroir : pas les services d'Android.
    val mine = counts.filterKeys { it in map }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design, onClick = if (!enabled) ({ vm.apps.safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) else null) {
        Column {
            Title("🔔", "Notifications" + if (enabled && mine.isNotEmpty()) " · ${mine.values.sum()}" else "")
            Spacer(Modifier.height(8.dp))
            when {
                !enabled -> Hint("Touche puis active « Plume Launcher » pour voir tes messages non lus par appli (le contenu n'est jamais lu)")
                mine.isEmpty() -> Hint("Aucune notification ✨")
                else -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    mine.entries.sortedByDescending { it.value }.take(5).forEach { (id, n) ->
                        val app = map.getValue(id)
                        Box(Modifier.widgetTouch { vm.launch(app) }) {
                            Image(app.icon, design.labelOf(app), Modifier.size(44.dp), colorFilter = rememberIconFilter(design))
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
    // Cette permission n'existe que depuis Android 10.
    var allowed by if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) rememberGranted(Manifest.permission.ACTIVITY_RECOGNITION) else remember { mutableStateOf(true) }
    val granted = allowed
    val ask = rememberPermissionAsk(vm, Manifest.permission.ACTIVITY_RECOGNITION) { allowed = it }
    var steps by remember { mutableIntStateOf(vm.prefs.lastSteps().takeIf { it > 0 } ?: -1) }
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensor = remember { sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(granted, sensor, owner) {
        if (!granted || sensor == null) return@LaunchedEffect
        // Le capteur n'est écouté que quand l'accueil est visible ; il compte tout seul le reste du temps.
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val l = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) { steps = vm.prefs.stepsToday(e.values[0].toLong()) }
                override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
            }
            sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            try { awaitCancellation() } finally { sm.unregisterListener(l) }
        }
    }
    val goal = vm.stepGoal
    var choosing by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val colors = design.palette.map { Color(it) }
    WidgetCard(design, onClick = if (sensor == null) null else if (!granted) ask else ({ choosing = true })) {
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
                        else -> "${thousands(steps)} / ${thousands(goal)}"
                    },
                    fontSize = if (steps >= 0 && granted) 22.sp else 13.sp, color = cs.primary, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
    if (choosing) StepGoalDialog(vm) { choosing = false }
}

private fun thousands(n: Int) = "%,d".format(Locale.FRANCE, n)

@Composable
private fun StepGoalDialog(vm: LauncherViewModel, close: () -> Unit) {
    CloseWithHome(close)
    var goal by remember { mutableIntStateOf(vm.stepGoal) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Ton objectif") },
        text = {
            Column {
                Text("${thousands(goal)} pas par jour", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Slider(
                    goal.toFloat(), { goal = (it / 500).roundToInt() * 500 }, valueRange = 2000f..20000f,
                    modifier = Modifier.semantics { contentDescription = "Pas par jour" },
                )
            }
        },
        confirmButton = { TextButton(onClick = { vm.chooseStepGoal(goal); close() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = close) { Text("Annuler") } },
    )
}

// ------------------------------------------------------------------------------- Horloges du monde
@Composable
fun WorldClockWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val now = Instant.ofEpochMilli(rememberTick(60_000))
    val here = ZoneId.systemDefault()
    val cs = MaterialTheme.colorScheme
    var choosing by remember { mutableStateOf(false) }
    WidgetCard(design, onClick = { choosing = true }) {
        if (vm.worldClocks.isEmpty()) Hint("Touche pour choisir tes villes")
        Row(Modifier.fillMaxWidth()) {
            vm.worldClocks.forEach { city ->
                val zone = ZoneId.of(city.zone)
                val time = now.atZone(zone)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (time.hour in 7..19) "☀️" else "🌙", fontSize = 18.sp)
                    Text("%02d:%02d".format(time.hour, time.minute), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, fontFamily = LocalPlumeFont.current, maxLines = 1)
                    Text(city.name, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(WorldClocks.shift(zone, here, now).ifEmpty { "ici" }, fontSize = 11.sp, color = cs.primary, maxLines = 1)
                }
            }
        }
    }
    if (choosing) WorldClockDialog(vm) { choosing = false }
}

/** Les villes affichées : en retirer, ou en chercher d'autres. */
@Composable
private fun WorldClockDialog(vm: LauncherViewModel, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val cities = vm.worldClocks
    InputDialog(
        "Horloges du monde", close,
        text = {
            Column {
                cities.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f), color = cs.onSurface)
                        IconButton(onClick = { vm.chooseWorldClocks(cities - c) }) { Icon(PlumeIcons.Close, "Retirer ${c.name}") }
                    }
                }
                if (cities.size < WorldClocks.MAX) CitySearch { found ->
                    val city = WorldCity(found.place.name.substringBefore(','), found.zone)
                    if (city !in cities && WorldClocks.isZone(city.zone)) vm.chooseWorldClocks(cities + city)
                } else Hint("${WorldClocks.MAX} villes au maximum : retires-en une pour en ajouter une autre.")
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("OK") } },
    )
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
    val day = Calendar.getInstance().apply { timeInMillis = rememberTick(60_000) }.get(Calendar.DAY_OF_YEAR)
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
    WidgetCard(design, onClick = if (camId == null) null else ({ runCatching { cm.setTorchMode(camId, !on) } })) {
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
    val focus = remember { FocusRequester() }
    fun go() {
        if (q.isBlank()) return
        vm.apps.searchWeb(q)
        q = ""
    }
    WidgetCard(design, onClick = { focus.requestFocus() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔍", fontSize = 20.sp)
            Spacer(Modifier.width(10.dp))
            HomeTextField(q, { q = it }, "Rechercher sur le web…", focus, Modifier.weight(1f), fontSize = 16.sp, onSearch = ::go)
            RoundButton(PlumeIcons.Send, "Rechercher sur le web", MaterialTheme.colorScheme.primary, size = 40.dp) { go() }
        }
    }
}

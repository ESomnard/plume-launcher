package com.plume.launcher.ui

import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.NotificationCounts
import com.plume.launcher.data.Weather
import com.plume.launcher.data.WeatherRepository
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.engine.WidgetMath
import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.ui.fx.rememberTick
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** L'accueil en création libre ; ses outils d'édition sont dans [FreeEditor]. */
@Composable
fun FreeHome(vm: LauncherViewModel, design: LauncherDesign, screen: IntSize, ui: HomeUi) {
    if (screen.width == 0) return
    CompositionLocalProvider(LocalLiveValues provides rememberLiveValues(vm)) {
        Box(Modifier.fillMaxSize()) {
            // Aussi haute que l'écran, la toile ne bouge que si le clavier couvre le widget où l'on écrit.
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize().homeInsets(vm, ui, WindowInsets(0)).backAfterTyping(vm, scroll).verticalScroll(scroll, enabled = false)) {
                Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { screen.height.toDp() })) {
                    vm.canvas.sorted.forEach { e -> key(e.id) { FreeElementView(vm, design, e, screen, vm.editing) } }
                }
            }
            if (vm.editing) EditorLayer(vm, design, ui)
        }
    }
}

/** Valeurs en direct utilisables dans les textes libres : « {batterie} », « {temp} »… */
val LocalLiveValues = compositionLocalOf<Map<String, String>> { emptyMap() }

/** Calcule seulement les valeurs utilisées par les textes de la création. */
@Composable
private fun rememberLiveValues(vm: LauncherViewModel): Map<String, String> {
    val used = vm.canvas.elements.filter { it.kind == ElementKind.TEXT }.map { it.text }.filter { '{' in it }
    if (used.isEmpty()) return emptyMap()
    fun uses(name: String) = used.any { "{$name" in it }
    val ctx = LocalContext.current
    // Les secondes ne sont suivies que si un texte les affiche.
    val now = rememberTick(if (uses("seconde")) 1000 else 60_000)
    val battery = rememberBattery().level
    val notifs by NotificationCounts.counts.collectAsState()
    var weather by remember { mutableStateOf<Weather?>(null) }
    val needsWeather = uses("temp") || uses("meteo")
    LaunchedEffect(needsWeather, vm.weatherCity, now / 1_800_000) {
        if (!needsWeather) return@LaunchedEffect
        weather = withContext(Dispatchers.IO) { WeatherRepository.last(ctx, vm.weatherCity) }
        WeatherRepository.fetch(ctx, vm.weatherCity)?.let { weather = it }
    }
    var screenMs by remember { mutableLongStateOf(-1) }
    val needsScreen = uses("ecran")
    LaunchedEffect(needsScreen, now / 60_000) { if (needsScreen) screenMs = withContext(Dispatchers.IO) { vm.usageRepo.todayScreenTimeMs() } }
    val free = remember(now / 600_000) { StatFs(Environment.getDataDirectory().path).availableBytes }
    val date = Date(now)
    fun part(pattern: String) = SimpleDateFormat(pattern, Locale.FRANCE).format(date)
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val p = WidgetMath.progress(cal)
    return buildMap {
        put("heure", part("HH:mm"))
        put("minute", part("mm"))
        put("seconde", part("ss"))
        put("jour", part("EEEE"))
        put("date", part("d MMMM"))
        put("mois", part("MMMM"))
        put("annee", part("yyyy"))
        put("batterie", if (battery >= 0) "$battery %" else "—")
        put("charge", if (battery >= 0) "$battery" else "—")
        put("notifs", notifs.values.sum().toString())
        vm.installed.forEach { app -> notifs[app.id]?.let { n -> put("notifs:" + app.entry.label.lowercase(), n.toString()) } }
        put("ecran", if (screenMs >= 0) DesignEngine.formatDuration(screenMs) else "—")
        put("stockage", "%.1f Go".format(Locale.FRANCE, free / 1e9))
        put("jour%", "${(p.day * 100).toInt()} %")
        put("annee%", "${(p.year * 100).toInt()} %")
        put("lune", WidgetMath.moonPhase(now).emoji)
        put("citation", WidgetMath.quoteOfDay(cal.get(Calendar.DAY_OF_YEAR)).first)
        put("prenom", vm.answers.name)
        put("pas", vm.prefs.lastSteps().toString())
        weather?.let { w ->
            put("temp", "${w.temp}°")
            put("meteo", WidgetMath.weather(w.code, !w.isDay).let { "${it.first} ${it.second}" })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FreeElementView(vm: LauncherViewModel, design: LauncherDesign, e: FreeElement, screen: IntSize, editing: Boolean) {
    val d = LocalDensity.current
    val wPx = e.w * screen.width
    val hPx = e.h * screen.width
    val wDp = with(d) { wPx.toDp() }
    val hDp = with(d) { hPx.toDp() }
    val selected = editing && vm.selected == e.id
    val outline = MaterialTheme.colorScheme.onSurface
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier
            .offset { IntOffset((e.x * screen.width - wPx / 2).toInt(), (e.y * screen.height - hPx / 2).toInt()) }
            .size(wDp, hDp)
            .graphicsLayer {
                rotationZ = e.rotation
                if (e.kind != ElementKind.SHAPE && e.kind != ElementKind.CIRCLE) alpha = e.alpha
            }
            .then(if (selected) Modifier.drawWithContent {
                drawContent()
                drawRoundRect(
                    outline, cornerRadius = CornerRadius(12f),
                    style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
            } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        ElementContent(vm, design, e, hDp, wDp, editing) { menu = true }
        if (e.kind == ElementKind.APP && !editing) {
            vm.byPackage[e.packageName]?.let { AppMenu(it, vm, design, menu) { menu = false } }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ElementContent(
    vm: LauncherViewModel, design: LauncherDesign, e: FreeElement,
    hDp: androidx.compose.ui.unit.Dp, wDp: androidx.compose.ui.unit.Dp, editing: Boolean, onLongPress: () -> Unit,
) {
    val color = Color(e.color)
    val color2 = e.color2?.let { Color(it) }
    val brush = Brush.linearGradient(listOf(color, color2 ?: color))
    val font = e.font.family()
    // Texte clair : ombre sombre ; texte foncé : halo clair. Il se détache de n'importe quel fond.
    val halo = if (color.luminance() > 0.2f) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.5f)
    val glow = if (e.glow) Shadow(color.copy(alpha = 0.9f), blurRadius = 28f) else Shadow(halo, blurRadius = 6f)
    val textStyle = TextStyle(
        brush = brush, fontFamily = font, fontWeight = if (e.bold) FontWeight.Bold else FontWeight.Normal,
        fontSize = (hDp.value * 0.62f).sp, shadow = glow, textAlign = TextAlign.Center,
    )
    when (e.kind) {
        ElementKind.APP -> {
            val app = vm.byPackage[e.packageName]
            if (app == null) {
                Text("?", color = color)
                return
            }
            Column(
                Modifier.fillMaxSize().then(
                    if (!editing) Modifier.combinedClickable(onClick = { vm.launch(app) }, onLongClick = onLongPress) else Modifier
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val iconSize = if (e.showLabel) minOf(wDp * 0.8f, hDp * 0.68f) else minOf(wDp, hDp) * 0.92f
                ShapedIcon(app, design, iconSize, describe = !e.showLabel)
                if (e.showLabel) {
                    Text(
                        design.labelOf(app), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = textStyle.copy(fontSize = (hDp.value * 0.12f).coerceIn(8f, 30f).sp),
                    )
                }
            }
        }
        ElementKind.CLOCK -> {
            val txt = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(rememberTick(60_000)))
            val clockDesign = design.copy(
                clock = e.clock, clockScale = hDp.value / 105f,
                palette = listOf(e.color, e.color2 ?: e.color, e.color), accent = e.color,
            )
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                StyledClock(clockDesign, txt)
            }
        }
        ElementKind.DATE -> Text(
            SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(Date(rememberTick(60_000))).replaceFirstChar { it.uppercase() },
            style = textStyle.copy(fontSize = (hDp.value * 0.5f).sp), maxLines = 1,
        )
        ElementKind.TEXT -> Text(
            WidgetMath.resolve(e.text.ifEmpty { "Texte" }, LocalLiveValues.current),
            style = textStyle, maxLines = 3,
        )
        ElementKind.SHAPE, ElementKind.CIRCLE -> {
            val shape = if (e.kind == ElementKind.CIRCLE) CircleShape else RoundedCornerShape(minOf(wDp, hDp) * e.corner)
            val fill = if (e.glass) Brush.linearGradient(listOf(color.copy(alpha = e.alpha), (color2 ?: color).copy(alpha = e.alpha * 0.4f)))
            else Brush.linearGradient(listOf(color.copy(alpha = e.alpha), (color2 ?: color).copy(alpha = e.alpha)))
            Box(
                Modifier.fillMaxSize().clip(shape).background(fill)
                    .then(if (e.glass) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.35f), shape) else Modifier)
            )
        }
        ElementKind.WIDGET -> Box(Modifier.width(wDp)) {
            e.widget?.let { HomeWidget(it, vm, design) }
        }
        ElementKind.APPWIDGET -> e.appWidgetId?.let { id ->
            HostedAppWidget(vm, id, Modifier.fillMaxSize().clip(RoundedCornerShape(minOf(wDp, hDp) * e.corner)))
        }
        ElementKind.IMAGE -> {
            val img = vm.images[e.id]
            if (img != null) {
                Image(img, null, Modifier.fillMaxSize().clip(RoundedCornerShape(minOf(wDp, hDp) * e.corner)), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.1f)))
            }
        }
    }
}

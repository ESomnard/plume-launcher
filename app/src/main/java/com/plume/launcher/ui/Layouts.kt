package com.plume.launcher.ui

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import com.plume.launcher.ui.fx.LocalAnimTime
import com.plume.launcher.ui.fx.riseIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Contenu central de l'accueil selon le style de launcher choisi. */
@Composable
fun LayoutContent(vm: LauncherViewModel, design: LauncherDesign, modifier: Modifier) {
    val map = vm.byPackage
    // Sans dock, les apps du dock rejoignent l'accueil.
    val grid = design.layout in setOf(HomeLayout.GLASS, HomeLayout.DOTS, HomeLayout.BENTO, HomeLayout.FREE)
    // Les styles en grille affichent les dossiers ; les autres (liste, texte, tuiles…)
    // montrent leurs apps à plat, à la suite.
    val apps = ((if (design.dock == DockStyle.NONE) design.dockApps else emptyList()) + design.homeApps +
        (if (grid) emptyList() else design.folders.flatMap { it.apps }))
        .distinct().mapNotNull { map[it] }
    when (design.layout) {
        HomeLayout.GLASS, HomeLayout.DOTS -> GlassLayout(vm, design, apps, modifier)
        HomeLayout.LIST -> ListLayout(vm, design, apps, modifier)
        HomeLayout.TEXT -> TextLayout(vm, design, apps, modifier)
        HomeLayout.TERMINAL -> TerminalLayout(vm, design, apps, modifier)
        HomeLayout.BENTO -> BentoLayout(vm, design, apps, modifier)
        HomeLayout.TILES -> TilesLayout(vm, design, apps, modifier)
        HomeLayout.ORBIT -> OrbitLayout(vm, design, apps, modifier)
        HomeLayout.FREE -> GlassLayout(vm, design, apps, modifier) // rendu à part, en plein écran
    }
}

@Composable
private fun OtherWidgets(vm: LauncherViewModel, design: LauncherDesign, except: Set<WidgetType> = setOf(WidgetType.CLOCK)) {
    design.widgets.filter { it !in except }.forEachIndexed { i, w ->
        Box(Modifier.riseIn(i + 1, design.layout)) { HomeWidget(w, vm, design) }
    }
    AppWidgetsBlock(vm)
}

// ------------------------------------------------------------------- Verre & néon / Dot matrix
@Composable
private fun GlassLayout(vm: LauncherViewModel, design: LauncherDesign, apps: List<InstalledApp>, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        design.widgets.forEachIndexed { i, w -> Box(Modifier.riseIn(i, design.layout)) { HomeWidget(w, vm, design) } }
        AppWidgetsBlock(vm)
        Spacer(Modifier.height(8.dp))
        AppGrid(apps, vm, design, design.folders)
    }
}

// ------------------------------------------------------------------- Liste épurée (Niagara)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListLayout(vm: LauncherViewModel, design: LauncherDesign, apps: List<InstalledApp>, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val font = LocalPlumeFont.current
    Column(modifier.verticalScroll(rememberScrollState())) {
        if (WidgetType.CLOCK in design.widgets) HomeWidget(WidgetType.CLOCK, vm, design)
        Spacer(Modifier.height(16.dp))
        apps.forEachIndexed { i, app ->
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.riseIn(i, design.layout)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .combinedClickable(onClick = { vm.apps.launch(app) }, onLongClick = { menu = true })
                        .padding(vertical = 9.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ShapedIcon(app, design, (40 * design.iconScale).dp)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        design.labelOf(app), color = cs.onSurface, fontFamily = font,
                        fontSize = (24 * design.iconScale).sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = if (isDark(design)) 0.6f else 0f), blurRadius = 8f)),
                    )
                }
                AppMenu(app, vm, design, menu) { menu = false }
            }
        }
        Spacer(Modifier.height(12.dp))
        OtherWidgets(vm, design)
    }
}

// ------------------------------------------------------------------- Texte pur (Olauncher)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TextLayout(vm: LauncherViewModel, design: LauncherDesign, apps: List<InstalledApp>, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val font = LocalPlumeFont.current
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        if (WidgetType.CLOCK in design.widgets) HomeWidget(WidgetType.CLOCK, vm, design)
        Spacer(Modifier.height(48.dp))
        apps.take(9).forEachIndexed { i, app ->
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.riseIn(i, design.layout)) {
                Text(
                    design.labelOf(app),
                    color = cs.onSurface, fontFamily = font,
                    fontSize = (28 * design.iconScale).sp, fontWeight = FontWeight.Light,
                    modifier = Modifier.fillMaxWidth()
                        .combinedClickable(onClick = { vm.apps.launch(app) }, onLongClick = { menu = true })
                        .padding(vertical = 10.dp),
                )
                AppMenu(app, vm, design, menu) { menu = false }
            }
        }
    }
}

// ------------------------------------------------------------------- Terminal
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TerminalLayout(vm: LauncherViewModel, design: LauncherDesign, apps: List<InstalledApp>, modifier: Modifier) {
    val green = Color(design.accent)
    val time = LocalAnimTime.current
    val battery = rememberBatteryLevel()
    val mono = FontFamily.Monospace
    val now = remember { SimpleDateFormat("EEE d MMM HH:mm", Locale.FRANCE).format(Date()) }
    @Composable
    fun line(text: String, alpha: Float = 1f, size: Int = 15) =
        Text(text, color = green.copy(alpha = alpha), fontFamily = mono, fontSize = size.sp,
            style = TextStyle(shadow = Shadow(green.copy(alpha = 0.6f), blurRadius = 10f)))
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
            .clip(RoundedCornerShape(design.cornerRadius.dp)).background(Color.Black.copy(alpha = 0.72f)).padding(16.dp)
    ) {
        line("Last login: $now on ttys001", 0.55f, 12)
        Spacer(Modifier.height(10.dp))
        if (WidgetType.CLOCK in design.widgets) HomeWidget(WidgetType.CLOCK, vm, design)
        Spacer(Modifier.height(10.dp))
        if (battery >= 0) {
            val bars = battery / 10
            line("$ battery")
            line("  $battery% [" + "#".repeat(bars) + "-".repeat(10 - bars) + "]", 0.85f)
            Spacer(Modifier.height(10.dp))
        }
        line("$ ls ~/apps")
        apps.forEachIndexed { i, app ->
            var menu by remember { mutableStateOf(false) }
            Box {
                Text(
                    "  [%02d] ".format(i + 1) + design.labelOf(app).lowercase().replace(' ', '_') + "/",
                    color = green, fontFamily = mono, fontSize = (17 * design.iconScale).sp,
                    modifier = Modifier.fillMaxWidth().riseIn(i, design.layout)
                        .combinedClickable(onClick = { vm.apps.launch(app) }, onLongClick = { menu = true })
                        .padding(vertical = 5.dp),
                )
                AppMenu(app, vm, design, menu) { menu = false }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "$ " + "▍",
            color = green, fontFamily = mono, fontSize = 17.sp,
            modifier = Modifier.graphicsLayer { alpha = if ((time.value * 2).toInt() % 2 == 0) 1f else 0.15f },
        )
    }
}

// ------------------------------------------------------------------- Bento
@Composable
private fun BentoLayout(vm: LauncherViewModel, design: LauncherDesign, apps: List<InstalledApp>, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val font = LocalPlumeFont.current
    val accent = Color(design.accent)
    val battery = rememberBatteryLevel()
    val date = remember { Date() }
    Column(modifier.verticalScroll(rememberScrollState())) {
        if (WidgetType.CLOCK in design.widgets) {
            Box(Modifier.riseIn(0, design.layout)) { WidgetCard(design) { HomeWidget(WidgetType.CLOCK, vm, design) } }
        }
        Row(Modifier.fillMaxWidth().height(150.dp).riseIn(1, design.layout), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WidgetCard(design, Modifier.weight(1f).fillMaxSize()) {
                Column {
                    Text(SimpleDateFormat("EEEE", Locale.FRANCE).format(date).uppercase(), color = accent, fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(SimpleDateFormat("d", Locale.FRANCE).format(date), color = cs.onSurface, fontFamily = font, fontSize = 52.sp, fontWeight = FontWeight.Black)
                    Text(SimpleDateFormat("MMMM", Locale.FRANCE).format(date), color = cs.onSurfaceVariant, fontFamily = font, fontSize = 14.sp)
                }
            }
            WidgetCard(design, Modifier.weight(1f).fillMaxSize()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val ratio = (battery.coerceAtLeast(0) / 100f)
                    androidx.compose.foundation.Canvas(Modifier.size(96.dp)) {
                        drawArc(cs.onSurface.copy(alpha = 0.12f), -90f, 360f, false, style = Stroke(10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        drawArc(Brush.sweepGradient(design.palette.map { Color(it) } + Color(design.palette.first())), -90f, 360f * ratio, false,
                            style = Stroke(10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    }
                    Text(if (battery >= 0) "$battery%" else "—", color = cs.onSurface, fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
            }
        }
        Box(Modifier.riseIn(2, design.layout)) {
            WidgetCard(design) { Column { AppGrid(apps, vm, design, design.folders) } }
        }
        OtherWidgets(vm, design, setOf(WidgetType.CLOCK, WidgetType.BATTERY))
    }
}

// ------------------------------------------------------------------- Tuiles (Metro)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TilesLayout(vm: LauncherViewModel, design: LauncherDesign, apps: List<InstalledApp>, modifier: Modifier) {
    val time = LocalAnimTime.current
    val font = LocalPlumeFont.current
    // Découpe en rangées de 4 unités ; certaines tuiles sont doubles.
    val rows = mutableListOf<MutableList<Pair<InstalledApp, Int>>>()
    var current = mutableListOf<Pair<InstalledApp, Int>>()
    var used = 0
    apps.forEachIndexed { i, app ->
        val span = if (i % 5 == 0) 2 else 1
        if (used + span > 4) { rows += current; current = mutableListOf(); used = 0 }
        current += app to span
        used += span
    }
    if (current.isNotEmpty()) rows += current
    Column(modifier.verticalScroll(rememberScrollState())) {
        if (WidgetType.CLOCK in design.widgets) HomeWidget(WidgetType.CLOCK, vm, design)
        var index = 0
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (app, span) ->
                    val i = index++
                    var menu by remember { mutableStateOf(false) }
                    val base = app.entry.iconColor?.let { Color(it) } ?: Color(design.palette[i % design.palette.size])
                    Box(
                        Modifier.weight(span.toFloat()).aspectRatio(span.toFloat())
                            .riseIn(i, design.layout)
                            // « Tuile vivante » : de temps en temps, une tuile se retourne.
                            .graphicsLayer {
                                val cycle = (time.value / 2.5f).toInt()
                                val p = (time.value / 2.5f) - cycle
                                rotationX = if (cycle % apps.size.coerceAtLeast(1) == i && p < 0.4f) p / 0.4f * 360f else 0f
                                cameraDistance = 12f * density
                            }
                            .clip(RoundedCornerShape((design.cornerRadius / 3).dp))
                            .background(Brush.linearGradient(listOf(base.copy(alpha = 0.95f), base.copy(alpha = 0.7f))))
                            .combinedClickable(onClick = { vm.apps.launch(app) }, onLongClick = { menu = true })
                    ) {
                        Image(
                            app.icon, null,
                            Modifier.align(Alignment.Center).size(if (span == 2) 52.dp else 40.dp).clipIcon(design.iconShape),
                            colorFilter = if (design.monochrome) MonochromeFilter else null,
                        )
                        if (design.showLabels) {
                            Text(
                                design.labelOf(app), color = Color.White, fontFamily = font, fontSize = 11.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f)),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                            )
                        }
                        AppMenu(app, vm, design, menu) { menu = false }
                    }
                }
                val rest = 4 - row.sumOf { it.second }
                if (rest > 0) Spacer(Modifier.weight(rest.toFloat()))
            }
        }
        OtherWidgets(vm, design)
    }
}

// ------------------------------------------------------------------- Orbite
@Composable
private fun OrbitLayout(vm: LauncherViewModel, design: LauncherDesign, apps: List<InstalledApp>, modifier: Modifier) {
    val time = LocalAnimTime.current
    val colors = design.palette.map { Color(it) }
    val outer = apps.take(8)
    val inner = apps.drop(8).take(5)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val w = with(d) { maxWidth.toPx() }
        val h = with(d) { maxHeight.toPx() }
        val rOuter = minOf(w, h) * 0.43f
        val rInner = rOuter * 0.62f
        // Orbites en pointillés.
        Box(Modifier.fillMaxSize().drawBehind {
            val c = center
            drawCircle(Brush.sweepGradient(colors + colors.first(), c), rOuter, c,
                style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 14f), time.value * 20f)))
            if (inner.isNotEmpty()) drawCircle(colors.first().copy(alpha = 0.4f), rInner, c,
                style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f), -time.value * 20f)))
        })
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            AnalogClock(design, 0, (rInner * 1.15f / d.density).dp.coerceAtMost(170.dp))
        }
        val iconPx = with(d) { (50 * design.iconScale).dp.toPx() }
        listOf(outer to rOuter, inner to rInner).forEachIndexed { ring, (list, radius) ->
            list.forEachIndexed { i, app ->
                Box(
                    Modifier.offset {
                        val dir = if (ring == 0) 1f else -1f
                        val a = (i.toFloat() / list.size) * 2f * Math.PI.toFloat() + dir * time.value * 0.12f
                        IntOffset(
                            (w / 2 + cos(a) * radius - iconPx / 2 - 11 * d.density).toInt(),
                            (h / 2 + sin(a) * radius - iconPx / 2 - 4 * d.density).toInt(),
                        )
                    }
                ) {
                    AppIcon(app, vm, design, size = (50 * design.iconScale).toInt(), showLabel = false, index = i, animKey = design.layout)
                }
            }
        }
    }
}

/** Niveau de batterie (0..100, -1 si inconnu), mis à jour en direct. */
@Composable
fun rememberBatteryLevel(): Int {
    val ctx = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: Intent?) {
                i ?: return
                val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                level = if (l >= 0) l * 100 / s else -1
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            ctx, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    return level
}

package com.plume.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.engine.ColorUtils
import com.plume.launcher.engine.FreeCanvasOps
import com.plume.launcher.engine.WidgetMath
import androidx.compose.runtime.collectAsState
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val FREE_SWATCHES = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF9E9EA8, 0xFFFF5C5C, 0xFFFF9F43, 0xFFFFD93D, 0xFF6BCB77,
    0xFF2EC4B6, 0xFF4D96FF, 0xFF7B5CFF, 0xFFC77DFF, 0xFFFF5CAA, 0xFF39FF14, 0xFFD71921,
).map { it.toInt() }

/** L'accueil en création libre (et son éditeur quand [LauncherViewModel.editing] est vrai). */
@Composable
fun FreeHome(vm: LauncherViewModel, design: LauncherDesign, screen: IntSize, openStudio: () -> Unit) {
    if (screen.width == 0) return
    val editing = vm.editing
    val live = rememberLiveValues(vm)
    androidx.compose.runtime.CompositionLocalProvider(LocalLiveValues provides live) {
    Box(
        Modifier.fillMaxSize()
            .then(if (editing && vm.snapGrid) Modifier.drawWithContent {
                // Grille d'aimantation discrète.
                drawContent()
                val step = size.width * FreeCanvasOps.GRID
                var x = 0f
                while (x < size.width) { drawLine(Color.White.copy(alpha = 0.08f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height)); x += step * 2 }
                var y = 0f
                val stepY = size.height * FreeCanvasOps.GRID
                while (y < size.height) { drawLine(Color.White.copy(alpha = 0.08f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y)); y += stepY * 2 }
            } else Modifier)
    ) {
        vm.canvas.sorted.forEach { e -> androidx.compose.runtime.key(e.id) { FreeElementView(vm, design, e, screen, editing) } }
        if (editing) {
            GestureLayer(vm, screen)
            EditorChrome(vm, design, screen, openStudio)
        }
    }
    }
}

/** Valeurs en direct utilisables dans les textes libres : « {batterie} », « {temp} »… */
val LocalLiveValues = androidx.compose.runtime.staticCompositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
private fun rememberLiveValues(vm: LauncherViewModel): Map<String, String> {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val now = rememberTick(1000)
    val battery = rememberBatteryLevel()
    val notifs by com.plume.launcher.data.NotificationCounts.counts.collectAsState()
    val needsWeather = vm.canvas.elements.any { it.kind == ElementKind.TEXT && (it.text.contains("{temp") || it.text.contains("{meteo")) }
    var weather by remember { mutableStateOf<com.plume.launcher.data.Weather?>(null) }
    LaunchedEffect(needsWeather, now / 1_800_000) {
        if (needsWeather) weather = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.plume.launcher.data.WeatherRepository.fetch(ctx) }
    }
    val screenMin = remember(now / 60_000) { vm.usageRepo.todayScreenTimeMs() }
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val p = WidgetMath.progress(cal)
    val stat = remember(now / 600_000) { android.os.StatFs(android.os.Environment.getDataDirectory().path) }
    val map = HashMap<String, String>()
    map["heure"] = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(now))
    map["minute"] = "%02d".format(cal.get(Calendar.MINUTE))
    map["seconde"] = "%02d".format(cal.get(Calendar.SECOND))
    map["jour"] = SimpleDateFormat("EEEE", Locale.FRANCE).format(Date(now))
    map["date"] = SimpleDateFormat("d MMMM", Locale.FRANCE).format(Date(now))
    map["mois"] = SimpleDateFormat("MMMM", Locale.FRANCE).format(Date(now))
    map["annee"] = cal.get(Calendar.YEAR).toString()
    map["batterie"] = if (battery >= 0) "$battery %" else "—"
    map["charge"] = if (battery >= 0) "$battery" else "—"
    map["notifs"] = notifs.values.sum().toString()
    vm.installed.forEach { app -> notifs[app.entry.packageName]?.let { n -> map["notifs:" + app.entry.label.lowercase()] = n.toString() } }
    map["ecran"] = if (screenMin >= 0) com.plume.launcher.engine.DesignEngine.formatDuration(screenMin) else "—"
    map["stockage"] = "%.1f Go".format(Locale.FRANCE, stat.availableBytes / 1e9)
    map["jour%"] = "${(p.day * 100).toInt()} %"
    map["annee%"] = "${(p.year * 100).toInt()} %"
    val moon = WidgetMath.moonPhase(now)
    map["lune"] = moon.emoji
    map["citation"] = WidgetMath.quoteOfDay(cal.get(Calendar.DAY_OF_YEAR)).first
    map["prenom"] = vm.answers.name
    map["pas"] = vm.prefs.lastSteps().toString()
    weather?.let { w ->
        map["temp"] = "${w.temp}°"
        map["meteo"] = WidgetMath.weather(w.code, !w.isDay).let { "${it.first} ${it.second}" }
    }
    return map
}

/**
 * Calque fixe qui capte tous les gestes d'édition : comme il ne bouge pas, les
 * déplacements sont mesurés exactement (l'élément suit parfaitement le doigt).
 * Toucher un élément le sélectionne ; toucher le vide désélectionne.
 */
@Composable
private fun GestureLayer(vm: LauncherViewModel, screen: IntSize) {
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = screen.width.toFloat()
                val h = screen.height.toFloat()
                val id = FreeCanvasOps.hitTest(vm.canvas, down.position.x, down.position.y, w, h)
                vm.selected = id
                if (id == null) return@awaitEachGesture
                vm.snapshot()
                var moved = false
                do {
                    val ev = awaitPointerEvent()
                    val pan = ev.calculatePan()
                    val zoom = ev.calculateZoom()
                    val rot = ev.calculateRotation()
                    if (pan != androidx.compose.ui.geometry.Offset.Zero || zoom != 1f || rot != 0f) {
                        moved = true
                        vm.editCanvas(record = false, persist = false) { c ->
                            FreeCanvasOps.update(c, id) { FreeCanvasOps.transform(it, pan.x, pan.y, zoom, rot, w, h, screenSpace = true) }
                        }
                        ev.changes.forEach { it.consume() }
                    }
                } while (ev.changes.any { it.pressed })
                vm.editCanvas(record = false) { c ->
                    if (moved && vm.snapGrid) FreeCanvasOps.update(c, id) { FreeCanvasOps.snapElement(it) } else c
                }
            }
        }
    )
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
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier
            .offset { IntOffset((e.x * screen.width - wPx / 2).toInt(), (e.y * screen.height - hPx / 2).toInt()) }
            .size(wDp, hDp)
            .graphicsLayer {
                rotationZ = e.rotation
                if (e.kind != ElementKind.SHAPE && e.kind != ElementKind.CIRCLE) alpha = e.alpha
            }
            .then(
                Modifier
            )
            .then(if (selected) Modifier.drawWithContent {
                drawContent()
                drawRoundRect(
                    Color.White, cornerRadius = CornerRadius(12f),
                    style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
                listOf(
                    androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f),
                    androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height),
                ).forEach { drawCircle(Color.White, 9f, it); drawCircle(Color(design.accent), 6f, it) }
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
    val glow = if (e.glow) Shadow(color.copy(alpha = 0.9f), blurRadius = 28f) else Shadow(Color.Black.copy(alpha = 0.35f), blurRadius = 6f)
    val textStyle = TextStyle(
        brush = brush, fontFamily = font, fontWeight = if (e.bold) FontWeight.Bold else FontWeight.Normal,
        fontSize = (hDp.value * 0.62f).sp, shadow = glow, textAlign = TextAlign.Center,
    )
    when (e.kind) {
        ElementKind.APP -> {
            val app = vm.byPackage[e.packageName]
            if (app == null) {
                Text("?", color = Color.White)
                return
            }
            Column(
                Modifier.fillMaxSize().then(
                    if (!editing) Modifier.combinedClickable(onClick = { vm.apps.launch(app) }, onLongClick = onLongPress) else Modifier
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val iconSize = if (e.showLabel) minOf(wDp * 0.8f, hDp * 0.68f) else minOf(wDp, hDp) * 0.92f
                ShapedIcon(app, design, iconSize)
                if (e.showLabel) {
                    Text(
                        design.labelOf(app), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = textStyle.copy(fontSize = (hDp.value * 0.12f).coerceIn(8f, 30f).sp),
                    )
                }
            }
        }
        ElementKind.CLOCK -> {
            var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) { while (true) { delay(1000); tick = System.currentTimeMillis() } }
            val cal = Calendar.getInstance().apply { timeInMillis = tick }
            val txt = SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(tick))
            val clockDesign = design.copy(
                clock = e.clock, clockScale = hDp.value / 105f,
                palette = listOf(e.color, e.color2 ?: e.color, e.color), accent = e.color,
            )
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                StyledClock(clockDesign, txt, cal.get(Calendar.SECOND))
            }
        }
        ElementKind.DATE -> Text(
            SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(Date()).replaceFirstChar { it.uppercase() },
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

// ------------------------------------------------------------------------------------ Éditeur

@Composable
private fun EditorChrome(vm: LauncherViewModel, design: LauncherDesign, screen: IntSize, openStudio: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<ElementKind?>(null) }
    var more by remember { mutableStateOf(false) }
    val accent = Color(design.accent)
    val aspect = screen.height.toFloat() / screen.width
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.addImage(it) } }

    Box(Modifier.fillMaxSize()) {
        // Barre d'outils.
        Row(
            Modifier.statusBarsPadding().padding(8.dp).fillMaxWidth().clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolButton("✓ Fini", accent) { vm.editMode(false) }
            Spacer(Modifier.weight(1f))
            ToolButton("↶", if (vm.canUndo) Color.White else Color.White.copy(alpha = 0.3f)) { vm.undo() }
            ToolButton(if (vm.snapGrid) "▦" else "▢", Color.White) { vm.snapGrid = !vm.snapGrid }
            ToolButton("＋", accent) { adding = true; vm.selected = null }
            ToolButton("🎨", Color.White) { openStudio() }
            ToolButton("⋯", Color.White) { more = !more }
        }
        if (more) {
            Column(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 60.dp, end = 12.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.85f)).padding(6.dp)
            ) {
                TextButton(onClick = { more = false; vm.restartFromDesign(aspect) }) { Text("Repartir de mon accueil", color = Color.White) }
                TextButton(onClick = { more = false; vm.clearCanvas() }) { Text("Tout effacer (toile vierge)", color = Color.White) }
                TextButton(onClick = { more = false; vm.editMode(false); vm.customize { it.copy(layout = null) } }) {
                    Text("Quitter la création libre", color = Color(0xFFFF8A8A))
                }
            }
        }

        val sel = vm.canvas.find(vm.selected)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            when {
                picking == ElementKind.APP -> AppPicker(vm, design, { picking = null }) { pkg ->
                    picking = null
                    vm.addElement(FreeElement(FreeCanvasOps.newId(), ElementKind.APP, 0.5f, 0.5f, 0.2f, 0.25f, packageName = pkg))
                }
                picking == ElementKind.APPWIDGET -> AppWidgetPicker(vm, onAdded = { vm.addAppWidgetToCanvas(it) }, close = { picking = null })
                picking == ElementKind.WIDGET -> SheetBox {
                    SheetTitle("Quel widget ?") { picking = null }
                    WidgetType.entries.forEach { w ->
                        TextButton(onClick = {
                            picking = null
                            vm.addElement(FreeElement(FreeCanvasOps.newId(), ElementKind.WIDGET, 0.5f, 0.5f, 0.9f, 0.3f, widget = w))
                        }) { Text(w.label, color = Color.White) }
                    }
                }
                adding -> SheetBox {
                    SheetTitle("Ajouter") { adding = false }
                    val kinds = ElementKind.entries.toList() + null // null = emoji
                    kinds.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { k ->
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.1f))
                                        .clickable {
                                            adding = false
                                            when (k) {
                                                ElementKind.APP, ElementKind.WIDGET, ElementKind.APPWIDGET -> picking = k
                                                ElementKind.IMAGE -> imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                                null -> vm.addElement(FreeElement(FreeCanvasOps.newId(), ElementKind.TEXT, 0.5f, 0.5f, 0.3f, 0.3f, text = "✨"))
                                                else -> vm.addElement(newElement(k, design))
                                            }
                                        }
                                        .padding(vertical = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(k?.emoji ?: "😀", fontSize = 26.sp)
                                    Text(k?.label ?: "Emoji", color = Color.White, fontSize = 13.sp)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
                sel != null -> PropertySheet(vm, design, sel)
                else -> Text(
                    "Touche un élément pour le choisir · glisse pour le déplacer · pince à deux doigts pour l'agrandir et le tourner",
                    color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.6f)).padding(12.dp),
                )
            }
        }
    }
}

private fun newElement(k: ElementKind, design: LauncherDesign): FreeElement {
    val id = FreeCanvasOps.newId()
    return when (k) {
        ElementKind.CLOCK -> FreeElement(id, k, 0.5f, 0.3f, 0.8f, 0.24f, color = design.accent)
        ElementKind.DATE -> FreeElement(id, k, 0.5f, 0.4f, 0.7f, 0.08f)
        ElementKind.TEXT -> FreeElement(id, k, 0.5f, 0.5f, 0.7f, 0.12f, text = "Mon texte", bold = true)
        ElementKind.SHAPE -> FreeElement(id, k, 0.5f, 0.5f, 0.6f, 0.4f, color = design.accent, color2 = design.palette.getOrNull(1), alpha = 0.6f, corner = 0.15f)
        ElementKind.CIRCLE -> FreeElement(id, k, 0.5f, 0.5f, 0.4f, 0.4f, color = design.accent, alpha = 0.7f)
        else -> FreeElement(id, k, 0.5f, 0.5f, 0.3f, 0.3f)
    }
}

@Composable
private fun ToolButton(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

@Composable
private fun SheetBox(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(max = 420.dp)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color(0xF2141418))
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) { content() }
}

@Composable
private fun SheetTitle(title: String, close: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Text("✕", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickable(onClick = close).padding(8.dp))
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun AppPicker(vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit, pick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    SheetBox {
        SheetTitle("Quelle appli ?", close)
        OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Rechercher") }, modifier = Modifier.fillMaxWidth())
        vm.installed.filter { q.isBlank() || design.labelOf(it).contains(q, true) }.take(40).forEach { app ->
            Row(
                Modifier.fillMaxWidth().clickable { pick(app.entry.packageName) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(app.icon, null, Modifier.size(36.dp))
                Spacer(Modifier.width(12.dp))
                Text(design.labelOf(app), color = Color.White)
            }
        }
    }
}

@Composable
private fun PropertySheet(vm: LauncherViewModel, design: LauncherDesign, e: FreeElement) {
    fun edit(record: Boolean = false, change: (FreeElement) -> FreeElement) =
        vm.editCanvas(record = record, persist = record) { c -> FreeCanvasOps.update(c, e.id, change) }
    fun save() = vm.editCanvas(record = false) { it }
    SheetBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.kind.emoji + "  " + e.kind.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text("✕", color = Color.White, modifier = Modifier.clickable { vm.selected = null }.padding(8.dp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Action("⬆ Devant") { vm.editCanvas { FreeCanvasOps.bringToFront(it, e.id) } }
            Action("⬇ Derrière") { vm.editCanvas { FreeCanvasOps.sendToBack(it, e.id) } }
            Action("⧉ Dupliquer") { vm.duplicateSelected() }
            Action("⟲ Droit") { edit(true) { it.copy(rotation = 0f) } }
            Action("🗑 Supprimer", Color(0xFFFF8A8A)) { vm.deleteSelected() }
        }

        if (e.kind == ElementKind.TEXT) {
            Label("Texte (emojis bienvenus)")
            OutlinedTextField(e.text, { t -> edit { it.copy(text = t) } }, modifier = Modifier.fillMaxWidth())
            Label("Infos en direct : touche pour les insérer (ton propre widget !)")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WidgetMath.VARIABLES.forEach { v ->
                    Action("{$v}") { edit(true) { it.copy(text = (it.text + " {$v}").trim()) } }
                }
            }
        }
        if (e.kind != ElementKind.IMAGE && e.kind != ElementKind.WIDGET && e.kind != ElementKind.APPWIDGET) {
            Label("Couleur")
            Swatches(e.color) { c -> edit(true) { it.copy(color = c) } }
            Slider(ColorUtils.toHsv(e.color)[0], { h -> edit { it.copy(color = ColorUtils.fromHsv(h, 0.8f, 1f)) } }, valueRange = 0f..359f, onValueChangeFinished = ::save)
            Toggle("Dégradé", e.color2 != null) { on -> edit(true) { it.copy(color2 = if (on) design.palette.getOrElse(1) { 0xFFFF5CAA.toInt() } else null) } }
            if (e.color2 != null) Swatches(e.color2) { c -> edit(true) { it.copy(color2 = c) } }
        }
        Label("Opacité ${(e.alpha * 100).toInt()} %")
        Slider(e.alpha, { a -> edit { it.copy(alpha = a) } }, valueRange = 0.05f..1f, onValueChangeFinished = ::save)
        Label("Taille")
        Slider(e.w, { w -> edit { it.copy(w = w, h = it.h * (w / it.w)) } }, valueRange = 0.04f..1.5f, onValueChangeFinished = ::save)
        Label("Rotation ${e.rotation.toInt()}°")
        Slider(e.rotation, { r -> edit { it.copy(rotation = r) } }, valueRange = -180f..180f, onValueChangeFinished = ::save)
        if (e.kind == ElementKind.SHAPE || e.kind == ElementKind.IMAGE || e.kind == ElementKind.TEXT || e.kind == ElementKind.DATE) {
            Label("Largeur / hauteur")
            Slider(e.h / e.w, { r -> edit { it.copy(h = it.w * r) } }, valueRange = 0.05f..3f, onValueChangeFinished = ::save)
        }
        if (e.kind == ElementKind.SHAPE || e.kind == ElementKind.IMAGE || e.kind == ElementKind.APPWIDGET) {
            Label("Arrondi")
            Slider(e.corner, { c -> edit { it.copy(corner = c) } }, valueRange = 0f..0.5f, onValueChangeFinished = ::save)
        }
        if (e.kind == ElementKind.SHAPE || e.kind == ElementKind.CIRCLE) {
            Toggle("Effet verre", e.glass) { on -> edit(true) { it.copy(glass = on) } }
        }
        if (e.kind in setOf(ElementKind.TEXT, ElementKind.DATE, ElementKind.APP)) {
            Label("Police")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FontStyle.entries.forEach { f -> FilterChip(e.font == f, { edit(true) { it.copy(font = f) } }, { Text(f.label) }) }
            }
            Toggle("Gras", e.bold) { on -> edit(true) { it.copy(bold = on) } }
            Toggle("Lueur néon", e.glow) { on -> edit(true) { it.copy(glow = on) } }
        }
        if (e.kind == ElementKind.CLOCK) {
            Label("Style d'horloge")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClockStyle.entries.forEach { s -> FilterChip(e.clock == s, { edit(true) { it.copy(clock = s) } }, { Text(s.label) }) }
            }
        }
        if (e.kind == ElementKind.APP) Toggle("Afficher le nom", e.showLabel) { on -> edit(true) { it.copy(showLabel = on) } }
    }
}

@Composable
private fun Action(label: String, color: Color = Color.White, onClick: () -> Unit) {
    Text(
        label, color = color, fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun Label(t: String) = Text(t, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, modifier = Modifier.weight(1f))
        Switch(value, onChange)
    }
}

@Composable
private fun Swatches(current: Int, pick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FREE_SWATCHES.forEach { c ->
            val sel = c == current
            Box(
                Modifier.size(if (sel) 34.dp else 28.dp).clip(CircleShape).background(Color(c))
                    .border(if (sel) 3.dp else 1.dp, Color.White.copy(alpha = if (sel) 1f else 0.3f), CircleShape)
                    .clickable { pick(c) }
            )
        }
    }
}

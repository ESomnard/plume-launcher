package com.plume.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import com.plume.launcher.ui.fx.LocalAnimTime
import com.plume.launcher.ui.fx.OnResume
import com.plume.launcher.ui.fx.rememberTick
import com.plume.launcher.ui.fx.riseIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Contenu central de l'accueil selon le style de launcher choisi. */
@Composable
fun LayoutContent(layout: HomeLayout, vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) {
    when (layout) {
        HomeLayout.LIST -> ListLayout(vm, design, entries, modifier)
        HomeLayout.TEXT -> TextLayout(vm, design, entries, modifier)
        HomeLayout.TERMINAL -> TerminalLayout(vm, design, entries, modifier)
        HomeLayout.BENTO -> BentoLayout(vm, design, entries, modifier)
        HomeLayout.TILES -> TilesLayout(vm, design, entries, modifier)
        HomeLayout.ORBIT -> OrbitLayout(vm, design, entries, modifier)
        // La création libre est rendue à part, en plein écran.
        HomeLayout.GLASS, HomeLayout.DOTS, HomeLayout.FREE -> GlassLayout(vm, design, entries, modifier)
    }
}

// ------------------------------------------------------------------- Briques communes

/**
 * Zone défilante de l'accueil, au moins aussi haute que l'écran : un Spacer avec
 * weight(1f) y pousse la suite vers le bas. [fromBottom] = on part du bas (les apps
 * sont sous le pouce) et on remonte.
 */
@Composable
fun HomeScroll(vm: LauncherViewModel, modifier: Modifier, fromBottom: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val drag = LocalHomeDrag.current
    val list = remember(scroll, fromBottom) { HomeList(scroll, fromBottom) }
    // Bouton Accueil : on revient à la position de départ.
    LaunchedEffect(vm.homePresses) { if (vm.homePresses > 0) scroll.animateScrollTo(0) }
    DisposableEffect(drag, list) {
        drag?.homeList = list
        onDispose { if (drag?.homeList === list) drag.homeList = null }
    }
    BoxWithConstraints(modifier.onGloballyPositioned { list.place = it }.backAfterTyping(vm, scroll).fadingEdges(scroll, fromBottom)) {
        Column(Modifier.verticalScroll(scroll, reverseScrolling = fromBottom).heightIn(min = maxHeight), content = content)
    }
}

/**
 * Horloge, widgets et apps. En mode une main, l'horloge ne bouge pas et on part du bas : les apps sont sous
 * le pouce même avec beaucoup de widgets. Sinon tout défile ensemble.
 */
@Composable
private fun HomeFrame(
    vm: LauncherViewModel, design: LauncherDesign, modifier: Modifier, appsFirst: Boolean,
    clock: @Composable () -> Unit, widgets: @Composable () -> Unit, apps: @Composable () -> Unit,
) {
    if (design.oneHanded) Column(modifier) {
        clock()
        HomeScroll(vm, Modifier.weight(1f), fromBottom = true) { widgets(); Spacer(Modifier.weight(1f)); apps() }
    } else HomeScroll(vm, modifier) {
        clock()
        if (!appsFirst) widgets()
        apps()
        if (appsFirst) widgets()
    }
}

/** Estompe le haut ou le bas quand il reste du contenu à faire défiler de ce côté. */
private fun Modifier.fadingEdges(scroll: ScrollState, reversed: Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = if (scroll.maxValue in 1 until Int.MAX_VALUE) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        val edge = 28.dp.toPx()
        val above = if (reversed) scroll.canScrollForward else scroll.canScrollBackward
        val below = if (reversed) scroll.canScrollBackward else scroll.canScrollForward
        if (above) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, edge), size = Size(size.width, edge), blendMode = BlendMode.DstIn)
        if (below) drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - edge, size.height),
            Offset(0f, size.height - edge), Size(size.width, edge), blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun Clock(vm: LauncherViewModel, design: LauncherDesign) {
    if (WidgetType.CLOCK in design.widgets) HomeWidget(WidgetType.CLOCK, vm, design)
}

@Composable
private fun OtherWidgets(vm: LauncherViewModel, design: LauncherDesign, except: Set<WidgetType> = setOf(WidgetType.CLOCK)) {
    design.widgets.filter { it !in except }.forEachIndexed { i, w ->
        Box(Modifier.riseIn(i + 1, design.layout)) { HomeWidget(w, vm, design) }
    }
    AppWidgetsBlock(vm)
}

/** Toucher, appui long (menu, puis déplacement) d'une app ou d'un dossier, quel que soit son dessin. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryTouch(
    e: HomeEntry, vm: LauncherViewModel, design: LauncherDesign, modifier: Modifier = Modifier,
    onMenu: (Boolean) -> Unit = {}, content: @Composable BoxScope.() -> Unit,
) {
    val drag = LocalHomeDrag.current
    val ui = LocalHomeUi.current
    val spot = rememberLaunchSpot()
    var menu by remember { mutableStateOf(false) }
    fun show(on: Boolean) { if (menu != on) { menu = on; onMenu(on) } }
    Box(
        modifier
            .launchSpot(spot)
            .combinedClickable(
                onLongClickLabel = "Options",
                onClick = {
                    when (e) {
                        is HomeEntry.App -> vm.launch(e.app, spot.origin())
                        is HomeEntry.Folder -> ui?.folder = e.folder.id
                    }
                },
                onLongClick = { show(true); drag?.arm(e.key) },
            )
            // Équivalent du glisser-déposer pour TalkBack.
            .semantics { customActions = moveActions(e.key, vm) },
    ) {
        content()
        when (e) {
            is HomeEntry.App -> AppMenu(e.app, vm, design, menu) { show(false) }
            is HomeEntry.Folder -> FolderMenu(e.folder, vm, menu) { show(false) }
        }
    }
}

private fun LauncherDesign.nameOf(e: HomeEntry): String = when (e) {
    is HomeEntry.App -> labelOf(e.app)
    is HomeEntry.Folder -> e.folder.name
}

/** Ombre qui garde le texte lisible sur un fond chargé. */
@Composable
private fun readable(design: LauncherDesign): TextStyle {
    val blur = with(LocalDensity.current) { 5.dp.toPx() }
    return TextStyle(shadow = Shadow(Color.Black.copy(alpha = if (isDark(design)) 0.75f else 0f), blurRadius = blur))
}

// ------------------------------------------------------------------- Verre & néon / Dot matrix
@Composable
private fun GlassLayout(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) = HomeFrame(
    vm, design, modifier, appsFirst = false,
    clock = { Box(Modifier.riseIn(0, design.layout)) { Clock(vm, design) } },
    widgets = { OtherWidgets(vm, design) },
    apps = { Spacer(Modifier.height(8.dp)); HomeGrid(entries, vm, design) },
)

// ------------------------------------------------------------------- Liste épurée (Niagara)
@Composable
private fun ListLayout(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) {
    val icon = (40 * design.iconScale).dp
    val rows = @Composable { gap: Dp -> entries.forEachIndexed { i, e -> key(e.key) { ListRow(e, i, vm, design, icon, gap) } } }
    if (design.oneHanded) Column(modifier) {
        // L'horloge reste en haut ; les apps se posent en bas, sous le pouce.
        Clock(vm, design)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.weight(1f)) {
            // Il manque un peu de place ? On serre les lignes plutôt que d'obliger à faire défiler.
            val gap = ((maxHeight / entries.size.coerceAtLeast(1) - icon) / 2).coerceIn(4.dp, 9.dp)
            HomeScroll(vm, Modifier.fillMaxSize(), fromBottom = true) {
                OtherWidgets(vm, design)
                Spacer(Modifier.weight(1f))
                rows(gap)
            }
        }
    } else HomeScroll(vm, modifier) {
        Clock(vm, design)
        Spacer(Modifier.height(16.dp))
        rows(9.dp)
        Spacer(Modifier.height(12.dp))
        OtherWidgets(vm, design)
    }
}

@Composable
private fun ListRow(e: HomeEntry, index: Int, vm: LauncherViewModel, design: LauncherDesign, size: Dp, gap: Dp) {
    EntryTouch(e, vm, design, Modifier.homeSlot(e.key).riseIn(index, design.layout).fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
        Row(Modifier.padding(vertical = gap, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            when (e) {
                is HomeEntry.App -> ShapedIcon(e.app, design, size)
                is HomeEntry.Folder -> FolderBadge(e, design, size)
            }
            Spacer(Modifier.width(16.dp))
            Text(
                design.nameOf(e), color = MaterialTheme.colorScheme.onSurface, fontFamily = LocalPlumeFont.current,
                fontSize = (24 * design.iconScale).sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = readable(design),
            )
        }
    }
}

// ------------------------------------------------------------------- Texte pur (Olauncher)
@Composable
private fun TextLayout(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) {
    val rows = @Composable {
        entries.forEachIndexed { i, e ->
            key(e.key) {
                EntryTouch(e, vm, design, Modifier.homeSlot(e.key).riseIn(i, design.layout).fillMaxWidth()) {
                    Text(
                        design.nameOf(e) + if (e is HomeEntry.Folder) " ›" else "",
                        color = MaterialTheme.colorScheme.onSurface, fontFamily = LocalPlumeFont.current,
                        fontSize = (28 * design.iconScale).sp, fontWeight = FontWeight.Light,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = readable(design),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                }
            }
        }
    }
    val screenTime = @Composable {
        if (WidgetType.SCREEN_TIME in design.widgets) Text(
            screenTimeLine(vm) ?: "Voir mon temps d'écran ›", fontFamily = LocalPlumeFont.current, fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), style = readable(design), modifier = Modifier.askUsage(vm).padding(vertical = 10.dp),
        )
    }
    if (design.oneHanded) Column(modifier.padding(horizontal = 8.dp)) {
        Clock(vm, design)
        screenTime()
        HomeScroll(vm, Modifier.weight(1f), fromBottom = true) { Spacer(Modifier.weight(1f)); rows() }
    } else HomeScroll(vm, modifier.padding(horizontal = 8.dp)) {
        Clock(vm, design)
        screenTime()
        Spacer(Modifier.height(48.dp))
        rows()
    }
}

/** « 2 h 14 d'écran aujourd'hui », ou null tant que l'accès n'est pas autorisé. */
@Composable
private fun screenTimeLine(vm: LauncherViewModel): String? {
    val today = rememberToday(vm)
    return if (!vm.hasUsagePermission) null else today?.let { DesignEngine.formatDuration(it.values.sum()) + " d'écran aujourd'hui" } ?: "…"
}

/** Un toucher ouvre l'autorisation d'accès aux statistiques, tant qu'elle manque. */
private fun Modifier.askUsage(vm: LauncherViewModel) =
    if (vm.hasUsagePermission) this else clickable(role = Role.Button) { vm.apps.safeStart(vm.usageRepo.permissionIntent()) }

// ------------------------------------------------------------------- Terminal
@Composable
private fun TerminalLayout(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) {
    val green = Color(design.accent)
    val time = LocalAnimTime.current
    val battery = rememberBattery().level
    val mono = FontFamily.Monospace
    fun stamp() = SimpleDateFormat("EEE d MMM HH:mm", Locale.FRANCE).format(Date())
    var login by remember { mutableStateOf(stamp()) }
    OnResume { login = stamp() }
    @Composable
    fun Line(text: String, alpha: Float = 1f, size: Int = 15) =
        Text(text, color = green.copy(alpha = alpha), fontFamily = mono, fontSize = size.sp, style = TextStyle(shadow = Shadow(green.copy(alpha = 0.6f), blurRadius = 10f)))
    // Comme un vrai terminal : on part de la dernière ligne, en bas.
    HomeScroll(vm, modifier, fromBottom = design.oneHanded) {
        Column(
            // En mode une main, le terminal occupe toute la hauteur et ses commandes finissent en bas.
            Modifier.then(if (design.oneHanded) Modifier.weight(1f) else Modifier).fillMaxWidth().padding(vertical = 8.dp)
                .clip(RoundedCornerShape(design.cornerRadius.dp)).background(Color.Black.copy(alpha = 0.72f)).padding(16.dp),
        ) {
            Line("Last login: $login on ttys001", 0.55f, 12)
            Spacer(Modifier.height(10.dp))
            Clock(vm, design)
            Spacer(Modifier.height(10.dp))
            if (battery >= 0) {
                val bars = battery / 10
                Line("$ battery")
                Line("  $battery% [" + "#".repeat(bars) + "-".repeat(10 - bars) + "]", 0.85f)
                Spacer(Modifier.height(10.dp))
            }
            if (WidgetType.SCREEN_TIME in design.widgets) {
                Line("$ uptime")
                Box(Modifier.askUsage(vm)) { Line("  " + (screenTimeLine(vm) ?: "accès refusé : touche pour autoriser"), 0.85f) }
                Spacer(Modifier.height(10.dp))
            }
            if (design.oneHanded) Spacer(Modifier.weight(1f))
            Line("$ ls ~/apps")
            entries.forEachIndexed { i, e ->
                key(e.key) {
                    EntryTouch(e, vm, design, Modifier.homeSlot(e.key).riseIn(i, design.layout).fillMaxWidth()) {
                        Text(
                            "  [%02d] ".format(i + 1) + design.nameOf(e).lowercase().replace(' ', '_') + "/" +
                                if (e is HomeEntry.Folder) "*  (${e.apps.size})" else "",
                            color = green, fontFamily = mono, fontSize = (17 * design.iconScale).sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "$ ▍", color = green, fontFamily = mono, fontSize = 17.sp,
                modifier = Modifier.graphicsLayer { alpha = if ((time.value * 2).toInt() % 2 == 0) 1f else 0.15f },
            )
        }
    }
}

// ------------------------------------------------------------------- Bento
@Composable
private fun BentoLayout(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val font = LocalPlumeFont.current
    val battery = rememberBattery().level
    val date = Date(rememberTick(60_000))
    fun part(pattern: String) = SimpleDateFormat(pattern, Locale.FRANCE).format(date)
    val apps = @Composable {
        Box(Modifier.riseIn(2, design.layout)) { WidgetCard(design) { HomeGrid(entries, vm, design) } }
    }
    val clock = @Composable {
        if (WidgetType.CLOCK in design.widgets) {
            Box(Modifier.riseIn(0, design.layout)) { WidgetCard(design) { HomeWidget(WidgetType.CLOCK, vm, design) } }
        }
    }
    val dateAndBattery = @Composable {
        Row(Modifier.fillMaxWidth().height(150.dp).riseIn(1, design.layout), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WidgetCard(design, Modifier.weight(1f).fillMaxSize()) {
                Column {
                    Text(part("EEEE").uppercase(), color = Color(design.accent), fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(part("d"), color = cs.onSurface, fontFamily = font, fontSize = 52.sp, fontWeight = FontWeight.Black)
                    Text(part("MMMM"), color = cs.onSurfaceVariant, fontFamily = font, fontSize = 14.sp)
                }
            }
            WidgetCard(design, Modifier.weight(1f).fillMaxSize()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val colors = design.palette.map { Color(it) }
                    Canvas(Modifier.size(96.dp)) {
                        val ring = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(cs.onSurface.copy(alpha = 0.12f), -90f, 360f, false, style = ring)
                        drawArc(Brush.sweepGradient(colors + colors.first()), -90f, 360f * battery.coerceAtLeast(0) / 100f, false, style = ring)
                    }
                    Text(if (battery >= 0) "$battery%" else "—", color = cs.onSurface, fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
            }
        }
    }
    HomeFrame(
        vm, design, modifier, appsFirst = true, apps = apps,
        clock = { clock(); if (!design.oneHanded) dateAndBattery() },
        widgets = { if (design.oneHanded) dateAndBattery(); OtherWidgets(vm, design, setOf(WidgetType.CLOCK, WidgetType.BATTERY)) },
    )
}

// ------------------------------------------------------------------- Tuiles (Metro)
@Composable
private fun TilesLayout(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) {
    HomeFrame(vm, design, modifier, appsFirst = true, clock = { Clock(vm, design) }, widgets = { OtherWidgets(vm, design) }) {
        // Une tuile sur cinq est double.
        FlowGrid(4, Modifier.padding(vertical = 3.dp), gap = 6.dp, spans = entries.indices.map { if (it % 5 == 0) 2 else 1 }, square = true) {
            entries.forEachIndexed { i, e -> key(e.key) { Tile(e, i, entries.size, vm, design) } }
        }
    }
}

@Composable
private fun Tile(e: HomeEntry, index: Int, count: Int, vm: LauncherViewModel, design: LauncherDesign) {
    val time = LocalAnimTime.current
    val icon = if (index % 5 == 0) 52.dp else 40.dp
    val base = design.backdropOf((e as? HomeEntry.App)?.app?.entry?.iconColor ?: design.palette[index % design.palette.size])
    EntryTouch(
        e, vm, design,
        Modifier.homeSlot(e.key).riseIn(index, design.layout)
            // « Tuile vivante » : de temps en temps, une tuile se retourne.
            .graphicsLayer {
                val cycle = (time.value / 2.5f).toInt()
                val p = time.value / 2.5f - cycle
                // Passé la tranche, elle repart de l'autre côté : son texte n'est jamais vu à l'envers.
                val angle = if (cycle % count.coerceAtLeast(1) == index && p < 0.4f) p / 0.4f * 180f else 0f
                rotationX = if (angle > 90f) angle - 180f else angle
                cameraDistance = 12f * density
            }
            .clip(RoundedCornerShape((design.cornerRadius / 3).dp))
            .background(Brush.linearGradient(listOf(base.copy(alpha = 0.95f), base.copy(alpha = 0.7f)))),
    ) {
        when (e) {
            is HomeEntry.App -> Image(
                e.app.icon, if (design.showLabels) null else design.labelOf(e.app),
                Modifier.align(Alignment.Center).size(icon).clipIcon(design.iconShape),
                colorFilter = rememberIconFilter(design),
            )
            is HomeEntry.Folder -> Box(Modifier.align(Alignment.Center)) { FolderBadge(e, design, icon) }
        }
        if (design.showLabels) Text(
            design.nameOf(e), color = Color.White, fontFamily = LocalPlumeFont.current, fontSize = 11.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f)),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
        )
    }
}

// ------------------------------------------------------------------- Orbite
@Composable
private fun OrbitLayout(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, modifier: Modifier) {
    val time = LocalAnimTime.current
    val colors = design.palette.map { Color(it) }
    // Deux anneaux ; ils se serrent un peu quand il y a beaucoup d'apps.
    val crowded = entries.size > 20
    val firstRing = if (crowded) 16 else if (entries.size > 13) 12 else 8
    val outer = entries.take(firstRing)
    val inner = entries.drop(firstRing).take(if (crowded) 10 else 8)
    val hidden = entries.size - outer.size - inner.size
    // Un menu ouvert arrête les orbites, sinon il glisserait sous le doigt.
    var heldAt by remember { mutableFloatStateOf(-1f) }
    var skipped by remember { mutableFloatStateOf(0f) }
    fun hold(on: Boolean) { if (on) heldAt = time.value else { skipped += time.value - heldAt; heldAt = -1f } }
    fun turn() = (if (heldAt >= 0f) heldAt else time.value) - skipped
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val rOuter = with(density) { minOf(maxWidth, maxHeight).toPx() } * 0.43f
        val rInner = rOuter * 0.62f
        // Orbites en pointillés.
        Box(Modifier.fillMaxSize().drawBehind {
            drawCircle(Brush.sweepGradient(colors + colors.first(), center), rOuter, center,
                style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 14f), turn() * 20f)))
            if (inner.isNotEmpty()) drawCircle(colors.first().copy(alpha = 0.4f), rInner, center,
                style = Stroke(1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f), -turn() * 20f)))
        })
        AnalogClock(design, with(density) { (rInner * 1.15f).toDp() }.coerceAtMost(170.dp), Modifier.align(Alignment.Center))
        // Plus de place sur les anneaux : on le dit, au lieu de faire disparaître des apps.
        if (hidden > 0) Text(
            "+ $hidden autres dans « Toutes les apps »", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            style = readable(design), fontFamily = LocalPlumeFont.current, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        )
        val size = (50 * design.iconScale * if (crowded) 0.8f else 1f).toInt()
        listOf(outer to rOuter, inner to rInner).forEachIndexed { ring, (list, radius) ->
            list.forEachIndexed { i, e ->
                key(e.key) {
                    Box(
                        Modifier.align(Alignment.Center).graphicsLayer {
                            val a = i.toFloat() / list.size * 2f * PI.toFloat() + (if (ring == 0) 1f else -1f) * turn() * 0.12f
                            translationX = cos(a) * radius
                            translationY = sin(a) * radius
                        },
                    ) {
                        when (e) {
                            is HomeEntry.App -> AppIcon(e.app, vm, design, size, showLabel = false, index = i, animKey = design.layout, onHome = true, onMenu = ::hold)
                            is HomeEntry.Folder -> FolderIcon(e, vm, design, size, showLabel = false, onMenu = ::hold)
                        }
                    }
                }
            }
        }
    }
}

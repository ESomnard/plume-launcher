package com.plume.launcher.ui

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.data.SystemActions
import com.plume.launcher.engine.DockChoice
import com.plume.launcher.engine.FolderOps
import com.plume.launcher.engine.HomeArrange
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.Gesture
import com.plume.launcher.model.GestureAction
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.WidgetType
import com.plume.launcher.ui.fx.LiveWallpaper
import com.plume.launcher.ui.fx.LocalAnimTime
import com.plume.launcher.ui.fx.LocalEntrances
import com.plume.launcher.ui.fx.Motion
import com.plume.launcher.ui.fx.StillTime
import com.plume.launcher.ui.fx.TouchState
import com.plume.launcher.ui.fx.floaty
import com.plume.launcher.ui.fx.glowBorder
import com.plume.launcher.ui.fx.rememberMotion
import com.plume.launcher.ui.fx.riseIn
import com.plume.launcher.ui.fx.touchFx
import com.plume.launcher.ui.fx.wakes
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Distance (dp) à glisser pour déclencher un geste qui n'est pas le tiroir. */
private const val SWIPE_DP = 48

@Composable
fun HomeScreen(vm: LauncherViewModel, design: LauncherDesign) {
    val scope = rememberCoroutineScope()
    val ui = remember { HomeUi(scope) }
    val drag = remember { HomeDrag() }
    val free = design.layout == HomeLayout.FREE
    // Accueil caché (tiroir, panneau ou pause) : inutile d'animer ce qu'on ne voit pas.
    val hidden = ui.panel?.hidesHome == true || (ui.drawer.open && !ui.drawer.between) || vm.pausing != null
    val motion = rememberMotion(enabled = design.effects != EffectLevel.OFF && !hidden, sleeps = design.sleeps)
    val touch = remember { TouchState() }
    val fxColors = design.palette.map { Color(it) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var askAccessibility by remember { mutableStateOf(false) }
    val runGesture = rememberGestures(vm, design, ui) { askAccessibility = true }
    vm.ink = inkOn(design)
    val dark = isDark(design)
    LaunchedEffect(dark) { vm.onBackground(dark) }
    ui.customize = { tab -> if (free) vm.editMode(true) else { ui.studioTab = tab; ui.panel = Panel.STUDIO } }

    SetUpDrag(vm, design, ui, drag)

    // Bouton Accueil : tout se referme, sauf le panneau d'où l'on est parti vers une page ouverte par Plume.
    LaunchedEffect(vm.homePresses) { if (vm.homePresses > 0 && !vm.backFromPage) ui.closeAll() }
    // Une app s'ouvre ou l'écran s'éteint : au retour, on retrouve l'accueil et non le tiroir.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { ui.drawer.closeNow(); ui.folder = null; vm.pausing = null }
    // Un launcher ne doit jamais « quitter » sur Retour.
    BackHandler {
        when {
            vm.pausing != null -> vm.pausing = null
            ui.panel != null -> ui.panel = null
            ui.folder != null -> ui.folder = null
            ui.drawer.visible -> ui.drawer.close()
            ui.editor.sheet != null -> ui.editor.sheet = null
            vm.editing && vm.selected != null -> vm.selected = null
            vm.editing -> vm.editMode(false)
        }
    }

    val fontFamily = design.font.family()
    CompositionLocalProvider(
        LocalAnimTime provides motion.time,
        LocalEntrances provides (design.effects != EffectLevel.OFF),
        LocalPlumeFont provides fontFamily,
        LocalTextStyle provides TextStyle(fontFamily = fontFamily),
        LocalHomeUi provides ui,
        LocalHomeDrag provides if (free) null else drag,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged {
                    rootSize = it
                    ui.drawer.height = it.height.toFloat()
                    vm.screenAspect = it.height.toFloat() / it.width.coerceAtLeast(1)
                }
                .trackHomeDrag(drag)
                .then(if (design.effects == EffectLevel.MAX) Modifier.touchFx(motion, touch, fxColors) else Modifier.wakes(motion))
                .homeGestures(vm, ui, free, runGesture),
        ) {
            Stage(ui, design, small = ui.panel?.hidesHome == false || (free && vm.editing)) {
                Backdrop(vm, design, motion, touch, ui.drawer)
                Box(
                    Modifier
                        .fillMaxSize()
                        // L'accueil recule et s'efface pendant que le tiroir monte.
                        .graphicsLayer {
                            val p = ui.drawer.progress
                            alpha = (1f - p * 1.6f).coerceIn(0f, 1f)
                            val s = 1f - 0.06f * p
                            scaleX = s; scaleY = s
                        }
                        // Caché par le tiroir ou réduit derrière un panneau : TalkBack ne doit pas le lire.
                        .then(if (ui.drawer.open || ui.panel != null) Modifier.clearAndSetSemantics { } else Modifier),
                ) {
                    if (free) FreeScreen(vm, design, rootSize, ui) else ClassicHome(vm, design, rootSize, ui, drag, motion)
                }
            }
            DrawerLayer(vm, design, ui)
            FolderLayer(vm, design, ui)
            if (free && vm.editing && ui.panel == null) FreeEditor(vm, design, ui, rootSize)
            Panels(vm, design, ui)
            DragGhost(vm, design, drag)
            PauseLayer(vm, design)
            ui.dressing?.let { IconDialog(it, vm, design) { ui.dressing = null } }
            if (askAccessibility) AccessibilityDialog(vm) { askAccessibility = false }
        }
    }
}

/**
 * L'accueil et son fond. Quand un panneau s'ouvre en bas (Studio, fonds, Designer IA) ou pendant
 * la création libre, l'ensemble rétrécit dans la place restante : on voit l'écran entier changer en direct.
 */
@Composable
private fun Stage(ui: HomeUi, design: LauncherDesign, small: Boolean, content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density) + with(density) { 10.dp.toPx() }
    val shrink by rememberUpdatedState(small)
    LaunchedEffect(top) {
        snapshotFlow {
            val height = ui.drawer.height
            val room = (if (ui.previewHeight > 0) ui.previewHeight.toFloat() else height * PREVIEW_SHARE) - top * 1.25f
            if (shrink) (room / height).coerceIn(0.1f, 1f) else 1f
        }.collectLatest { ui.stage.animateTo(it, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, 0.0005f)) }
    }
    val behind = MaterialTheme.colorScheme.background
    val system = design.wallpaper == WallpaperStyle.SYSTEM
    // 0 = plein écran ; 1 dès qu'il est nettement plus petit : cadre arrondi, sous la barre d'état.
    fun framed() = ((1f - ui.stage.value) * 6f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxSize().drawBehind { framed().let { if (it > 0f) drawRect(behind, alpha = it * if (system) 0.7f else 1f) } }) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    val f = framed()
                    if (f == 0f) return@graphicsLayer
                    val s = ui.stage.value
                    scaleX = s; scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    translationY = top * f
                    shape = RoundedCornerShape((20 * f / s).dp)
                    clip = true
                }
                .drawWithContent {
                    drawContent()
                    val f = framed()
                    if (f == 0f) return@drawWithContent
                    val s = ui.stage.value
                    drawRoundRect(Color.White.copy(alpha = 0.22f * f), cornerRadius = CornerRadius((20 * f / s).dp.toPx()), style = Stroke(3.dp.toPx() / s))
                }
                .then(if (system) Modifier.background(systemScrim(design)) else Modifier),
            content = content,
        )
    }
}

/** Voile de lisibilité posé sur le fond d'écran du téléphone. */
@Composable
private fun systemScrim(design: LauncherDesign): Brush {
    val shade = if (isDark(design)) Color.Black else Color.White
    if (design.veiled) return Brush.verticalGradient(listOf(shade.copy(alpha = 0.6f), shade.copy(alpha = 0.5f), shade.copy(alpha = 0.6f)))
    val top = shade.copy(alpha = 0.35f)
    val bottom = if (design.colorfulBackground) Color(design.accent).copy(alpha = 0.45f) else top
    return Brush.verticalGradient(listOf(top, Color.Transparent, bottom))
}

/** Fond animé avec parallaxe : légèrement agrandi, il se décale selon l'inclinaison et se floute derrière le tiroir. */
@Composable
private fun Backdrop(vm: LauncherViewModel, design: LauncherDesign, motion: Motion, touch: TouchState, drawer: DrawerState) {
    val density = LocalDensity.current.density
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && design.effects != EffectLevel.OFF
    Crossfade(
        design.wallpaper,
        Modifier.graphicsLayer {
            val radius = if (canBlur) (drawer.progress * 12f).toInt() * 2f * density else 0f
            renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
        },
        animationSpec = tween(900), label = "wallpaper",
    ) { w ->
        LiveWallpaper(
            w,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.08f; scaleY = 1.08f
                translationX = -motion.tilt.value.x * 28f * density
                translationY = -motion.tilt.value.y * 28f * density
            },
            motion.time, motion.tilt, touch, density,
            photo = vm.photo, analysis = design.photo,
        )
    }
}

// ------------------------------------------------------------------------------- Accueil

@Composable
private fun ClassicHome(vm: LauncherViewModel, design: LauncherDesign, screen: IntSize, ui: HomeUi, drag: HomeDrag, motion: Motion) {
    // Pendant un glisser-déposer, on affiche déjà le résultat.
    val shown = drag.preview ?: vm.arrangement()
    val map = vm.byPackage
    val entries = remember(shown, design.folders, map) { homeEntries(shown.home, design, map) }
    Column(Modifier.fillMaxSize().homeInsets(vm, ui, WindowInsets.screenEdges).padding(horizontal = 16.dp)) {
        Box(Modifier.weight(1f).onGloballyPositioned { drag.home = it }) {
            if (design.iconSpots.isNotEmpty()) PhotoPages(vm, design, entries, screen)
            else Crossfade(design.layout, animationSpec = tween(500), label = "layout") { LayoutContent(it, vm, design, entries, Modifier.fillMaxSize()) }
        }
        DefaultHomeBanner(vm)
        if (drag.dragging != null) RemoveZone(vm, drag) else BottomRow(design, ui, motion)
        if (design.dock != DockStyle.NONE) Dock(shown.dock.mapNotNull { map[it] }, vm, design, drag, motion)
    }
}

/** Réglages, toutes les apps, recherche : tout en bas, à portée de pouce (⚙ du côté de la main choisie). */
@Composable
private fun BottomRow(design: LauncherDesign, ui: HomeUi, motion: Motion) {
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val settings = @Composable {
        val turning = if (design.effects == EffectLevel.MAX) Modifier.graphicsLayer { rotationZ = motion.time.value * 25f % 360f } else Modifier
        RoundButton(PlumeIcons.Settings, "Réglages de Plume", soft, turning) { ui.panel = Panel.ANALYSIS }
    }
    val search = @Composable { RoundButton(PlumeIcons.Search, "Rechercher", soft) { ui.drawer.open(search = true) } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (design.leftHanded) settings() else search()
        Row(
            Modifier.weight(1f).clip(CircleShape).clickable { ui.drawer.open() }.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(PlumeIcons.Up, null, Modifier.size(20.dp).then(if (design.effects == EffectLevel.MAX) Modifier.floaty(motion.time, 6f) else Modifier), tint = soft)
            Spacer(Modifier.width(6.dp))
            Text("Toutes les apps", fontSize = 14.sp, color = soft)
        }
        if (design.leftHanded) search() else settings()
    }
}

/** Bouton rond avec une icône ; [label] est lu par TalkBack. */
@Composable
fun RoundButton(icon: ImageVector, label: String, tint: Color, iconModifier: Modifier = Modifier, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, iconModifier.size(24.dp), tint = tint)
    }
}

@Composable
private fun ColumnScope.Dock(apps: List<InstalledApp>, vm: LauncherViewModel, design: LauncherDesign, drag: HomeDrag, motion: Motion) {
    val cs = MaterialTheme.colorScheme
    val accent = Color(design.accent)
    val corner = design.cornerRadius.dp + 6.dp
    val shape = when (design.dock) {
        DockStyle.PILL -> RoundedCornerShape(50)
        DockStyle.BAR -> RoundedCornerShape(0.dp)
        else -> RoundedCornerShape(corner)
    }
    val pill = design.dock == DockStyle.PILL
    val glow = design.dock == DockStyle.GLASS && design.effects != EffectLevel.OFF
    val (top, bottom) = when (design.dock) {
        DockStyle.PILL -> 0.85f to 0.85f
        DockStyle.BAR -> 0.25f to 0.7f
        else -> 0.55f to 0.30f
    }
    // Dock vide : il reste visible pendant un déplacement, pour pouvoir y déposer une app.
    if (apps.isEmpty() && drag.dragging == null) return
    val size = 52 * design.iconScale
    val side = if (pill) 7.dp else 0.dp
    // La pilule épouse ses apps ; vide, elle prend toute la largeur pour être facile à viser.
    val hug = pill && apps.isNotEmpty()
    BoxWithConstraints(
        (if (hug) Modifier.align(Alignment.CenterHorizontally) else Modifier.fillMaxWidth())
            .padding(bottom = if (design.dock == DockStyle.BAR) 0.dp else 8.dp),
    ) {
        val fit = DockChoice.fit((maxWidth - side * 2).value, apps.size, size, spacing = if (pill) 36f else 22f)
        // Sa hauteur suit les icônes, sauf pendant un déplacement : le dock ne doit pas fuir sous le doigt.
        val tall = remember { IntArray(1) }
        if (drag.dragging == null || tall[0] == 0) tall[0] = fit.icon
        Row(
            (if (hug) Modifier else Modifier.fillMaxWidth())
                .height((tall[0] + 28).dp)
                .onGloballyPositioned { drag.dock = it }
                .then(if (glow) Modifier.shadow(24.dp, shape, ambientColor = accent, spotColor = accent) else Modifier)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(cs.surface.copy(alpha = top), cs.surface.copy(alpha = bottom))))
                .then(if (glow) Modifier.glowBorder(if (design.effects == EffectLevel.MAX) motion.time else StillTime, design.palette.map { Color(it) }, corner, width = 1.5.dp) else Modifier)
                .padding(horizontal = side),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) {
            apps.forEachIndexed { i, app ->
                key(app.id) {
                    Box(Modifier.width(fit.cell.dp).homeSlot(app.id), contentAlignment = Alignment.Center) {
                        AppIcon(app, vm, design, size = fit.icon, showLabel = false, index = i, animKey = design.wallpaper, onHome = true)
                    }
                }
            }
        }
    }
    DisposableEffect(drag) { onDispose { drag.dock = null } }
}

/** Fond « Ta photo » : page 1, icônes posées sur l'image ; page 2, widgets et autres apps. */
@Composable
private fun PhotoPages(vm: LauncherViewModel, design: LauncherDesign, entries: List<HomeEntry>, screen: IntSize) {
    val pager = rememberPagerState { 2 }
    LaunchedEffect(vm.homePresses) { if (vm.homePresses > 0) pager.animateScrollToPage(0) }
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            if (page == 0) CompositionPage(vm, design, screen)
            else {
                val placed = design.iconSpots.map { it.packageName }.toSet()
                // Une main : les apps en bas, sous le pouce, comme dans les autres styles.
                HomeScroll(vm, Modifier.fillMaxSize(), fromBottom = design.oneHanded) {
                    design.widgets.filter { it != WidgetType.CLOCK }.forEachIndexed { i, w ->
                        Box(Modifier.riseIn(i, design.wallpaper)) { HomeWidget(w, vm, design) }
                    }
                    AppWidgetsBlock(vm)
                    if (design.oneHanded) Spacer(Modifier.weight(1f))
                    Spacer(Modifier.height(8.dp))
                    HomeGrid(entries.filter { it.key !in placed }, vm, design)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
            repeat(2) { i ->
                val active = pager.currentPage == i
                Box(
                    Modifier.padding(horizontal = 4.dp).height(6.dp).width(if (active) 18.dp else 6.dp).clip(CircleShape)
                        .background(if (active) Color(design.accent) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)),
                )
            }
        }
    }
}

/**
 * Icônes posées librement sur la photo, aux positions calculées par IconLayout.
 * Les positions sont en fraction de l'écran entier (comme la photo), on les
 * convertit dans le repère de la page.
 */
@Composable
private fun CompositionPage(vm: LauncherViewModel, design: LauncherDesign, screen: IntSize) {
    val map = vm.byPackage
    val time = LocalAnimTime.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current.density
    val size = (54 * design.iconScale).toInt()
    val halfW = (size + 22) / 2f * density
    val halfH = (size / 2f + 4f) * density
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        if (WidgetType.CLOCK in design.widgets) HomeWidget(WidgetType.CLOCK, vm, design)
        design.iconSpots.forEachIndexed { i, spot ->
            val app = map[spot.packageName] ?: return@forEachIndexed
            val halo = Color(design.palette[i % design.palette.size])
            Box(
                Modifier
                    .offset { IntOffset((spot.x * screen.width - origin.x - halfW).toInt(), (spot.y * screen.height - origin.y - halfH).toInt()) }
                    // Chaque icône flotte doucement, avec son propre rythme.
                    .graphicsLayer {
                        val t = time.value
                        translationY = sin(t * 1.1f + i * 1.7f) * 5f * density
                        translationX = cos(t * 0.8f + i * 2.3f) * 3f * density
                    }
                    .drawBehind {
                        val c = Offset(this.size.width / 2, halfH)
                        val r = halfW * 1.25f
                        drawCircle(Brush.radialGradient(listOf(halo.copy(alpha = 0.45f), Color.Transparent), c, r), r, c)
                    },
            ) { AppIcon(app, vm, design, size = size, index = i, animKey = design.iconSpots) }
        }
    }
}

/** Création libre : aucune contrainte, l'utilisateur a tout l'écran. */
@Composable
private fun FreeScreen(vm: LauncherViewModel, design: LauncherDesign, screen: IntSize, ui: HomeUi) {
    FreeHome(vm, design, screen, ui)
    if (!vm.editing && vm.canvas.elements.isEmpty()) Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = 0.55f)).clickable { vm.editMode(true) }.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Ton écran est vide", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Touche ici pour y poser des apps, une horloge, du texte, des photos…",
                color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
    // Boutons discrets toujours visibles (hors édition) : réglages, modifier, toutes les apps.
    if (!vm.editing) Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.screenEdges).padding(8.dp)) {
        val corner = when {
            design.oneHanded && design.leftHanded -> Alignment.BottomStart
            design.oneHanded -> Alignment.BottomEnd
            else -> Alignment.TopStart
        }
        Row(Modifier.align(corner), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val white = Color.White.copy(alpha = 0.9f)
            val pill = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.3f))
            Box(pill) { RoundButton(PlumeIcons.Settings, "Réglages de Plume", white) { ui.panel = Panel.ANALYSIS } }
            Box(pill) { RoundButton(PlumeIcons.Edit, "Modifier l'écran", white) { vm.editMode(true) } }
            Row(pill.clickable { ui.drawer.open() }.padding(start = 12.dp, end = 16.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(PlumeIcons.Up, null, Modifier.size(20.dp), tint = white)
                Text("Apps", color = white, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

// ------------------------------------------------------------------------------- Par-dessus l'accueil

@Composable
private fun DrawerLayer(vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi) {
    val drawer = ui.drawer
    // Préparé juste après l'accueil : la première ouverture est immédiate.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1500); ready = true }
    if (!ready && !drawer.visible) return
    Box(
        Modifier
            .fillMaxSize()
            // Fermé, il n'est pas posé à l'écran : ni dessin, ni toucher, ni TalkBack.
            .layout { m, c ->
                val p = m.measure(c)
                layout(p.width, p.height) { if (drawer.visible) p.place(0, 0) }
            }
            .graphicsLayer {
                val p = drawer.progress
                alpha = (p * 1.5f).coerceAtMost(1f)
                translationY = (1f - p) * size.height * 0.25f
            },
    ) { AppDrawer(vm, design, drawer) { ui.panel = Panel.ANALYSIS } }
}

@Composable
private fun Panels(vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi) {
    val close = { ui.panel = null }
    val slideIn = slideInVertically { it } + fadeIn()
    val slideOut = slideOutVertically { it } + fadeOut()
    AnimatedVisibility(ui.panel == Panel.ANALYSIS, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
        AnalysisPanel(
            vm, design,
            openGallery = { ui.panel = Panel.GALLERY }, openStudio = { ui.panel = Panel.STUDIO }, openChat = { ui.panel = Panel.CHAT },
            close = close,
        )
    }
    AnimatedVisibility(ui.panel == Panel.GALLERY, enter = slideIn, exit = slideOut) { GalleryPanel(vm, design, close) }
    AnimatedVisibility(ui.panel == Panel.STUDIO, enter = slideIn, exit = slideOut) {
        StudioPanel(
            vm, design, ui.studioTab, { ui.studioTab = it },
            openChat = { ui.panel = Panel.CHAT }, openGallery = { ui.panel = Panel.GALLERY }, close = close,
        )
    }
    AnimatedVisibility(ui.panel == Panel.CHAT, enter = slideIn, exit = slideOut) { DesignChatPanel(vm, design, close) }
}

/** Pause avant d'ouvrir une app distrayante. */
@Composable
private fun PauseLayer(vm: LauncherViewModel, design: LauncherDesign) {
    // L'app reste affichée pendant que l'écran s'efface.
    var shown by remember { mutableStateOf<InstalledApp?>(null) }
    LaunchedEffect(vm.pausing) { vm.pausing?.let { shown = it } }
    AnimatedVisibility(vm.pausing != null, enter = fadeIn(tween(250)), exit = fadeOut(tween(150))) {
        (vm.pausing ?: shown)?.let { app -> PauseScreen(app, vm, design) { vm.pausing = null } }
    }
}

@Composable
private fun AccessibilityDialog(vm: LauncherViewModel, close: () -> Unit) {
    CloseWithHome(close)
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Autoriser les gestes") },
        text = {
            Text(
                "Pour verrouiller l'écran ou ouvrir les notifications avec un geste, active « Plume Launcher » dans " +
                    "Accessibilité (applis installées). Plume ne lit rien de ce qui s'affiche : il ne fait que ces actions. " +
                    "Tu peux aussi changer ce geste dans le Studio." + SystemActions.restrictedHint?.let { "\n\n$it" }.orEmpty(),
            )
        },
        confirmButton = { TextButton(onClick = { close(); vm.apps.safeStart(SystemActions.accessibilitySettings()) }) { Text("Activer") } },
        dismissButton = {
            val ctx = LocalContext.current
            if (SystemActions.restrictedHint != null) TextButton(onClick = { vm.apps.safeStart(SystemActions.appInfo(ctx)) }) { Text("Infos de Plume") }
            TextButton(onClick = close) { Text("Plus tard") }
        },
    )
}

// ------------------------------------------------------------------------------- Glisser-déposer

/** Branche le glisser-déposer sur le rangement de l'accueil. */
@Composable
private fun SetUpDrag(vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi, drag: HomeDrag) {
    drag.haptics = LocalHapticFeedback.current
    drag.start = { vm.arrangement() }
    drag.onBegin = { ui.drawer.close(); ui.folder = null }
    drag.onDrop = { key, result, target, removed ->
        val folder = HomeArrange.folderId(key)
        when {
            removed && folder != null -> vm.deleteFolder(folder)
            // Une app prise dans le tiroir et lâchée sur « Annuler » ne change rien.
            removed -> if (key in vm.arrangement().all || FolderOps.folderOf(design.folders, key) != null) vm.drop(key, result.without(key))
            target != null && HomeArrange.isFolder(target) -> vm.addToFolder(HomeArrange.folderId(target)!!, key)
            target != null -> {
                val name = FolderOps.suggestName(listOf(target, key).mapNotNull { vm.byPackage[it]?.entry?.category })
                vm.createFolder(name, listOf(target, key))
            }
            else -> vm.drop(key, result)
        }
    }
    HomeDragEffects(drag)
}

/** Remplace la ligne du bas pendant un déplacement. */
@Composable
private fun RemoveZone(vm: LauncherViewModel, drag: HomeDrag) {
    val cs = MaterialTheme.colorScheme
    val key = drag.dragging ?: return
    val placed = remember(key) { key in vm.arrangement().all || FolderOps.folderOf(vm.custom.folders, key) != null }
    val text = when {
        drag.dockFull -> "Le dock est plein (${DockChoice.MAX} apps)"
        HomeArrange.isFolder(key) -> "Défaire le dossier"
        placed -> "Retirer de l'accueil"
        else -> "Annuler"
    }
    Row(
        Modifier.fillMaxWidth().height(48.dp).onGloballyPositioned { drag.remove = it }.clip(CircleShape)
            .background(if (drag.overRemove) cs.error.copy(alpha = 0.85f) else cs.surface.copy(alpha = 0.6f)),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (drag.overRemove) cs.onError else cs.onSurface
        if (!drag.dockFull) Icon(PlumeIcons.Close, null, Modifier.size(20.dp), tint = tint)
        Spacer(Modifier.width(8.dp))
        Text(text, color = tint, fontWeight = FontWeight.Medium)
    }
    DisposableEffect(drag) { onDispose { drag.remove = null } }
}

/** L'élément déplacé, dessiné juste au-dessus du doigt pour rester visible. */
@Composable
private fun DragGhost(vm: LauncherViewModel, design: LauncherDesign, drag: HomeDrag) {
    val key = drag.dragging ?: return
    val size = (58 * design.iconScale).dp
    val px = with(LocalDensity.current) { size.toPx() }
    Box(
        Modifier
            .offset { IntOffset((drag.position.x - px / 2).toInt(), (drag.position.y - px * 0.8f).toInt()) }
            .graphicsLayer {
                val s = if (drag.folderTarget != null || drag.overRemove) 0.75f else 1.12f
                scaleX = s; scaleY = s; alpha = 0.92f
            },
    ) {
        val folder = design.folders.firstOrNull { HomeArrange.folderKey(it.id) == key }
        if (folder != null) FolderPreview(folder.apps.mapNotNull { vm.byPackage[it] }, design, size)
        else vm.byPackage[key]?.let { ShapedIcon(it, design, size) }
    }
}

// ------------------------------------------------------------------------------- Gestes

/** Actions des gestes de l'accueil, réglables dans le Studio. */
@Composable
private fun rememberGestures(vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi, askAccessibility: () -> Unit): (Gesture) -> Unit {
    val ctx = LocalContext.current
    val run by rememberUpdatedState { g: Gesture -> if (!vm.editing) perform(vm.custom.actionFor(g), g, ctx, vm, design, ui, askAccessibility) }
    return remember { { g -> run(g) } }
}

private fun perform(
    action: GestureAction, g: Gesture, ctx: Context, vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi, askAccessibility: () -> Unit,
) {
    when (action) {
        GestureAction.NONE -> Unit
        GestureAction.DRAWER -> ui.drawer.open()
        GestureAction.SEARCH -> ui.drawer.open(search = true)
        GestureAction.NOTIFICATIONS -> if (!SystemActions.notifications(ctx)) askAccessibility()
        GestureAction.QUICK_SETTINGS -> if (!SystemActions.quickSettings(ctx)) askAccessibility()
        GestureAction.LOCK -> if (!SystemActions.canLock) Toast.makeText(ctx, "Verrouiller l'écran demande Android 9 ou plus", Toast.LENGTH_LONG).show()
        else if (!SystemActions.lock()) askAccessibility()
        GestureAction.STUDIO -> if (design.layout == HomeLayout.FREE) vm.editMode(true) else ui.panel = Panel.STUDIO
        GestureAction.APP -> vm.custom.gestureApps[g]?.let { vm.byPackage[it] }?.let { vm.launch(it) }
    }
}

/**
 * Glissements, double appui, appui long et pincement sur l'accueil. Si « glisser vers
 * le haut » ouvre le tiroir, celui-ci suit le doigt.
 */
@Composable
private fun Modifier.homeGestures(vm: LauncherViewModel, ui: HomeUi, free: Boolean, run: (Gesture) -> Unit): Modifier {
    val threshold = with(LocalDensity.current) { SWIPE_DP.dp.toPx() }
    val swipe = remember(threshold) { HomeSwipe(ui.drawer, threshold, run) }
    // En création libre, l'écran sert à déplacer des éléments : pas de glissements (un bouton ouvre le tiroir).
    swipe.enabled = !free && !ui.anythingOpenButDrawer
    val haptics = LocalHapticFeedback.current
    swipe.drawerUp = vm.custom.actionFor(Gesture.SWIPE_UP).let { it == GestureAction.DRAWER || it == GestureAction.SEARCH }
    if (vm.editing) return this
    return this
        .nestedScroll(swipe)
        // Appui long sur le fond : ouvre le Studio (comme sur Olauncher / Niagara). Double appui : geste.
        .pointerInput(free) {
            detectTapGestures(
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (free) vm.editMode(true) else ui.panel = Panel.STUDIO
                },
                onDoubleTap = { run(Gesture.DOUBLE_TAP) },
            )
        }
        .draggable(
            rememberDraggableState { swipe.drag(it) }, Orientation.Vertical, enabled = !free,
            onDragStarted = { swipe.begin() }, onDragStopped = { swipe.end(it) },
        )
        // Pincer à deux doigts : on observe sans rien consommer, le défilement reste intact.
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                swipe.begin()
                var start = 0f
                var fired = false
                while (true) {
                    val down = awaitPointerEvent().changes.filter { it.pressed }
                    if (down.isEmpty()) break
                    if (down.size >= 2 && !fired) {
                        val d = (down[0].position - down[1].position).getDistance()
                        if (start == 0f) start = d else if (d / start < 0.6f) { fired = true; run(Gesture.PINCH) }
                    }
                }
            }
        }
}

/** Glissement vertical sur l'accueil : direct sur le fond, ou en bout de course d'une liste qui défile. */
private class HomeSwipe(private val drawer: DrawerState, private val threshold: Float, private val run: (Gesture) -> Unit) : NestedScrollConnection {
    var enabled = true
    var drawerUp = true
    private var total = 0f
    private var fired = false

    /** Ce geste a déjà fait défiler l'accueil : arriver au bout ne doit pas ouvrir le tiroir. */
    private var scrolled = false

    fun begin() { total = 0f; fired = false; scrolled = false }

    /** Mouvement dont personne d'autre n'a voulu ; renvoie vrai s'il déplace le tiroir. */
    fun drag(dy: Float): Boolean {
        if (!enabled || fired || scrolled) return false
        total += dy
        if (drawerUp && (drawer.between || (dy < 0 && total < 0))) { drawer.drag(dy); return true }
        if (total < -threshold) { fired = true; run(Gesture.SWIPE_UP) }
        if (total > threshold) { fired = true; run(Gesture.SWIPE_DOWN) }
        return false
    }

    fun end(velocity: Float): Boolean {
        val moving = drawer.between
        if (moving) drawer.release(velocity)
        return moving
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // Tiroir à moitié levé : le doigt le tient, la liste ne défile pas.
        if (source != NestedScrollSource.UserInput || !drawer.between) return Offset.Zero
        drawer.drag(available.y)
        return Offset(0f, available.y)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y != 0f) scrolled = true
        return if (available.y != 0f && drag(available.y)) Offset(0f, available.y) else Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity = if (end(available.y)) available else Velocity.Zero
}

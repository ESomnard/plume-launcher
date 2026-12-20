package com.plume.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.EffectLevel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.layout.ContentScale
import com.plume.launcher.model.IconShape
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Switch
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.plume.launcher.model.WidgetType
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.ui.fx.LiveWallpaper
import com.plume.launcher.ui.fx.LocalAnimTime
import com.plume.launcher.ui.fx.TouchState
import com.plume.launcher.ui.fx.floaty
import com.plume.launcher.ui.fx.glowBorder
import com.plume.launcher.ui.fx.popIn
import com.plume.launcher.ui.fx.rememberTilt
import com.plume.launcher.ui.fx.rememberTime
import com.plume.launcher.ui.fx.riseIn
import com.plume.launcher.ui.fx.touchFx
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.LauncherDesign

@Composable
fun HomeScreen(vm: LauncherViewModel, design: LauncherDesign) {
    var drawerOpen by remember { mutableStateOf(false) }
    var panelOpen by remember { mutableStateOf(false) }
    var galleryOpen by remember { mutableStateOf(false) }
    var studioOpen by remember { mutableStateOf(false) }
    var chatOpen by remember { mutableStateOf(false) }
    // Effets désactivés : le temps est figé, plus rien ne bouge.
    val liveTime = rememberTime()
    val frozen = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val time = if (design.effects == EffectLevel.OFF) frozen else liveTime
    val tilt = rememberTilt()
    val touch = remember { TouchState() }
    val fxColors = design.palette.map { Color(it) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val dark = isDark(design)
    val accent = Color(design.accent)
    val scrimTop = if (dark) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.35f)
    val scrimBottom = if (design.colorfulBackground) accent.copy(alpha = 0.45f) else scrimTop
    val map = vm.byPackage

    var drawerSearch by remember { mutableStateOf(false) }
    var askAccessibility by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current

    // Gestes sur le fond de l'accueil, réglables dans le Studio.
    val runGesture by androidx.compose.runtime.rememberUpdatedState { g: com.plume.launcher.model.Gesture ->
        if (!vm.editing) when (vm.custom.actionFor(g)) {
            com.plume.launcher.model.GestureAction.NONE -> Unit
            com.plume.launcher.model.GestureAction.DRAWER -> drawerOpen = true
            com.plume.launcher.model.GestureAction.SEARCH -> { drawerSearch = true; drawerOpen = true }
            com.plume.launcher.model.GestureAction.NOTIFICATIONS ->
                if (!com.plume.launcher.data.SystemActions.notifications(ctx)) askAccessibility = true
            com.plume.launcher.model.GestureAction.QUICK_SETTINGS ->
                if (!com.plume.launcher.data.SystemActions.quickSettings(ctx)) askAccessibility = true
            com.plume.launcher.model.GestureAction.LOCK ->
                if (!com.plume.launcher.data.SystemActions.lock()) askAccessibility = true
            com.plume.launcher.model.GestureAction.STUDIO ->
                if (design.layout == HomeLayout.FREE) vm.editMode(true) else studioOpen = true
            com.plume.launcher.model.GestureAction.APP ->
                vm.custom.gestureApps[g]?.let { vm.byPackage[it] }?.let { vm.apps.launch(it) }
        }
    }
    // En création libre, l'écran sert à déplacer des éléments : pas de glissements
    // (un bouton « Apps » ouvre le tiroir).
    val swipes by androidx.compose.runtime.rememberUpdatedState(design.layout != HomeLayout.FREE)
    // Glisser au-delà du bas (ou du haut) de l'accueil → geste vers le haut (ou le bas).
    val nested = remember {
        object : NestedScrollConnection {
            var overscroll = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y != 0f) overscroll += available.y else if (consumed.y != 0f) overscroll = 0f
                if (overscroll < -150f) { overscroll = 0f; if (swipes) runGesture(com.plume.launcher.model.Gesture.SWIPE_UP) }
                if (overscroll > 150f) { overscroll = 0f; if (swipes) runGesture(com.plume.launcher.model.Gesture.SWIPE_DOWN) }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { overscroll = 0f; return Velocity.Zero }
        }
    }

    // Un launcher ne doit jamais « quitter » sur Retour.
    BackHandler {
        if (vm.editing && !studioOpen) vm.editMode(false)
        drawerOpen = false; panelOpen = false; galleryOpen = false; studioOpen = false; chatOpen = false
    }

    val fontFamily = design.font.family()
    CompositionLocalProvider(
        LocalAnimTime provides time,
        LocalPlumeFont provides fontFamily,
        androidx.compose.material3.LocalTextStyle provides TextStyle(fontFamily = fontFamily),
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (design.wallpaper == WallpaperStyle.SYSTEM) Modifier.background(Brush.verticalGradient(listOf(scrimTop, Color.Transparent, scrimBottom)))
                else Modifier
            )
            .onSizeChanged { rootSize = it }
            .then(if (design.effects == EffectLevel.MAX) Modifier.touchFx(time, touch, fxColors) else Modifier)
            .nestedScroll(nested)
            // Appui long sur le fond : ouvre le Studio (comme sur Olauncher / Niagara). Double appui : geste.
            .pointerInput(design.layout, vm.editing) {
                if (!vm.editing) detectTapGestures(
                    onLongPress = { if (design.layout == HomeLayout.FREE) vm.editMode(true) else studioOpen = true },
                    onDoubleTap = { runGesture(com.plume.launcher.model.Gesture.DOUBLE_TAP) },
                )
            }
            .pointerInput(vm.editing) {
                if (vm.editing) return@pointerInput
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (!vm.editing && swipes) when {
                            total < -120f -> runGesture(com.plume.launcher.model.Gesture.SWIPE_UP)
                            total > 120f -> runGesture(com.plume.launcher.model.Gesture.SWIPE_DOWN)
                        }
                    },
                ) { _, dy -> total += dy }
            }
            // Pincer à deux doigts : on observe sans rien consommer, le défilement reste intact.
            .pointerInput(vm.editing) {
                if (vm.editing) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var start = 0f
                    var fired = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val down = event.changes.filter { it.pressed }
                        if (down.isEmpty()) break
                        if (down.size >= 2 && !fired) {
                            val d = (down[0].position - down[1].position).getDistance()
                            if (start == 0f) start = d
                            else if (start > 0f && d / start < 0.6f) { fired = true; runGesture(com.plume.launcher.model.Gesture.PINCH) }
                        }
                    }
                }
            }
    ) {
        // Fond animé avec parallaxe : il est légèrement agrandi puis décalé selon l'inclinaison.
        val screenDensity = LocalDensity.current.density
        Crossfade(design.wallpaper, animationSpec = tween(900), label = "wallpaper") { w ->
            LiveWallpaper(
                w,
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.08f; scaleY = 1.08f
                    translationX = -tilt.value.x * 28f * screenDensity
                    translationY = -tilt.value.y * 28f * screenDensity
                },
                time, tilt, touch, screenDensity,
                photo = vm.photo, analysis = design.photo,
            )
        }
        if (design.layout == HomeLayout.FREE) {
            // Création libre : aucune contrainte, l'utilisateur a tout l'écran.
            FreeHome(vm, design, rootSize) { studioOpen = true }
            // Boutons discrets toujours visibles (hors édition) : réglages, modifier, toutes les apps.
            if (!vm.editing) Row(Modifier.safeDrawingPadding().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "⚙" to { panelOpen = true },
                    "✏️ Modifier" to { vm.editMode(true) },
                    "▦ Apps" to { drawerOpen = true },
                ).forEach { (label, action) ->
                    Text(
                        label, fontSize = if (label == "⚙") 22.sp else 15.sp, color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.3f))
                            .combinedClickableCompat(action).padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        } else Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (design.leftHanded) Arrangement.End else Arrangement.Start) {
                Text(
                    "⚙",
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier
                        .graphicsLayer { rotationZ = time.value * 25f }
                        .clip(RoundedCornerShape(50)).combinedClickableCompat { panelOpen = true }.padding(8.dp),
                )
            }
            if (design.iconSpots.isNotEmpty()) {
                // Page 1 : composition libre sur la photo. Page 2 : widgets et autres apps.
                val pager = rememberPagerState { 2 }
                HorizontalPager(pager, Modifier.weight(1f)) { page ->
                    if (page == 0) {
                        CompositionPage(vm, design, rootSize)
                    } else {
                        val placed = design.iconSpots.map { it.packageName }.toSet()
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            design.widgets.filter { it != WidgetType.CLOCK }.forEachIndexed { i, w ->
                                Box(Modifier.riseIn(i, design.wallpaper)) { HomeWidget(w, vm, design) }
                            }
                            Spacer(Modifier.height(8.dp))
                            AppGrid(design.homeApps.filter { it !in placed }.mapNotNull { map[it] }, vm, design, design.folders)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                    repeat(2) { i ->
                        val active = pager.currentPage == i
                        Box(
                            Modifier.padding(horizontal = 4.dp).height(6.dp).width(if (active) 18.dp else 6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (active) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                        )
                    }
                }
            } else {
                Crossfade(design.layout, Modifier.weight(1f), animationSpec = tween(500), label = "layout") { _ ->
                    LayoutContent(vm, design, Modifier.fillMaxSize())
                }
            }
            Text(
                "︿ Toutes les apps",
                modifier = Modifier.fillMaxWidth().then(if (design.effects == EffectLevel.MAX) Modifier.floaty(time, 6f) else Modifier)
                    .combinedClickableCompat { drawerOpen = true }.padding(6.dp),
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            val dockShape = when (design.dock) {
                DockStyle.PILL -> RoundedCornerShape(50)
                DockStyle.BAR -> RoundedCornerShape(0.dp)
                else -> RoundedCornerShape(design.cornerRadius.dp + 6.dp)
            }
            if (design.dock != DockStyle.NONE) Row(
                Modifier
                    .then(if (design.dock == DockStyle.PILL) Modifier.align(Alignment.CenterHorizontally) else Modifier.fillMaxWidth())
                    .padding(bottom = if (design.dock == DockStyle.BAR) 0.dp else 8.dp)
                    .then(if (design.dock == DockStyle.GLASS && design.effects != EffectLevel.OFF) Modifier.shadow(24.dp, dockShape, ambientColor = accent, spotColor = accent) else Modifier)
                    .clip(dockShape)
                    .background(
                        when (design.dock) {
                            DockStyle.PILL -> Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)))
                            DockStyle.BAR -> Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.25f), MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)))
                            else -> Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), MaterialTheme.colorScheme.surface.copy(alpha = 0.30f)))
                        }
                    )
                    .then(if (design.dock == DockStyle.GLASS && design.effects != EffectLevel.OFF) Modifier.glowBorder(time, fxColors, design.cornerRadius.dp + 6.dp, width = 1.5.dp) else Modifier)
                    .padding(vertical = 10.dp, horizontal = if (design.dock == DockStyle.PILL) 14.dp else 0.dp),
                horizontalArrangement = if (design.dock == DockStyle.PILL) Arrangement.spacedBy(14.dp) else Arrangement.SpaceEvenly,
            ) {
                val dock = design.dockApps.mapNotNull { map[it] }
                (if (design.leftHanded) dock.reversed() else dock).forEachIndexed { i, app ->
                    AppIcon(app, vm, design, size = (52 * design.iconScale).toInt(), showLabel = false, index = i, animKey = design.wallpaper)
                }
            }
        }

        AnimatedVisibility(drawerOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            AppDrawer(vm, design, focusSearch = drawerSearch) { drawerOpen = false; drawerSearch = false }
        }
        AnimatedVisibility(panelOpen, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f)) {
            AnalysisPanel(vm, design, openGallery = { galleryOpen = true; panelOpen = false }, openStudio = { studioOpen = true; panelOpen = false }, openChat = { chatOpen = true; panelOpen = false }) { panelOpen = false }
        }
        AnimatedVisibility(galleryOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            GalleryPanel(vm, design) { galleryOpen = false }
        }
        AnimatedVisibility(studioOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            StudioPanel(vm, design, openChat = { studioOpen = false; chatOpen = true }) { studioOpen = false }
        }
        if (askAccessibility) AlertDialog(
            onDismissRequest = { askAccessibility = false },
            title = { Text("Autoriser les gestes") },
            text = {
                Text(
                    "Pour verrouiller l'écran ou ouvrir les notifications avec un geste, active « Plume Launcher » dans " +
                        "Accessibilité (applis installées). Plume ne lit rien de ce qui s'affiche : il ne fait que ces actions. " +
                        "Tu peux aussi changer ce geste dans le Studio.",
                )
            },
            confirmButton = {
                TextButton(onClick = { askAccessibility = false; vm.apps.safeStart(com.plume.launcher.data.SystemActions.accessibilitySettings()) }) { Text("Activer") }
            },
            dismissButton = { TextButton(onClick = { askAccessibility = false }) { Text("Plus tard") } },
        )
        AnimatedVisibility(chatOpen, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            DesignChatPanel(vm, design) { chatOpen = false }
        }
    }
    }
}

@Composable
private fun GalleryPanel(vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(cs.background)
            .safeDrawingPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fonds d'écran", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f))
            Text("✕", fontSize = 22.sp, color = cs.onSurface, modifier = Modifier.combinedClickableCompat(close).padding(8.dp))
        }
        Text(
            "Touche un fond : tout l'accueil change de couleurs. ★ = mon conseil pour toi.",
            color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp),
        )
        if (design.wallpaper == WallpaperStyle.PHOTO) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(16.dp))
                    .background(cs.surfaceVariant).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Icônes placées selon l'image", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    Text("Elles se posent autour du sujet de ta photo", fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
                Switch(checked = vm.answers.photoLayout, onCheckedChange = { vm.setPhotoLayout(it) })
            }
        }
        WallpaperGallery(
            design.wallpaper, design.recommendedWallpaper,
            photo = vm.photo, importing = vm.importingPhoto,
            onPhoto = { vm.importPhoto(it) },
        ) { vm.setWallpaper(it) }
        if (design.photo != null) {
            Spacer(Modifier.height(8.dp))
            Text("Analyse de ta photo", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            design.insights.filter { it.contains("photo") || it.contains("horloge") }.forEach {
                Text("• $it", color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 3.dp))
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
    val density = LocalDensity.current
    val size = (54 * design.iconScale).toInt()
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        if (WidgetType.CLOCK in design.widgets) HomeWidget(WidgetType.CLOCK, vm, design)
        design.iconSpots.forEachIndexed { i, spot ->
            val app = map[spot.packageName] ?: return@forEachIndexed
            val halfW = with(density) { ((size + 22) / 2f).dp.toPx() }
            val halfH = with(density) { (size / 2f + 4f).dp.toPx() }
            val halo = Color(design.palette[i % design.palette.size])
            Box(
                Modifier
                    .offset {
                        IntOffset(
                            (spot.x * screen.width - origin.x - halfW).toInt(),
                            (spot.y * screen.height - origin.y - halfH).toInt(),
                        )
                    }
                    // Chaque icône flotte doucement, avec son propre rythme.
                    .graphicsLayer {
                        val t = time.value
                        translationY = kotlin.math.sin(t * 1.1f + i * 1.7f) * 5f * density.density
                        translationX = kotlin.math.cos(t * 0.8f + i * 2.3f) * 3f * density.density
                    }
                    .drawBehind {
                        val c = Offset(this.size.width / 2, halfH)
                        val r = halfW * 1.25f
                        drawCircle(Brush.radialGradient(listOf(halo.copy(alpha = 0.45f), Color.Transparent), c, r), r, c)
                    }
            ) {
                AppIcon(app, vm, design, size = size, index = i, animKey = design.iconSpots)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit) = this.combinedClickable(onClick = onClick)

@Composable
fun AppGrid(apps: List<InstalledApp>, vm: LauncherViewModel, design: LauncherDesign, folders: List<com.plume.launcher.model.AppFolder> = emptyList()) {
    // Les dossiers viennent en premier, puis les apps.
    val items: List<Any> = folders + apps
    items.chunked(design.columns).forEachIndexed { r, row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            row.forEachIndexed { c, item ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    when (item) {
                        is com.plume.launcher.model.AppFolder ->
                            Box(Modifier.popIn((4 + r * design.columns + c) % 30, design.wallpaper)) { FolderIcon(item, vm, design) }
                        is InstalledApp -> AppIcon(item, vm, design, index = 4 + r * design.columns + c, animKey = design.wallpaper)
                    }
                }
            }
            repeat(design.columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppIcon(
    app: InstalledApp,
    vm: LauncherViewModel,
    design: LauncherDesign,
    size: Int = (50 * design.iconScale).toInt(),
    showLabel: Boolean = design.showLabels,
    index: Int = 0,
    animKey: Any? = Unit,
    onLaunch: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Rebond quand on appuie : l'icône s'enfonce puis rebondit.
    val press by animateFloatAsState(
        if (pressed) 0.82f else 1f,
        spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow),
        label = "press",
    )
    Box(Modifier.popIn(index % 30, animKey)) {
        Column(
            Modifier
                .width((size + 22).dp)
                .graphicsLayer { scaleX = press; scaleY = press; rotationZ = (1f - press) * 25f }
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { vm.apps.launch(app); onLaunch() },
                    onLongClick = { menu = true },
                )
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ShapedIcon(app, design, size.dp)
            if (showLabel) {
                Text(
                    design.labelOf(app),
                    fontSize = (11 * design.iconScale).sp,
                    fontFamily = LocalPlumeFont.current,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = if (isDark(design)) 0.8f else 0f), blurRadius = 8f)),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        AppMenu(app, vm, design, menu) { menu = false }
    }
}

/** Nom affiché d'une app (renommée à la main ou nom d'origine). */
fun LauncherDesign.labelOf(app: InstalledApp): String = labels[app.entry.packageName] ?: app.entry.label

/** Menu d'appui long : tout ce qu'on peut faire à la main sur une app. */
@Composable
fun AppMenu(app: InstalledApp, vm: LauncherViewModel, design: LauncherDesign, expanded: Boolean, dismiss: () -> Unit) {
    val pkg = app.entry.packageName
    var renaming by remember { mutableStateOf(false) }
    var foldering by remember { mutableStateOf(false) }
    // Raccourcis de l'app (« Nouveau message »…), chargés à l'ouverture du menu.
    var shortcuts by remember(pkg) { mutableStateOf<List<com.plume.launcher.data.AppShortcut>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(expanded, pkg) {
        if (expanded) shortcuts = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.apps.shortcuts(pkg) }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = dismiss) {
        Text(
            design.labelOf(app) + " · " + app.entry.category.label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        shortcuts.forEach { sc ->
            DropdownMenuItem(
                text = { Text(sc.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { sc.icon?.let { Image(it, null, Modifier.size(24.dp)) } ?: Text("↗") },
                onClick = { dismiss(); if (!vm.apps.startShortcut(sc)) vm.apps.launch(app) },
            )
        }
        if (shortcuts.isNotEmpty()) androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp))
        val folder = com.plume.launcher.engine.FolderOps.folderOf(design.folders, pkg)
        if (folder != null) {
            DropdownMenuItem(text = { Text("📤 Sortir de « ${folder.name} »") }, onClick = { dismiss(); vm.removeFromFolder(pkg) })
        } else {
            DropdownMenuItem(text = { Text("📁 Ranger dans un dossier") }, onClick = { dismiss(); foldering = true })
        }
        val onHome = pkg in design.homeApps
        val inDock = pkg in design.dockApps
        DropdownMenuItem(text = { Text(if (onHome) "📌 Retirer de l'accueil" else "📌 Épingler à l'accueil") }, onClick = { dismiss(); vm.togglePinned(pkg) })
        DropdownMenuItem(text = { Text(if (inDock) "⚓ Retirer du dock" else "⚓ Mettre dans le dock") }, onClick = { dismiss(); vm.toggleDock(pkg) })
        if (design.layout == HomeLayout.FREE) {
            DropdownMenuItem(text = { Text("🎨 Modifier l'écran") }, onClick = { dismiss(); vm.editMode(true) })
        }
        DropdownMenuItem(text = { Text("✏️ Renommer") }, onClick = { dismiss(); renaming = true })
        DropdownMenuItem(text = { Text("🙈 Masquer") }, onClick = { dismiss(); vm.hideApp(pkg) })
        DropdownMenuItem(text = { Text("ℹ️ Infos de l'app") }, onClick = { dismiss(); vm.apps.openAppInfo(pkg) })
        DropdownMenuItem(text = { Text("🗑 Désinstaller") }, onClick = { dismiss(); vm.apps.uninstall(pkg) })
    }
    if (foldering) AddToFolderDialog(app, vm, design) { foldering = false }
    if (renaming) {
        var name by remember { mutableStateOf(design.labelOf(app)) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Renommer") },
            text = {
                OutlinedTextField(name, { name = it.take(30) }, singleLine = true, placeholder = { Text(app.entry.label) })
            },
            confirmButton = { TextButton(onClick = { vm.rename(pkg, name); renaming = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { vm.rename(pkg, ""); renaming = false }) { Text("Nom d'origine") } },
        )
    }
}

@Composable
private fun AppDrawer(vm: LauncherViewModel, design: LauncherDesign, focusSearch: Boolean = false, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(focusSearch) { if (focusSearch) runCatching { searchFocus.requestFocus() } }
    var cat by remember { mutableStateOf<AppCategory?>(null) }
    val cs = MaterialTheme.colorScheme
    val filtered = vm.installed.filter {
        it.entry.packageName !in design.hidden &&
            (cat == null || it.entry.category == cat) &&
            (query.isBlank() || design.labelOf(it).contains(query.trim(), ignoreCase = true) ||
                it.entry.label.contains(query.trim(), ignoreCase = true))
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(cs.background.copy(alpha = 0.92f), cs.background.copy(alpha = 0.72f))))
            .safeDrawingPadding()
            .padding(horizontal = 12.dp)
            .pointerInput(vm.editing) {
                if (vm.editing) return@pointerInput
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 200f) close() }) { _, dy -> total += dy }
            }
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Rechercher parmi ${vm.installed.size} apps") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { filtered.firstOrNull()?.let { vm.apps.launch(it); close() } }),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).focusRequester(searchFocus),
            shape = RoundedCornerShape(design.cornerRadius.dp),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = cat == null, onClick = { cat = null }, label = { Text("Toutes") })
            design.drawerCategories.forEach { c ->
                FilterChip(selected = cat == c, onClick = { cat = if (cat == c) null else c }, label = { Text(c.label) })
            }
        }
        LazyVerticalGrid(columns = GridCells.Fixed(design.columns), modifier = Modifier.weight(1f)) {
            itemsIndexed(filtered, key = { _, a -> a.entry.packageName }) { i, app ->
                Box(Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    AppIcon(app, vm, design, index = i, animKey = cat)
                }
            }
        }
    }
}

@Composable
private fun AnalysisPanel(vm: LauncherViewModel, design: LauncherDesign, openGallery: () -> Unit, openStudio: () -> Unit, openChat: () -> Unit, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val map = vm.byPackage
    Column(
        Modifier
            .fillMaxSize()
            .background(cs.background)
            .safeDrawingPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ton profil Plume", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f))
            Text("✕", fontSize = 22.sp, color = cs.onSurface, modifier = Modifier.combinedClickableCompat(close).padding(8.dp))
        }
        Spacer(Modifier.height(12.dp))
        design.insights.forEach { Text("• $it", color = cs.onSurface, modifier = Modifier.padding(vertical = 4.dp)) }

        val top = vm.usage.totalMs.entries.filter { it.key in map && it.value >= 60_000 }
            .sortedByDescending { it.value }.take(8)
        if (top.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("Tes apps les plus utilisées (14 jours)", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            Spacer(Modifier.height(8.dp))
            val max = top.firstOrNull()?.value?.coerceAtLeast(1) ?: 1
            top.forEach { (pkg, ms) ->
                val app = map.getValue(pkg)
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, null, Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.entry.label, fontSize = 13.sp, color = cs.onSurface, maxLines = 1)
                        Box(Modifier.fillMaxWidth(ms / max.toFloat()).height(6.dp).clip(RoundedCornerShape(50)).background(cs.primary))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(DesignEngine.formatDuration(ms), fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        if (design.layout == HomeLayout.FREE) {
            Button(onClick = { close(); vm.editMode(true) }, modifier = Modifier.fillMaxWidth()) { Text("✏️  Modifier mon écran (création libre)") }
        }
        Button(onClick = openChat, modifier = Modifier.fillMaxWidth()) { Text("💬  Designer IA : décris ton accueil") }
        Button(onClick = openStudio, modifier = Modifier.fillMaxWidth()) { Text("🎨  Studio : tout personnaliser") }
        Button(onClick = openGallery, modifier = Modifier.fillMaxWidth()) { Text("🖼  Changer de fond d'écran") }
        OutlinedButton(onClick = { close(); vm.restartOnboarding() }, modifier = Modifier.fillMaxWidth()) { Text("Refaire le questionnaire") }
        OutlinedButton(onClick = { vm.refresh() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (vm.loading) "Analyse en cours…" else "Réanalyser mes applications")
        }
        if (!vm.hasUsagePermission) {
            OutlinedButton(onClick = { vm.apps.safeStart(vm.usageRepo.permissionIntent()) }, modifier = Modifier.fillMaxWidth()) {
                Text("Autoriser les statistiques d'utilisation")
            }
        }
        OutlinedButton(onClick = { vm.apps.safeStart(Intent(Settings.ACTION_HOME_SETTINGS)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Choisir le launcher par défaut")
        }
        OutlinedButton(onClick = { vm.apps.safeStart(Intent(Settings.ACTION_SETTINGS)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Paramètres du téléphone")
        }
    }
}

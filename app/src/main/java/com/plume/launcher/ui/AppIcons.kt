package com.plume.launcher.ui

import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.plume.launcher.data.AppShortcut
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.engine.DockChoice
import com.plume.launcher.engine.FolderOps
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.ui.fx.popIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Apps et dossiers de l'accueil en grille ; ils glissent vers leur nouvelle place quand l'ordre change. */
@Composable
fun HomeGrid(entries: List<HomeEntry>, vm: LauncherViewModel, design: LauncherDesign) {
    FlowGrid(design.columns, gap = 12.dp) {
        entries.forEachIndexed { i, e ->
            key(e.key) {
                Box(Modifier.homeSlot(e.key), contentAlignment = Alignment.Center) {
                    when (e) {
                        is HomeEntry.App -> AppIcon(e.app, vm, design, index = 4 + i, animKey = design.wallpaper, onHome = true)
                        is HomeEntry.Folder -> Box(Modifier.popIn(4 + i, design.wallpaper)) { FolderIcon(e, vm, design) }
                    }
                }
            }
        }
    }
}

/**
 * Grille à colonnes égales. Tous les éléments sont enfants directs : leur état (menu
 * ouvert, animation) survit à un changement d'ordre.
 * [spans] = nombre de colonnes de chaque élément, [square] = cases aussi hautes que larges (tuiles).
 */
@Composable
fun FlowGrid(
    columns: Int, modifier: Modifier = Modifier, gap: Dp = 0.dp, spans: List<Int>? = null, square: Boolean = false,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { measurables, constraints ->
    val gapPx = gap.roundToPx()
    // Tuiles : l'espace est aussi entre les colonnes. Icônes : elles sont centrées dans leur case.
    val between = if (square) gapPx else 0
    val cell = (constraints.maxWidth - between * (columns - 1)) / columns
    var x = 0
    var y = if (square) 0 else gapPx / 2
    var column = 0
    var rowHeight = 0
    val spots = measurables.mapIndexed { i, m ->
        val span = (spans?.getOrNull(i) ?: 1).coerceIn(1, columns)
        if (column + span > columns) { y += rowHeight + gapPx; x = 0; column = 0; rowHeight = 0 }
        val width = cell * span + between * (span - 1)
        val p = m.measure(if (square) Constraints.fixed(width, cell) else Constraints(maxWidth = width))
        val spot = Triple(p, x + (width - p.width) / 2, y)
        rowHeight = maxOf(rowHeight, p.height)
        x += width + between
        column += span
        spot
    }
    val height = if (measurables.isEmpty()) 0 else y + rowHeight + if (square) 0 else gapPx / 2
    layout(constraints.maxWidth, height) { spots.forEach { (p, px, py) -> p.place(px, py) } }
}

/**
 * Icône d'une app, avec son nom, son menu d'appui long et son rebond au toucher.
 * [entrance] = apparition en cascade ; [onHome] = posée sur l'accueil ou le dock, donc déplaçable.
 */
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
    entrance: Boolean = true,
    onHome: Boolean = false,
    onMenu: (Boolean) -> Unit = {},
    onLaunch: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    fun show(on: Boolean) { if (menu != on) { menu = on; onMenu(on) } }
    val drag = LocalHomeDrag.current
    val spot = rememberLaunchSpot()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Rebond quand on appuie : l'icône s'enfonce puis rebondit.
    val press by animateFloatAsState(
        if (pressed) 0.82f else 1f,
        spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow),
        label = "press",
    )
    Box(if (entrance) Modifier.popIn(index, animKey) else Modifier) {
        Column(
            Modifier
                .width((size + 22).dp)
                .graphicsLayer { scaleX = press; scaleY = press; rotationZ = (1f - press) * 25f }
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onLongClickLabel = "Options",
                    onClick = { vm.launch(app, spot.origin()); onLaunch() },
                    onLongClick = { show(true); drag?.arm(app.id) },
                )
                // Équivalent du glisser-déposer pour TalkBack.
                .then(if (onHome) Modifier.semantics { customActions = moveActions(app.id, vm) } else Modifier)
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ShapedIcon(app, design, size.dp, Modifier.launchSpot(spot), describe = !showLabel)
            if (showLabel) IconLabel(design.labelOf(app), design)
        }
        AppMenu(app, vm, design, menu) { show(false) }
    }
}

fun moveActions(key: String, vm: LauncherViewModel): List<CustomAccessibilityAction> = listOf(
    CustomAccessibilityAction("Déplacer avant") { vm.arrange(vm.arrangement().shift(key, -1)); true },
    CustomAccessibilityAction("Déplacer après") { vm.arrange(vm.arrangement().shift(key, 1)); true },
)

@Composable
fun IconLabel(text: String, design: LauncherDesign) = Text(
    text,
    fontSize = (11 * design.iconScale).sp,
    fontFamily = LocalPlumeFont.current,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    textAlign = TextAlign.Center,
    color = MaterialTheme.colorScheme.onSurface,
    style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = if (isDark(design)) 0.8f else 0f), blurRadius = 8f)),
    modifier = Modifier.padding(top = 4.dp),
)

/** Nom affiché d'une app (renommée à la main ou nom d'origine). */
fun LauncherDesign.labelOf(app: InstalledApp): String = labels[app.id] ?: app.entry.label

/**
 * Menu d'appui long. Il se referme pour de bon si le doigt bouge (on déplace l'élément), avec le bouton Accueil
 * ou quand on quitte l'accueil : resté ouvert derrière, il avalerait le toucher suivant.
 */
@Composable
fun PressMenu(open: Boolean, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val drag = LocalHomeDrag.current
    val moving = open && drag?.dragging != null
    if (open) {
        CloseWithHome(dismiss)
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { dismiss() }
        LaunchedEffect(moving) { if (moving) dismiss() }
    }
    DropdownMenu(open && !moving, dismiss, content = content)
}

/** Menu d'appui long : tout ce qu'on peut faire à la main sur une app. */
@Composable
fun AppMenu(app: InstalledApp, vm: LauncherViewModel, design: LauncherDesign, expanded: Boolean, dismiss: () -> Unit) {
    val id = app.id
    val ctx = LocalContext.current
    val ui = LocalHomeUi.current
    var renaming by remember { mutableStateOf(false) }
    var foldering by remember { mutableStateOf(false) }
    // Raccourcis de l'app (« Nouveau message »…), chargés à l'ouverture du menu.
    var shortcuts by remember(id) { mutableStateOf<List<AppShortcut>>(emptyList()) }
    LaunchedEffect(expanded, id) {
        if (expanded) shortcuts = withContext(Dispatchers.IO) { vm.apps.shortcuts(app) }
    }
    PressMenu(expanded, dismiss) {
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
                onClick = { dismiss(); if (!vm.apps.startShortcut(sc)) vm.launch(app) },
            )
        }
        if (shortcuts.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 4.dp))
        val folder = FolderOps.folderOf(design.folders, id)
        if (folder != null) {
            DropdownMenuItem(text = { Text("📤 Sortir de « ${folder.name} »") }, onClick = { dismiss(); vm.removeFromFolder(id) })
        } else {
            DropdownMenuItem(text = { Text("📁 Ranger dans un dossier") }, onClick = { dismiss(); foldering = true })
        }
        val onHome = id in design.homeItems
        val inDock = id in design.dockApps
        DropdownMenuItem(text = { Text(if (onHome) "📌 Retirer de l'accueil" else "📌 Épingler à l'accueil") }, onClick = { dismiss(); vm.togglePinned(id) })
        if (design.dock != DockStyle.NONE) DropdownMenuItem(
            text = { Text(if (inDock) "⚓ Retirer du dock" else "⚓ Mettre dans le dock") },
            onClick = {
                dismiss()
                if (!vm.toggleDock(id)) Toast.makeText(ctx, "Le dock est plein (${DockChoice.MAX} apps) : retires-en une d'abord", Toast.LENGTH_LONG).show()
            },
        )
        if (design.layout == HomeLayout.FREE) {
            DropdownMenuItem(text = { Text("🎨 Modifier l'écran") }, onClick = { dismiss(); vm.editMode(true) })
        }
        DropdownMenuItem(text = { Text("✏️ Renommer") }, onClick = { dismiss(); renaming = true })
        if (ui != null) DropdownMenuItem(text = { Text("🖼 Changer l'icône") }, onClick = { dismiss(); ui.dressing = app })
        if (app.shortcutId != null) {
            DropdownMenuItem(text = { Text("🗑 Supprimer ce raccourci") }, onClick = { dismiss(); vm.unpinShortcut(app) })
            return@PressMenu
        }
        val paused = id in vm.custom.paused
        DropdownMenuItem(text = { Text(if (paused) "⏸ Ne plus faire de pause avant" else "⏸ Faire une pause avant de l'ouvrir") }, onClick = { dismiss(); vm.togglePaused(id) })
        DropdownMenuItem(text = { Text("🙈 Masquer") }, onClick = {
            dismiss()
            vm.hideApp(id)
            Toast.makeText(ctx, "App masquée. Pour la retrouver : Studio → Accueil → Apps masquées", Toast.LENGTH_LONG).show()
        })
        DropdownMenuItem(text = { Text("ℹ️ Infos de l'app") }, onClick = { dismiss(); vm.apps.openAppInfo(app) })
        // Android refuse d'enlever les apps du système : inutile de le proposer.
        if (remember(id) { vm.apps.removable(app) }) DropdownMenuItem(text = { Text("🗑 Désinstaller") }, onClick = { dismiss(); vm.apps.uninstall(app) })
    }
    if (foldering) AddToFolderDialog(app, vm, design) { foldering = false }
    if (renaming) NameDialog(
        "Renommer", design.labelOf(app), onDismiss = { renaming = false }, placeholder = app.entry.label,
        other = "Nom d'origine" to { vm.rename(id, ""); renaming = false },
    ) { vm.rename(id, it); renaming = false }
}

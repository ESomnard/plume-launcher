package com.plume.launcher.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.NotificationCounts
import com.plume.launcher.data.SystemActions
import com.plume.launcher.data.ThemeCodec
import com.plume.launcher.engine.ColorUtils
import com.plume.launcher.engine.DockChoice
import com.plume.launcher.engine.Theme
import com.plume.launcher.engine.Themes
import com.plume.launcher.model.BadgeStyle
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.Gesture
import com.plume.launcher.model.GestureAction
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconColors
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import com.plume.launcher.ui.fx.OnResume
import java.time.LocalDate
import kotlin.math.roundToInt

private val SWATCHES = listOf(
    0xFFFF5C5C, 0xFFFF9F43, 0xFFFFD93D, 0xFF6BCB77, 0xFF2EC4B6, 0xFF4D96FF,
    0xFF7B5CFF, 0xFFC77DFF, 0xFFFF5CAA, 0xFFFFFFFF, 0xFFB0B0B8, 0xFF39FF14,
).map { it.toInt() }

/**
 * Le Studio : tout se règle à la main, en direct. Le panneau occupe le bas de
 * l'écran pour que l'accueil reste visible au-dessus et serve d'aperçu.
 */
@Composable
fun StudioPanel(
    vm: LauncherViewModel, design: LauncherDesign, tab: StudioTab, onTab: (StudioTab) -> Unit,
    openChat: () -> Unit, openGallery: () -> Unit, close: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var pickingAppWidget by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        BottomPanel(
            "Fermer le Studio", close,
            header = {
                Text("🎨 Studio", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f))
                if (vm.canUndoLook) TextButton(onClick = { vm.undoLook() }) { Text("Annuler") }
                TextButton(onClick = { resetting = true }) { Text("Tout en auto") }
                TextButton(onClick = close) { Text("OK") }
            },
        ) {
            // Les onglets restent en bas du panneau en mode une main, sous le pouce.
            if (!design.oneHanded) Tabs(tab, onTab)
            key(tab) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                    when (tab) {
                        StudioTab.THEMES -> ThemesTab(vm, design, openChat, close)
                        StudioTab.LOOK -> LookTab(vm, design, openGallery)
                        StudioTab.ICONS -> IconsTab(vm, design)
                        StudioTab.HOME -> HomeTab(vm, design)
                        StudioTab.WIDGETS -> WidgetsTab(vm, design) { pickingAppWidget = true }
                        StudioTab.BACKUP -> BackupTab(vm)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            if (design.oneHanded) Tabs(tab, onTab)
        }
        if (pickingAppWidget) {
            // Pendant une recherche, la liste prend toute la hauteur au-dessus du clavier.
            val typing by rememberKeyboardOpen()
            val grown by animateFloatAsState(if (typing) 1f else 0f, label = "widgets")
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            AppWidgetPicker(
                vm, onAdded = { vm.addAppWidgetToHome(it) },
                Modifier.align(Alignment.BottomCenter).imePadding().padding(top = statusBar * grown).fillMaxHeight(1f - PREVIEW_SHARE * (1f - grown))
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(cs.surface).navigationBarsPadding(),
                close = { pickingAppWidget = false },
            )
        }
    }
    CloseWithHome { resetting = false }
    if (resetting) AlertDialog(
        onDismissRequest = { resetting = false },
        title = { Text("Revenir au design automatique ?") },
        text = { Text("« Le look » : seulement les couleurs, le style et les tailles.\n\n« Tout » : aussi tes dossiers, tes apps rangées, masquées ou renommées, tes gestes et tes widgets d'applis.") },
        confirmButton = { TextButton(onClick = { vm.resetLook(); resetting = false }) { Text("Le look") } },
        dismissButton = {
            TextButton(onClick = { resetting = false }) { Text("Annuler") }
            TextButton(onClick = { vm.resetCustom(); resetting = false }) { Text("Tout", color = cs.error) }
        },
    )
}

@Composable
private fun Tabs(current: StudioTab, onSelect: (StudioTab) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    StudioTab.entries.forEach { t ->
        val on = t == current
        val cs = MaterialTheme.colorScheme
        // L'onglet ouvert est toujours entièrement visible, même ouvert depuis l'accueil.
        val view = remember { BringIntoViewRequester() }
        LaunchedEffect(on) { if (on) view.bringIntoView() }
        Text(
            t.label, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) cs.onPrimary else cs.onSurface,
            modifier = Modifier.bringIntoViewRequester(view).padding(vertical = 4.dp).clip(CircleShape).background(if (on) cs.primary else cs.onSurface.copy(alpha = 0.08f))
                .selectable(on, role = Role.Tab) { onSelect(t) }.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

// ------------------------------------------------------------------------------- Thèmes
@Composable
private fun ThemesTab(vm: LauncherViewModel, design: LauncherDesign, openChat: () -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var naming by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var deleted by remember { mutableStateOf<IndexedValue<Theme>?>(null) }
    Spacer(Modifier.height(8.dp))
    FilledTonalButton(onClick = openChat, modifier = Modifier.fillMaxWidth()) { Text("💬 Designer IA : décris ce que tu veux") }
    Section("Thèmes prêts", "Un look complet en un toucher. Tes apps et tes widgets ne bougent pas.")
    Strip { Themes.all.forEach { t -> ThemeCard(t) { vm.applyTheme(t) } } }

    Section("Mes thèmes", if (vm.themes.isEmpty()) "Enregistre ton look pour le retrouver ou l'envoyer à un ami" else null)
    if (vm.themes.isNotEmpty()) Strip {
        vm.themes.forEach { t ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ThemeCard(t) { vm.applyTheme(t) }
                Row {
                    IconButton(onClick = { ctx.shareText(ThemeCodec.share(t)) }) { Icon(PlumeIcons.Share, "Partager ${t.label}", tint = cs.primary) }
                    IconButton(onClick = { deleted = IndexedValue(vm.themes.indexOf(t), t); message = null; vm.deleteTheme(t) }) { Icon(PlumeIcons.Delete, "Supprimer ${t.label}", tint = cs.onSurfaceVariant) }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(onClick = { naming = true }, label = { Text("＋ Enregistrer mon look") }, enabled = design.layout != HomeLayout.FREE)
        AssistChip(
            onClick = {
                val t = ctx.clipboardText()?.let { vm.importTheme(it) }
                deleted = null
                message = if (t != null) "Thème « ${t.label} » ajouté et appliqué" else "Copie d'abord le message qui contient le thème, puis reviens ici."
            },
            label = { Text("Coller un thème") },
        )
    }
    message?.let { Text(it, fontSize = 13.sp, color = cs.primary) }
    deleted?.let { (at, t) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Thème « ${t.label} » supprimé", fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.restoreTheme(t, at); deleted = null }) { Text("Annuler") }
        }
    }

    Section("Style de launcher", "Inspirés des plus beaux setups de la communauté Android")
    Strip {
        HomeLayout.entries.forEach { l ->
            LayoutCard(l, design, selected = design.layout == l, recommended = design.recommendedLayout == l) {
                if (l == HomeLayout.FREE) { vm.startFreeMode(); close() } else vm.customize { it.copy(layout = l) }
            }
        }
    }
    if (naming) NameDialog("Nom du thème", "Mon thème", onDismiss = { naming = false }) { vm.saveTheme(it); naming = false; message = null; deleted = null }
}

private fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { startActivity(Intent.createChooser(send, null)) }
}

private fun Context.clipboardText(): String? = runCatching {
    getSystemService(android.content.ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
}.getOrNull()

// ------------------------------------------------------------------------------- Look
@Composable
private fun LookTab(vm: LauncherViewModel, design: LauncherDesign, openGallery: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val c = vm.custom
    Spacer(Modifier.height(8.dp))
    FilledTonalButton(onClick = openGallery, modifier = Modifier.fillMaxWidth()) { Text("🖼 Fond d'écran : ${design.wallpaper.label}") }

    Section("Couleur principale")
    Strip(10) {
        AutoChip(c.accent == null) { vm.customize { it.copy(accent = null) } }
        (design.photo?.palette.orEmpty() + SWATCHES).distinct().forEach { col ->
            val sel = c.accent == col
            Box(
                Modifier.size(40.dp).padding(if (sel) 0.dp else 3.dp).clip(CircleShape).background(Color(col))
                    .border(if (sel) 3.dp else 1.dp, if (sel) cs.onSurface else cs.onSurface.copy(alpha = 0.2f), CircleShape)
                    .selectable(sel, role = Role.RadioButton) { vm.customize { it.copy(accent = col) } }
                    .semantics { contentDescription = "Couleur ${ColorUtils.toHex(col)}" },
            )
        }
    }
    SliderSetting("Teinte sur mesure", ColorUtils.toHsv(design.accent)[0], 0f..359f) { h -> vm.customize { it.copy(accent = ColorUtils.fromHsv(h, 0.75f, 1f)) } }

    Section("Police")
    Chips(FontStyle.entries, design.font, { it.label }, auto = c.font == null, onAuto = { vm.customize { it.copy(font = null) } }) { f -> vm.customize { it.copy(font = f) } }

    Section("Horloge")
    Chips(ClockStyle.entries, design.clock, { it.label }, auto = c.clock == null, onAuto = { vm.customize { it.copy(clock = null) } }) { s -> vm.customize { it.copy(clock = s) } }
    SliderSetting("Taille : ${percent(design.clockScale)}", design.clockScale, 0.5f..1.6f) { v -> vm.customize { it.copy(clockSize = v) } }

    Section("Cartes")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Labeled("Opacité : " + (design.glass?.let(::percent) ?: "auto"), Modifier.weight(1f))
        AutoChip(c.glass == null) { vm.customize { it.copy(glass = null) } }
    }
    SliderSetting(null, design.cardOpacity, 0.05f..0.95f, "Opacité des cartes") { v -> vm.customize { it.copy(glass = v) } }
    SliderSetting("Arrondi : ${design.cornerRadius} dp", design.cornerRadius.toFloat(), 0f..40f) { v -> vm.customize { it.copy(corner = v.roundToInt()) } }

    Section(
        "Effets",
        when (design.effects) {
            EffectLevel.OFF -> "Rien ne bouge : c'est ce qui use le moins la batterie"
            EffectLevel.SUBTLE -> "Le fond s'endort 10 secondes après ton dernier toucher, pour ménager la batterie"
            EffectLevel.MAX -> "Fond toujours animé, étincelles sous le doigt, bordures qui tournent"
        },
    )
    Chips(EffectLevel.entries, design.effects, { it.label }) { e -> vm.customize { it.copy(effects = e) } }
}

// ------------------------------------------------------------------------------- Icônes
@Composable
private fun IconsTab(vm: LauncherViewModel, design: LauncherDesign) {
    val c = vm.custom
    Section("Forme")
    Chips(IconShape.entries, design.iconShape, { it.label }, auto = c.iconShape == null, onAuto = { vm.customize { it.copy(iconShape = null) } }) { s ->
        vm.customize { it.copy(iconShape = s) }
    }
    Section("Pack d'icônes", "Pour changer une seule icône : appui long sur l'app, puis « Changer l'icône »")
    IconPackPicker(vm)
    if (c.icons.isNotEmpty()) TextButton(onClick = { vm.resetIcons() }) { Text("Oublier les icônes choisies à la main (${c.icons.size})") }
    Section("Affichage")
    SliderSetting("Taille : ${percent(design.iconScale)}", design.iconScale, 0.6f..1.5f) { v -> vm.customize { it.copy(iconSize = v) } }
    SliderSetting("Colonnes : ${design.columns}", design.columns.toFloat(), 3f..7f, steps = 3) { v -> vm.customize { it.copy(columns = v.roundToInt()) } }
    Toggle("Afficher les noms", design.showLabels) { v -> vm.customize { it.copy(showLabels = v) } }

    Section("Couleurs")
    Chips(IconColors.entries, design.iconColors, { it.label }, auto = c.iconColors == null, onAuto = { vm.customize { it.copy(iconColors = null) } }) { v ->
        vm.customize { it.copy(iconColors = v) }
    }

    Section("Pastilles de notification", "Un point ou un nombre sur les apps qui ont des notifications")
    BadgeSettings(vm)
}

// ------------------------------------------------------------------------------- Accueil
@Composable
private fun HomeTab(vm: LauncherViewModel, design: LauncherDesign) {
    val cs = MaterialTheme.colorScheme
    val c = vm.custom
    Section("À une main", "Les apps, la recherche et les réglages descendent en bas de l'écran, sous ton pouce")
    Chips(listOf(true, false), design.oneHanded, { if (it) "Oui" else "Non" }, auto = c.oneHanded == null, onAuto = { vm.customize { it.copy(oneHanded = null) } }) { v ->
        vm.customize { it.copy(oneHanded = v) }
    }
    Labeled("Ma main")
    Chips(listOf(true, false), design.leftHanded, { if (it) "Gauche" else "Droite" }) { v -> vm.saveAnswers(vm.answers.copy(leftHanded = v)) }
    Toggle("Tourner avec le téléphone", c.rotates) { v -> vm.customize { it.copy(rotates = v) } }

    Section("Dock")
    Chips(DockStyle.entries, design.dock, { it.label }, auto = c.dock == null, onAuto = { vm.customize { it.copy(dock = null) } }) { s -> vm.customize { it.copy(dock = s) } }
    var pickingDock by remember { mutableStateOf(false) }
    if (design.dock != DockStyle.NONE) AssistChip(onClick = { pickingDock = true }, label = { Text("Choisir ses apps (${design.dockApps.size}/${DockChoice.MAX})") })
    if (pickingDock) {
        // Vidé puis validé : le dock redevient automatique.
        AppPickDialog("Apps du dock", vm, design, selected = design.dockApps, max = DockChoice.MAX, onDismiss = { pickingDock = false }) { vm.setDock(it); pickingDock = false }
    }

    Section("Tiroir d'apps")
    Toggle("En liste, pas en grille", c.drawer.asList) { v -> vm.customize { it.copy(drawer = it.drawer.copy(asList = v)) } }
    Toggle("Ouvrir le clavier tout de suite", c.drawer.keyboard) { v -> vm.customize { it.copy(drawer = it.drawer.copy(keyboard = v)) } }
    Toggle("Suggestions du moment", c.drawer.suggestions) { v -> vm.customize { it.copy(drawer = it.drawer.copy(suggestions = v)) } }
    ContactsToggle(vm)

    Section("Gestes", "Sur le fond de l'accueil")
    GestureSettings(vm, design)

    Section("Concentration", "Moins de tentations, sans rien bloquer")
    Toggle("Réseaux sociaux et jeux hors de l'accueil", vm.answers.focusMode) { v -> vm.saveAnswers(vm.answers.copy(focusMode = v)) }
    var pickingPaused by remember { mutableStateOf(false) }
    Text(
        "Pause : cinq secondes pour respirer avant d'ouvrir les apps de ton choix, avec le temps déjà passé dessus aujourd'hui.",
        fontSize = 13.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
    )
    AssistChip(onClick = { pickingPaused = true }, label = { Text(if (c.paused.isEmpty()) "Choisir les apps" else "Apps avec pause (${c.paused.size})") })
    if (pickingPaused) AppPickDialog("Faire une pause avant…", vm, design, selected = c.paused.toList(), onDismiss = { pickingPaused = false }) { ids ->
        vm.customize { it.copy(paused = ids.toSet()) }
        pickingPaused = false
    }

    Section("Apps", "Appui long sur une app ou un dossier : glisse pour déplacer, relâche pour le menu. Pose une app sur une autre pour créer un dossier.")
    if (c.homeManual || c.dockManual || c.pinned.isNotEmpty() || c.dockPinned.isNotEmpty()) {
        TextButton(onClick = { vm.autoArrange() }) { Text("Laisser Plume choisir les apps de l'accueil") }
    }
    if (c.renamed.isNotEmpty()) {
        TextButton(onClick = { vm.customize { it.copy(renamed = emptyMap()) } }) { Text("Rendre leurs noms d'origine aux apps") }
    }
    if (c.hidden.isNotEmpty()) {
        Text("Apps masquées", fontWeight = FontWeight.SemiBold, color = cs.onSurface, modifier = Modifier.padding(top = 6.dp))
        c.hidden.forEach { id ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(vm.byPackage[id]?.let { design.labelOf(it) } ?: id, color = cs.onSurface, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.hideApp(id, false) }) { Text("Afficher") }
            }
        }
    }
}

/** Android demande la permission la première fois. */
@Composable
private fun ContactsToggle(vm: LauncherViewModel) {
    fun set(on: Boolean) = vm.customize { it.copy(drawer = it.drawer.copy(contacts = on)) }
    var granted by rememberGranted(Manifest.permission.READ_CONTACTS)
    val ask = rememberPermissionAsk(vm, Manifest.permission.READ_CONTACTS) { ok -> granted = ok; if (ok) set(true) }
    Toggle("Trouver aussi mes contacts", vm.custom.drawer.contacts && granted, "En tapant leur nom dans la recherche. Rien ne quitte le téléphone.") { on ->
        if (on && !granted) ask() else set(on)
    }
}

@Composable
private fun GestureSettings(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    var accessibility by remember { mutableStateOf(SystemActions.accessibilityEnabled(ctx)) }
    OnResume { accessibility = SystemActions.accessibilityEnabled(ctx) }
    var picking by remember { mutableStateOf<Gesture?>(null) }
    Gesture.entries.forEach { g ->
        val action = vm.custom.actionFor(g)
        val app = vm.custom.gestureApps[g]?.let { vm.byPackage[it] }
        Labeled(g.label + if (action == GestureAction.APP && app != null) " → ${design.labelOf(app)}" else "")
        val actions = GestureAction.entries.filter { it != GestureAction.LOCK || SystemActions.canLock }
        Chips(actions, action, { it.label }) { a -> if (a == GestureAction.APP) picking = g else vm.setGesture(g, a) }
    }
    if (!accessibility && SystemActions.canLock && Gesture.entries.any { vm.custom.actionFor(it).needsAccessibility }) {
        TextButton(onClick = { vm.apps.safeStart(SystemActions.accessibilitySettings()) }) { Text("Activer Plume dans Accessibilité pour verrouiller l'écran") }
        RestrictedHint(vm)
    }
    picking?.let { g ->
        val current = listOfNotNull(vm.custom.gestureApps[g]?.takeIf { it in vm.byPackage })
        AppPickDialog("${g.label} : quelle app ?", vm, design, selected = current, max = 1, onDismiss = { picking = null }) { ids ->
            ids.firstOrNull()?.let { vm.setGesture(g, GestureAction.APP, it) }
            picking = null
        }
    }
}

// ------------------------------------------------------------------------------- Widgets
@Composable
private fun WidgetsTab(vm: LauncherViewModel, design: LauncherDesign, pickAppWidget: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    Section("Widgets de tes applis", "Les vrais widgets Android : Gmail, Spotify, Agenda…")
    OutlinedButton(onClick = pickAppWidget, modifier = Modifier.fillMaxWidth()) { Text("🔌 Ajouter un widget d'appli") }
    val placed = vm.custom.appWidgets
    placed.forEachIndexed { i, id ->
        key(id) {
            val label = remember { vm.appWidgets.info(id)?.loadLabel(ctx.packageManager) ?: "Widget n° $id" }
            val usual = remember { vm.appWidgets.defaultHeight(id) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = cs.onSurface, modifier = Modifier.weight(1f))
                if (placed.size > 1) {
                    Arrow("Monter $label", up = true, enabled = i > 0) { vm.moveAppWidget(id, -1) }
                    Arrow("Descendre $label", up = false, enabled = i < placed.lastIndex) { vm.moveAppWidget(id, 1) }
                }
                TextButton(onClick = { vm.removeAppWidgetFromHome(id) }) { Text("Retirer") }
            }
            SliderSetting("Hauteur", (vm.custom.appWidgetHeights[id] ?: usual).toFloat(), 60f..600f, "Hauteur de $label") { v -> vm.resizeAppWidget(id, v.roundToInt()) }
        }
    }
    if (design.layout == HomeLayout.FREE) {
        Text("En création libre, ajoute-les avec Ajouter → Widget d'appli pour les placer où tu veux.", fontSize = 12.sp, color = cs.onSurfaceVariant)
    }
    Section("Widgets Plume", "${WidgetType.entries.size} widgets aux couleurs de ton accueil")
    val only = design.layout.onlyWidgets
    if (!only.isNullOrEmpty()) Text(
        "Le style « ${design.layout.label} » n'affiche que : ${only.joinToString(" et ") { it.label.lowercase() }}.",
        fontSize = 13.sp, lineHeight = 17.sp, color = cs.primary, modifier = Modifier.padding(bottom = 6.dp),
    )
    val shown = design.widgets
    shown.forEach { w ->
        val place = shown.indexOf(w)
        val first = if (shown.first() == WidgetType.CLOCK) 1 else 0
        val arrows = @Composable {
            if (w != WidgetType.CLOCK && shown.size > first + 1) Row {
                Arrow("Monter ${w.label}", up = true, enabled = place > first) { vm.moveWidget(w, -1) }
                Arrow("Descendre ${w.label}", up = false, enabled = place < shown.lastIndex) { vm.moveWidget(w, 1) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (design.leftHanded) arrows()
            Box(Modifier.weight(1f)) {
                Toggle(w.label, true, if (w in vm.answers.widgets) w.description else "Ajouté par Plume, selon ton utilisation") { vm.showWidget(w, false) }
            }
            if (!design.leftHanded) arrows()
        }
    }
    WidgetType.entries.filter { it !in shown }.forEach { w -> Toggle(w.label, false, w.description) { vm.showWidget(w, true) } }
}

@Composable
private fun Arrow(label: String, up: Boolean, enabled: Boolean, onClick: () -> Unit) = IconButton(onClick, Modifier.size(44.dp), enabled) {
    val tint = MaterialTheme.colorScheme.onSurface
    Icon(PlumeIcons.Up, label, Modifier.graphicsLayer { rotationZ = if (up) 0f else 180f }, tint = if (enabled) tint else tint.copy(alpha = 0.25f))
}

// ------------------------------------------------------------------------------- Sauvegarde
/** Une sauvegarde est un zip ; certains gestionnaires de fichiers n'en savent pas plus que « des octets ». */
internal val BACKUP_TYPES = arrayOf("application/zip", "application/octet-stream")

@Composable
private fun BackupTab(vm: LauncherViewModel) {
    val cs = MaterialTheme.colorScheme
    var restoring by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.exportTo(it) } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importFrom(it) } }
    Section("Sauvegarde complète", "Réglages, thèmes, dossiers, création libre, icônes et photo de fond dans un seul fichier. Ta clé Claude n'y est jamais.")
    Button(onClick = { runCatching { save.launch("plume-${LocalDate.now()}.zip") } }, modifier = Modifier.fillMaxWidth()) { Text("💾 Enregistrer dans un fichier") }
    OutlinedButton(onClick = { restoring = true }, modifier = Modifier.fillMaxWidth()) { Text("↩️ Restaurer une sauvegarde") }
    vm.backupMessage?.let { Text(it, color = cs.primary, modifier = Modifier.padding(top = 8.dp)) }
    CloseWithHome { restoring = false }
    if (restoring) AlertDialog(
        onDismissRequest = { restoring = false },
        title = { Text("Restaurer une sauvegarde ?") },
        text = { Text("Ton accueil actuel sera remplacé par celui du fichier que tu vas choisir.") },
        confirmButton = { TextButton(onClick = { restoring = false; runCatching { open.launch(BACKUP_TYPES) } }) { Text("Choisir le fichier") } },
        dismissButton = { TextButton(onClick = { restoring = false }) { Text("Annuler") } },
    )
}

@Composable
private fun BadgeSettings(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(NotificationCounts.isEnabled(ctx)) }
    OnResume { enabled = NotificationCounts.isEnabled(ctx) }
    Chips(BadgeStyle.entries, vm.custom.badges, { it.label }) { b -> vm.customize { it.copy(badges = b) } }
    if (!enabled && vm.custom.badges != BadgeStyle.OFF) {
        TextButton(onClick = { vm.apps.safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text("Autoriser l'accès aux notifications (seul le nombre est lu)")
        }
        RestrictedHint(vm)
    }
}

/** Appli installée hors du Play Store : comment débloquer l'autorisation si Android la grise. */
@Composable
private fun RestrictedHint(vm: LauncherViewModel) {
    val hint = SystemActions.restrictedHint ?: return
    val ctx = LocalContext.current
    Text(
        hint, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Ouvrir les infos de Plume") { vm.apps.safeStart(SystemActions.appInfo(ctx)) }.padding(8.dp),
    )
}

/** Choix du pack d'icônes parmi ceux installés (format ADW / Nova). */
@Composable
private fun IconPackPicker(vm: LauncherViewModel) {
    LaunchedEffect(Unit) { vm.loadIconPacks() }
    val packs = vm.installedPacks
    val current = vm.custom.iconPack
    Strip(8) {
        FilterChip(selected = current == null, onClick = { vm.setIconPack(null) }, label = { Text("D'origine") })
        packs.forEach { p ->
            FilterChip(selected = current == p.packageName, onClick = { vm.setIconPack(p.packageName) }, label = { Text(p.label) })
        }
        // Pack choisi puis désinstallé : on le montre pour pouvoir revenir à l'origine.
        if (current != null && packs.none { it.packageName == current }) {
            FilterChip(selected = true, onClick = { vm.setIconPack(null) }, label = { Text("Pack absent") })
        }
        AssistChip(
            onClick = { findIconPacks(vm) },
            label = { Text(if (packs.isEmpty()) "Trouver des packs" else "＋ Autres packs") },
        )
    }
}

// ------------------------------------------------------------------------------- Briques communes
@Composable
private fun Section(title: String, sub: String? = null) {
    Spacer(Modifier.height(18.dp))
    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
    if (sub != null) Text(sub, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
}

/** Rangée qui défile de côté. */
@Composable
private fun Strip(gap: Int = 12, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(gap.dp), verticalAlignment = Alignment.CenterVertically, content = content,
)

private fun percent(part: Float) = "${(part * 100).roundToInt()} %"

@Composable
private fun Labeled(text: String, modifier: Modifier = Modifier) =
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(top = 4.dp))

@Composable
private fun SliderSetting(
    label: String?, value: Float, range: ClosedFloatingPointRange<Float>, description: String = label.orEmpty(), steps: Int = 0, onChange: (Float) -> Unit,
) {
    if (label != null) Labeled(label)
    Slider(value.coerceIn(range), onChange, valueRange = range, steps = steps, modifier = Modifier.semantics { contentDescription = description })
}

/** Réglage oui/non : toute la ligne se touche. */
@Composable
fun Toggle(label: String, value: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(value, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = cs.onSurface)
            if (sub != null) Text(sub, fontSize = 12.sp, lineHeight = 15.sp, color = cs.onSurfaceVariant)
        }
        Switch(value, onCheckedChange = null)
    }
}

@Composable
private fun AutoChip(selected: Boolean, onClick: () -> Unit) = FilterChip(selected = selected, onClick = onClick, label = { Text("Auto") })

@Composable
private fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, auto: Boolean? = null, onAuto: () -> Unit = {}, onSelect: (T) -> Unit) = Strip(8) {
    if (auto != null) AutoChip(auto, onAuto)
    options.forEach { o -> FilterChip(selected = (auto != true) && o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) }) }
}

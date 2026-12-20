package com.plume.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.engine.ColorUtils
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import kotlin.math.cos
import kotlin.math.sin

private val SWATCHES = listOf(
    0xFFFF5C5C, 0xFFFF9F43, 0xFFFFD93D, 0xFF6BCB77, 0xFF2EC4B6, 0xFF4D96FF,
    0xFF7B5CFF, 0xFFC77DFF, 0xFFFF5CAA, 0xFFFFFFFF, 0xFFB0B0B8, 0xFF39FF14,
).map { it.toInt() }

/**
 * Le Studio : tout se règle à la main, en direct. Le panneau occupe le bas de
 * l'écran pour que l'accueil reste visible au-dessus et serve d'aperçu.
 */
@Composable
fun StudioPanel(vm: LauncherViewModel, design: LauncherDesign, openChat: () -> Unit = {}, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val c = vm.custom
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val aspect = conf.screenHeightDp.toFloat() / conf.screenWidthDp.coerceAtLeast(1)
    var pickingAppWidget by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        // Zone transparente en haut : on voit l'accueil changer. Un toucher ferme le Studio.
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.40f).clickable(onClick = close))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.60f)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(cs.surface)
                .navigationBarsPadding()
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🎨 Studio", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.resetCustom() }) { Text("Tout en auto") }
                TextButton(onClick = close) { Text("OK") }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                androidx.compose.material3.FilledTonalButton(onClick = openChat, modifier = Modifier.fillMaxWidth()) {
                    Text("💬 Designer IA : décris ce que tu veux, il le crée")
                }
                androidx.compose.material3.Button(
                    onClick = { vm.startFreeMode(aspect); close() },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text("✨ Création libre : dessine ton propre accueil") }
                Section("Style de launcher", "Inspirés des plus beaux setups de la communauté Android")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HomeLayout.entries.forEach { l ->
                        LayoutCard(l, design, selected = design.layout == l, recommended = design.recommendedLayout == l) {
                            if (l == HomeLayout.FREE) { vm.startFreeMode(aspect); close() } else vm.customize { it.copy(layout = l) }
                        }
                    }
                }

                Section("Couleur principale")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AutoChip(c.accent == null) { vm.customize { it.copy(accent = null) } }
                    (design.photo?.palette.orEmpty() + SWATCHES).distinct().forEach { col ->
                        val sel = c.accent == col
                        Box(
                            Modifier.size(if (sel) 40.dp else 34.dp).clip(CircleShape).background(Color(col))
                                .border(if (sel) 3.dp else 1.dp, if (sel) cs.onSurface else cs.onSurface.copy(alpha = 0.2f), CircleShape)
                                .clickable { vm.customize { it.copy(accent = col) } }
                        )
                    }
                }
                Text("Teinte sur mesure", fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Slider(
                    value = ColorUtils.toHsv(design.accent)[0],
                    onValueChange = { h -> vm.customize { it.copy(accent = ColorUtils.fromHsv(h, 0.75f, 1f)) } },
                    valueRange = 0f..359f,
                )

                Section("Police")
                Chips(FontStyle.entries, design.font, { it.label }, auto = c.font == null, onAuto = { vm.customize { it.copy(font = null) } }) { f ->
                    vm.customize { it.copy(font = f) }
                }

                Section("Icônes")
                Chips(IconShape.entries, design.iconShape, { it.label }, auto = c.iconShape == null, onAuto = { vm.customize { it.copy(iconShape = null) } }) { s ->
                    vm.customize { it.copy(iconShape = s) }
                }
                IconPackPicker(vm)
                Labeled("Taille : ${(design.iconScale * 100).toInt()} %")
                Slider(design.iconScale, { v -> vm.customize { it.copy(iconSize = v) } }, valueRange = 0.6f..1.5f)
                Toggle("Afficher les noms", design.showLabels) { v -> vm.customize { it.copy(showLabels = v) } }
                Toggle("Icônes monochromes", design.monochrome) { v -> vm.customize { it.copy(monochrome = v) } }
                Labeled("Colonnes : ${design.columns}")
                Slider(design.columns.toFloat(), { v -> vm.customize { it.copy(columns = v.toInt()) } }, valueRange = 3f..7f, steps = 3)

                Section("Horloge")
                Chips(ClockStyle.entries, design.clock, { it.label }, auto = c.clock == null, onAuto = { vm.customize { it.copy(clock = null) } }) { s ->
                    vm.customize { it.copy(clock = s) }
                }
                Labeled("Taille : ${(design.clockScale * 100).toInt()} %")
                Slider(design.clockScale, { v -> vm.customize { it.copy(clockSize = v) } }, valueRange = 0.5f..1.6f)

                Section("Dock")
                Chips(DockStyle.entries, design.dock, { it.label }, auto = c.dock == null, onAuto = { vm.customize { it.copy(dock = null) } }) { s ->
                    vm.customize { it.copy(dock = s) }
                }

                Section("Cartes")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Labeled("Opacité : " + (design.glass?.let { "${(it * 100).toInt()} %" } ?: "auto"), Modifier.weight(1f))
                    AutoChip(c.glass == null) { vm.customize { it.copy(glass = null) } }
                }
                Slider(design.glass ?: 0.42f, { v -> vm.customize { it.copy(glass = v) } }, valueRange = 0.05f..0.95f)
                Labeled("Arrondi : ${design.cornerRadius} dp")
                Slider(design.cornerRadius.toFloat(), { v -> vm.customize { it.copy(corner = v.toInt()) } }, valueRange = 0f..40f)

                Section("Effets")
                Chips(EffectLevel.entries, design.effects, { it.label }) { e -> vm.customize { it.copy(effects = e) } }

                Section("Widgets Plume", "${WidgetType.entries.size} widgets dessinés par Plume, à activer ou non")
                WidgetType.entries.forEach { w ->
                    Toggle(w.label, w in vm.answers.widgets) { on ->
                        vm.saveAnswers(vm.answers.copy(widgets = if (on) vm.answers.widgets + w else vm.answers.widgets - w))
                    }
                }

                Section("Widgets de tes applis", "Les vrais widgets Android : Gmail, Spotify, Météo, Agenda…")
                androidx.compose.material3.OutlinedButton(onClick = { pickingAppWidget = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("🔌 Ajouter un widget d'appli")
                }
                c.appWidgets.forEach { id ->
                    val info = androidx.compose.runtime.remember(id) { vm.appWidgets.info(id) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(info?.loadLabel(androidx.compose.ui.platform.LocalContext.current.packageManager) ?: "Widget #$id", color = cs.onSurface, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.removeAppWidgetFromHome(id) }) { Text("Retirer") }
                    }
                }
                if (design.layout == HomeLayout.FREE) {
                    Text("En création libre, ajoute-les avec ＋ → Widget d'appli pour les placer où tu veux.", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }

                Section("Pastilles de notification", "Un point ou un nombre sur les apps qui ont des notifications")
                BadgeSettings(vm)

                Section("Gestes", "Sur le fond de l'accueil")
                GestureSettings(vm)

                Section("Apps", "Appui long sur une app : raccourcis, ranger dans un dossier, épingler, mettre au dock, renommer, masquer")
                if (c.folders.isNotEmpty()) {
                    Text("${c.folders.size} dossier(s) : appui long sur un dossier pour le renommer ou le défaire.", fontSize = 12.sp, color = cs.onSurfaceVariant)
                }
                if (c.pinned.isNotEmpty() || c.dockPinned.isNotEmpty()) {
                    TextButton(onClick = { vm.customize { it.copy(pinned = emptyList(), dockPinned = emptyList()) } }) {
                        Text("Revenir au choix automatique des apps")
                    }
                }
                if (c.hidden.isNotEmpty()) {
                    Text("Apps masquées", fontWeight = FontWeight.SemiBold, color = cs.onSurface, modifier = Modifier.padding(top = 6.dp))
                    val all = vm.installed.associateBy { it.entry.packageName }
                    c.hidden.forEach { pkg ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(all[pkg]?.entry?.label ?: pkg, color = cs.onSurface, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.hideApp(pkg, false) }) { Text("Afficher") }
                        }
                    }
                }
                if (c.renamed.isNotEmpty()) {
                    TextButton(onClick = { vm.customize { it.copy(renamed = emptyMap()) } }) { Text("Rendre leurs noms d'origine aux apps") }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        if (pickingAppWidget) {
            Box(Modifier.align(Alignment.BottomCenter)) {
                AppWidgetPicker(vm, onAdded = { vm.addAppWidgetToHome(it) }, close = { pickingAppWidget = false })
            }
        }
    }
}

/** Rafraîchit une vérification de permission à chaque retour sur l'écran. */
@Composable
private fun rememberOnResume(check: () -> Boolean): Boolean {
    var value by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(check()) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) value = check() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return value
}

@Composable
private fun BadgeSettings(vm: LauncherViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val enabled = rememberOnResume { com.plume.launcher.data.NotificationCounts.isEnabled(ctx) }
    Chips(com.plume.launcher.model.BadgeStyle.entries, vm.custom.badges, { it.label }) { b -> vm.customize { it.copy(badges = b) } }
    if (!enabled && vm.custom.badges != com.plume.launcher.model.BadgeStyle.OFF) {
        TextButton(onClick = { vm.apps.safeStart(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text("Autoriser l'accès aux notifications (seul le nombre est lu)")
        }
    }
}

@Composable
private fun GestureSettings(vm: LauncherViewModel) {
    val cs = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val accessibility = rememberOnResume { com.plume.launcher.data.SystemActions.accessibilityEnabled(ctx) }
    var picking by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.plume.launcher.model.Gesture?>(null) }
    com.plume.launcher.model.Gesture.entries.forEach { g ->
        val action = vm.custom.actionFor(g)
        val app = vm.custom.gestureApps[g]?.let { vm.byPackage[it] }
        Labeled(g.label + if (action == com.plume.launcher.model.GestureAction.APP && app != null) " → ${app.entry.label}" else "")
        Chips(com.plume.launcher.model.GestureAction.entries, action, { it.label }) { a ->
            if (a == com.plume.launcher.model.GestureAction.APP) picking = g else vm.setGesture(g, a)
        }
    }
    val usesAccessibility = com.plume.launcher.model.Gesture.entries.any { vm.custom.actionFor(it).needsAccessibility }
    if (usesAccessibility && !accessibility) {
        TextButton(onClick = { vm.apps.safeStart(com.plume.launcher.data.SystemActions.accessibilitySettings()) }) {
            Text("Activer Plume dans Accessibilité pour verrouiller l'écran")
        }
    }
    picking?.let { g ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text("${g.label} : quelle app ?") },
            text = {
                Column(Modifier.height(420.dp).verticalScroll(rememberScrollState())) {
                    vm.installed.filter { it.entry.packageName !in vm.custom.hidden }.forEach { a ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .clickable { vm.setGesture(g, com.plume.launcher.model.GestureAction.APP, a.entry.packageName); picking = null }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.foundation.Image(a.icon, null, Modifier.size(32.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(a.entry.label, color = cs.onSurface)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = null }) { Text("Annuler") } },
        )
    }
}

/** Choix du pack d'icônes parmi ceux installés (format ADW / Nova). */
@Composable
private fun IconPackPicker(vm: LauncherViewModel) {
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadIconPacks() }
    val packs = vm.installedPacks
    val current = vm.custom.iconPack
    Labeled("Pack d'icônes")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = current == null, onClick = { vm.setIconPack(null) }, label = { Text("D'origine") })
        packs.forEach { p ->
            FilterChip(selected = current == p.packageName, onClick = { vm.setIconPack(p.packageName) }, label = { Text(p.label) })
        }
        // Pack choisi puis désinstallé : on le montre pour pouvoir revenir à l'origine.
        if (current != null && packs.none { it.packageName == current }) {
            FilterChip(selected = true, onClick = { vm.setIconPack(null) }, label = { Text("Pack absent") })
        }
        androidx.compose.material3.AssistChip(
            onClick = {
                vm.apps.safeStart(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=icon%20pack&c=apps")))
            },
            label = { Text(if (packs.isEmpty()) "Trouver des packs" else "＋ Autres packs") },
        )
    }
}

@Composable
private fun Section(title: String, sub: String? = null) {
    Spacer(Modifier.height(18.dp))
    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
    if (sub != null) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Labeled(text: String, modifier: Modifier = Modifier) =
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(top = 4.dp))

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(value, onChange)
    }
}

@Composable
private fun AutoChip(selected: Boolean, onClick: () -> Unit) =
    FilterChip(selected = selected, onClick = onClick, label = { Text("Auto") })

@Composable
private fun <T> Chips(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    auto: Boolean? = null,
    onAuto: () -> Unit = {},
    onSelect: (T) -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (auto != null) AutoChip(auto, onAuto)
        options.forEach { o -> FilterChip(selected = (auto != true) && o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) }) }
    }
}

/** Carte d'un style de launcher avec un aperçu dessiné en miniature. */
@Composable
fun LayoutCard(layout: HomeLayout, design: LauncherDesign, selected: Boolean, recommended: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val accent = when (layout) {
        HomeLayout.DOTS -> Color(0xFFD71921)
        HomeLayout.TERMINAL -> Color(0xFF39FF14)
        else -> Color(design.accent)
    }
    Column(Modifier.width(112.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(18.dp))
                .border(if (selected) 3.dp else 1.dp, if (selected) accent else cs.onSurface.copy(alpha = 0.15f), RoundedCornerShape(18.dp))
        ) {
            Canvas(Modifier.fillMaxSize()) { drawPreview(layout, accent, design.palette.map { Color(it) }) }
            if (recommended) {
                Text(
                    "★", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(CircleShape)
                        .background(Color(0xFFFFD36E)).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
        Text(layout.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = cs.onSurface, modifier = Modifier.padding(top = 6.dp))
        Text("façon ${layout.inspiration}", fontSize = 10.sp, lineHeight = 12.sp, color = cs.onSurfaceVariant, maxLines = 2)
    }
}

private fun DrawScope.drawPreview(layout: HomeLayout, accent: Color, palette: List<Color>) {
    val w = size.width
    val h = size.height
    val white = Color.White
    fun rr(x: Float, y: Float, ww: Float, hh: Float, c: Color, r: Float = 8f) =
        drawRoundRect(c, Offset(x * w, y * h), Size(ww * w, hh * h), CornerRadius(r, r))
    val bg = when (layout) {
        HomeLayout.TERMINAL -> listOf(Color(0xFF020602), Color(0xFF071207))
        HomeLayout.DOTS -> listOf(Color(0xFF0A0A0A), Color(0xFF151515))
        HomeLayout.TEXT -> listOf(Color(0xFF101014), Color(0xFF1A1A22))
        else -> listOf(palette.first().copy(alpha = 0.55f).compositeOver(Color(0xFF15151C)), Color(0xFF0E0E14))
    }
    drawRect(Brush.verticalGradient(bg))
    when (layout) {
        HomeLayout.GLASS -> {
            rr(0.45f, 0.08f, 0.45f, 0.1f, accent.copy(alpha = 0.9f))
            rr(0.08f, 0.24f, 0.84f, 0.16f, white.copy(alpha = 0.16f), 14f)
            rr(0.08f, 0.43f, 0.84f, 0.1f, white.copy(alpha = 0.16f), 14f)
            for (r in 0..1) for (c in 0..3) drawCircle(palette[(r + c) % palette.size], w * 0.07f, Offset(w * (0.18f + c * 0.21f), h * (0.62f + r * 0.1f)))
            rr(0.06f, 0.86f, 0.88f, 0.09f, white.copy(alpha = 0.2f), 18f)
        }
        HomeLayout.LIST -> {
            rr(0.08f, 0.07f, 0.6f, 0.14f, white)
            for (i in 0..5) {
                drawCircle(palette[i % palette.size], w * 0.055f, Offset(w * 0.15f, h * (0.33f + i * 0.1f)))
                rr(0.27f, 0.31f + i * 0.1f, 0.5f - (i % 3) * 0.08f, 0.04f, white.copy(alpha = 0.85f), 4f)
            }
        }
        HomeLayout.TEXT -> {
            rr(0.08f, 0.08f, 0.35f, 0.06f, white.copy(alpha = 0.8f), 4f)
            for (i in 0..6) rr(0.08f, 0.3f + i * 0.09f, 0.35f + (i * 37 % 30) / 100f, 0.035f, white.copy(alpha = 0.75f), 4f)
        }
        HomeLayout.DOTS -> {
            for (r in 0 until 5) for (c in 0 until 14) {
                val lit = (c + r * 3) % 4 != 0 && c != 6
                drawCircle(if (c == 6 && (r == 1 || r == 3)) accent else white.copy(alpha = if (lit) 0.9f else 0.1f), 2.6f, Offset(w * (0.1f + c * 0.06f), h * (0.1f + r * 0.03f)))
            }
            for (i in 0..1) drawRoundRect(white.copy(alpha = 0.6f), Offset(w * 0.08f, h * (0.3f + i * 0.17f)), Size(w * 0.84f, h * 0.13f), CornerRadius(14f),
                style = Stroke(2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2f, 6f))))
            for (c in 0..3) drawCircle(white.copy(alpha = 0.85f), w * 0.07f, Offset(w * (0.18f + c * 0.21f), h * 0.72f))
            drawCircle(accent, 4f, Offset(w * 0.85f, h * 0.9f))
        }
        HomeLayout.TERMINAL -> {
            val g = Color(0xFF39FF14)
            rr(0.07f, 0.07f, 0.55f, 0.03f, g.copy(alpha = 0.5f), 2f)
            rr(0.07f, 0.14f, 0.5f, 0.09f, g, 3f)
            for (i in 0..6) rr(0.07f, 0.32f + i * 0.07f, 0.3f + (i * 23 % 40) / 100f, 0.03f, g.copy(alpha = 0.85f), 2f)
            rr(0.07f, 0.84f, 0.08f, 0.04f, g, 1f)
        }
        HomeLayout.BENTO -> {
            rr(0.06f, 0.06f, 0.88f, 0.2f, white.copy(alpha = 0.2f), 16f)
            rr(0.06f, 0.29f, 0.42f, 0.2f, accent.copy(alpha = 0.6f), 16f)
            rr(0.52f, 0.29f, 0.42f, 0.2f, white.copy(alpha = 0.2f), 16f)
            rr(0.06f, 0.52f, 0.88f, 0.24f, white.copy(alpha = 0.14f), 16f)
            for (c in 0..3) drawCircle(palette[c % palette.size], w * 0.06f, Offset(w * (0.2f + c * 0.2f), h * 0.64f))
            rr(0.25f, 0.85f, 0.5f, 0.08f, white.copy(alpha = 0.25f), 30f)
        }
        HomeLayout.TILES -> {
            val colors = listOf(Color(0xFF00A4EF), Color(0xFFF25022), Color(0xFF7FBA00), Color(0xFFFFB900), Color(0xFF8E44AD), accent)
            rr(0.08f, 0.06f, 0.3f, 0.05f, white.copy(alpha = 0.8f), 3f)
            var k = 0
            for (r in 0..3) {
                var x = 0.06f
                val spans = if (r % 2 == 0) listOf(2, 1, 1) else listOf(1, 1, 2)
                spans.forEach { s ->
                    val ww = s * 0.21f + (s - 1) * 0.01f
                    rr(x, 0.16f + r * 0.2f, ww, 0.19f, colors[k++ % colors.size], 3f)
                    x += ww + 0.01f
                }
            }
        }
        HomeLayout.FREE -> {
            rr(0.1f, 0.08f, 0.5f, 0.1f, accent)
            drawCircle(palette.getOrElse(1) { white }.copy(alpha = 0.7f), w * 0.22f, Offset(w * 0.7f, h * 0.38f))
            rotate(-14f, Offset(w * 0.3f, h * 0.55f)) { rr(0.12f, 0.48f, 0.4f, 0.12f, white.copy(alpha = 0.3f), 12f) }
            for (i in 0..2) drawCircle(palette[i % palette.size], w * 0.07f, Offset(w * (0.22f + i * 0.27f), h * (0.75f - i * 0.04f)))
            drawLine(white, Offset(w * 0.78f, h * 0.84f), Offset(w * 0.92f, h * 0.84f), 4f)
            drawLine(white, Offset(w * 0.85f, h * 0.77f), Offset(w * 0.85f, h * 0.91f), 4f)
        }
        HomeLayout.ORBIT -> {
            val c = Offset(w / 2, h * 0.45f)
            drawCircle(white.copy(alpha = 0.3f), w * 0.38f, c, style = Stroke(1.5f))
            drawCircle(white.copy(alpha = 0.15f), w * 0.2f, c)
            drawLine(white, c, c + Offset(0f, -w * 0.13f), 3f)
            drawLine(accent, c, c + Offset(w * 0.1f, w * 0.05f), 2f)
            for (i in 0 until 8) {
                val a = i / 8f * 2 * Math.PI.toFloat()
                drawCircle(palette[i % palette.size], w * 0.06f, c + Offset(cos(a), sin(a)) * (w * 0.38f))
            }
            rr(0.06f, 0.86f, 0.88f, 0.09f, white.copy(alpha = 0.2f), 18f)
        }
    }
}

private fun Color.compositeOver(bg: Color): Color = Color(
    red = red * alpha + bg.red * (1 - alpha),
    green = green * alpha + bg.green * (1 - alpha),
    blue = blue * alpha + bg.blue * (1 - alpha),
)

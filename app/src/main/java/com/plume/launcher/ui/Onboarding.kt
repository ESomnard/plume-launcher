package com.plume.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.engine.AppSearch
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.engine.DockChoice
import com.plume.launcher.model.Answers
import com.plume.launcher.model.Density
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.Interest
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.Style
import com.plume.launcher.model.ThemeMode
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.WidgetType
import com.plume.launcher.ui.fx.LiveWallpaper
import com.plume.launcher.ui.fx.TouchState
import com.plume.launcher.ui.fx.rememberMotion
import com.plume.launcher.ui.fx.touchFx

private const val STEPS = 10

/** Questionnaire d'accueil : pose des questions pour adapter le launcher. */
@Composable
fun Onboarding(vm: LauncherViewModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var a by vm::draft
    // Retour : l'étape d'avant ; à la première, un questionnaire refait est abandonné.
    BackHandler(enabled = step > 0 || vm.canCancelOnboarding) { if (step > 0) step-- else vm.cancelOnboarding() }

    val screen = LocalConfiguration.current
    // Aperçu en direct : le design se recalcule à chaque réponse.
    val night = isSystemInDarkTheme()
    val preview = remember(a, vm.installed, vm.usage, vm.photoAnalysis, vm.custom, screen.screenHeightDp, night, vm.wallpaperDark) {
        val design = DesignEngine.build(a, vm.installed.map { it.entry }, vm.usage, vm.photoAnalysis, vm.custom, screen.screenHeightDp)
        DesignEngine.onPhoneWallpaper(design, night, vm.wallpaperDark)
    }

    vm.ink = inkOn(preview)
    PlumeTheme(preview) {
        val cs = MaterialTheme.colorScheme
        val motion = rememberMotion()
        val touch = remember { TouchState() }
        val fxColors = preview.palette.map { Color(it) }
        // Le fond animé choisi est visible pendant tout le questionnaire.
        LiveWallpaper(preview.wallpaper, Modifier.fillMaxSize(), motion.time, motion.tilt, touch, LocalDensity.current.density, vm.photo, preview.photo)
        Column(
            Modifier
                .fillMaxSize()
                .background(cs.background.copy(alpha = if (preview.wallpaper == WallpaperStyle.SYSTEM) 0.85f else 0.55f))
                .touchFx(motion, touch, fxColors)
                .safeDrawingPadding()
                .padding(20.dp)
        ) {
            LinearProgressIndicator(
                progress = { (step + 1) / STEPS.toFloat() },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)),
            )
            Spacer(Modifier.height(24.dp))
            AnimatedContent(
                targetState = step,
                transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "step",
            ) { s ->
                if (s == 4) WallpaperGallery(
                    preview.wallpaper, preview.recommendedWallpaper, Modifier.fillMaxSize(),
                    photo = vm.photo, importing = vm.importingPhoto,
                    onPhoto = { uri -> vm.importPhoto(uri, persist = false) { a = a.copy(wallpaper = WallpaperStyle.PHOTO) } },
                    header = {
                        Column {
                            Title(
                                "Choisis ton fond d'écran",
                                "Ils sont animés et tout le design s'adapte à celui que tu choisis. ★ = mon conseil d'après ton profil. Touche l'écran, incline ton téléphone…",
                            )
                        }
                    },
                ) { a = a.copy(wallpaper = it) }
                else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    when (s) {
                        0 -> {
                            StepName(a, { a = it }) { step++ }
                            if (!vm.canCancelOnboarding) Restore(vm)
                        }
                        1 -> StepInterests(a) { a = it }
                        2 -> StepStyle(a) { a = it }
                        3 -> StepTheme(a) { a = it }
                        5 -> {
                            Title(
                                "Ton style de launcher",
                                "Inspirés des setups préférés de la communauté. ★ = mon conseil. Tu pourras tout modifier ensuite dans le Studio (appui long sur l'accueil).",
                            )
                            HomeLayout.entries.chunked(2).forEach { pair ->
                                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    pair.forEach { l ->
                                        LayoutCard(l, preview, preview.layout == l, preview.recommendedLayout == l) {
                                            vm.customize { it.copy(layout = l) }
                                        }
                                    }
                                }
                            }
                        }
                        6 -> StepLayout(a) { a = it }
                        7 -> StepWidgets(a) { a = it }
                        8 -> StepPermission(vm)
                        else -> StepResult(vm, preview)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { step-- }) { Text("Retour") }
                else if (vm.canCancelOnboarding) TextButton(onClick = { vm.cancelOnboarding() }) { Text("Annuler") }
                Spacer(Modifier.weight(1f))
                if (step < STEPS - 1) {
                    Button(onClick = { step++ }) { Text(if (step == 8 && !vm.hasUsagePermission) "Passer" else "Suivant") }
                } else {
                    Button(
                        onClick = {
                            vm.saveAnswers(a)
                            // Création libre : on part d'un exemple à modifier, pas d'un écran vide.
                            if (preview.layout == HomeLayout.FREE) {
                                vm.screenAspect = screen.screenHeightDp.toFloat() / screen.screenWidthDp.coerceAtLeast(1)
                                vm.startFreeMode()
                            }
                        },
                        enabled = !vm.loading,
                    ) { Text("Créer mon accueil") }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String, sub: String? = null) {
    Text(text, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    if (sub != null) {
        Spacer(Modifier.height(8.dp))
        Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun Choice(label: String, selected: Boolean, description: String? = null, several: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    // TalkBack annonce ce qui est choisi, et si on peut en choisir plusieurs.
    val touch = if (several) Modifier.toggleable(selected, role = Role.Checkbox) { onClick() } else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) cs.primary.copy(alpha = 0.22f) else cs.surfaceVariant.copy(alpha = 0.6f))
            .border(2.dp, if (selected) cs.primary else Color.Transparent, RoundedCornerShape(16.dp))
            .then(touch)
            .padding(16.dp)
    ) {
        Text(label, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
        if (description != null) Text(description, fontSize = 13.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun StepName(a: Answers, set: (Answers) -> Unit, next: () -> Unit) {
    val focus = LocalFocusManager.current
    Title("Bienvenue sur Plume 🪶", "Je vais te poser quelques questions pour créer un accueil qui te ressemble.")
    Text("Comment veux-tu que je t'appelle ?", color = MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = a.name,
        onValueChange = { set(a.copy(name = it.take(24))) },
        placeholder = { Text("Ton prénom") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { focus.clearFocus(); next() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Téléphone neuf ou réinitialisé : retrouver son accueil sans répondre aux questions. */
@Composable
private fun Restore(vm: LauncherViewModel) {
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importFrom(it) } }
    Spacer(Modifier.height(24.dp))
    Text("Tu avais déjà Plume ?", color = MaterialTheme.colorScheme.onSurface)
    TextButton(onClick = { runCatching { open.launch(BACKUP_TYPES) } }) { Text("↩️ Restaurer une sauvegarde") }
    vm.backupMessage?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun StepInterests(a: Answers, set: (Answers) -> Unit) {
    Title("Tu utilises ton téléphone surtout pour…", "Choisis tout ce qui te correspond.")
    Interest.entries.forEach { i ->
        Choice(i.label, i in a.interests, several = true) {
            set(a.copy(interests = if (i in a.interests) a.interests - i else a.interests + i))
        }
    }
}

@Composable
private fun StepStyle(a: Answers, set: (Answers) -> Unit) {
    Title("Quel style te plaît ?")
    Style.entries.forEach { s -> Choice(s.label, a.style == s, s.description) { set(a.copy(style = s)) } }
}

@Composable
private fun StepTheme(a: Answers, set: (Answers) -> Unit) {
    Title("Plutôt sombre ou clair ?")
    ThemeMode.entries.forEach { t -> Choice(t.label, a.themeMode == t) { set(a.copy(themeMode = t)) } }
}

@Composable
private fun StepLayout(a: Answers, set: (Answers) -> Unit) {
    Title("Ta disposition", "Combien d'icônes par ligne ?")
    Density.entries.forEach { d ->
        Choice(d.label, a.density == d, "${d.columns} icônes par ligne") { set(a.copy(density = d)) }
    }
    Spacer(Modifier.height(16.dp))
    Text("Tu tiens ton téléphone de quelle main ?", color = MaterialTheme.colorScheme.onSurface)
    Row {
        Box(Modifier.weight(1f).padding(end = 4.dp)) { Choice("Gauche", a.leftHanded) { set(a.copy(leftHanded = true)) } }
        Box(Modifier.weight(1f).padding(start = 4.dp)) { Choice("Droite", !a.leftHanded) { set(a.copy(leftHanded = false)) } }
    }
}

@Composable
private fun StepWidgets(a: Answers, set: (Answers) -> Unit) {
    Title("Tes widgets", "Je pourrai en ajouter d'autres selon ton utilisation.")
    WidgetType.entries.forEach { w ->
        Choice(w.label, w in a.widgets, w.description, several = true) {
            set(a.copy(widgets = if (w in a.widgets) a.widgets - w else a.widgets + w))
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Mode concentration", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("Garder réseaux sociaux et jeux hors de l'accueil", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = a.focusMode, onCheckedChange = { set(a.copy(focusMode = it)) })
    }
}

@Composable
private fun StepPermission(vm: LauncherViewModel) {
    Title(
        "Analyser ton utilisation",
        "Pour savoir quelles apps tu utilises le plus et à quelle heure, j'ai besoin de l'accès aux données d'utilisation. Tout reste sur ton téléphone.",
    )
    if (vm.hasUsagePermission) {
        Text("✅ Accès accordé, merci !", fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
    } else {
        Button(onClick = { vm.apps.safeStart(vm.usageRepo.permissionIntent()) }, modifier = Modifier.fillMaxWidth()) {
            Text("Autoriser l'accès")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Dans la liste, choisis « Plume Launcher » puis active l'autorisation, et reviens ici.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StepResult(vm: LauncherViewModel, preview: LauncherDesign) {
    Title("Voilà ce que j'ai compris", null)
    if (vm.loading) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text("J'analyse tes applications…", color = MaterialTheme.colorScheme.onSurface)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color(preview.accent)))
        Spacer(Modifier.width(12.dp))
        Text("Ta couleur", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
    Spacer(Modifier.height(16.dp))
    preview.insights.forEach {
        Text("• $it", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(vertical = 4.dp))
    }
    Spacer(Modifier.height(16.dp))
    DockEditor(vm, preview)
    Spacer(Modifier.height(12.dp))
    Text(
        "Widgets : " + preview.widgets.joinToString(", ") { it.label.lowercase() }.ifEmpty { "aucun" },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Dock proposé, avec la possibilité de dire « ces apps ne me vont pas » et de
 * choisir les siennes : toucher une app du dock la retire, la liste permet
 * d'en ajouter. Le choix est enregistré comme dans le Studio (dockPinned).
 */
@Composable
private fun DockEditor(vm: LauncherViewModel, preview: LauncherDesign) {
    val cs = MaterialTheme.colorScheme
    val map = vm.byPackage
    val dock = preview.dockApps.filter { it in map }
    val manual = vm.custom.dockManual || vm.custom.dockPinned.isNotEmpty()
    var editing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // Un dock vide repasserait en suggestions : on garde toujours au moins une app.
    val toggle = { pkg: String ->
        val next = DockChoice.toggle(dock, pkg)
        if (next.isNotEmpty()) vm.setDock(next)
    }

    Text(if (manual) "Ton dock (choisi par toi) :" else "Ton dock :", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        dock.mapNotNull { map[it] }.forEach { app ->
            Box(Modifier.size(52.dp).clickable(enabled = editing) { toggle(app.id) }) {
                Image(app.icon, app.entry.label, Modifier.size(48.dp).align(Alignment.Center))
                if (editing) Text(
                    "✕", fontSize = 11.sp, color = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(cs.error).wrapContentSize(),
                )
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { editing = !editing }) {
            Text(if (editing) "✓ C'est bon" else "Ces apps ne me vont pas ? Choisis les tiennes")
        }
        if (manual) TextButton(onClick = { vm.setDock(emptyList()) }) { Text("Suggestions") }
    }
    if (!editing) return

    Text(
        "Touche une app du dock pour la retirer, ou une app ci-dessous pour l'ajouter (${dock.size}/${DockChoice.MAX}).",
        fontSize = 13.sp, color = cs.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = query, onValueChange = { query = it }, singleLine = true,
        placeholder = { Text("Chercher une app") }, modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    vm.installed
        .filter { it.id !in vm.custom.hidden && (query.isBlank() || AppSearch.score(query, it.entry.label) > 0) }
        .forEach { app ->
            val pkg = app.id
            val inDock = pkg in dock
            val full = !inDock && dock.size >= DockChoice.MAX
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (inDock) cs.primary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable(enabled = !full) { toggle(pkg) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(app.icon, null, Modifier.size(36.dp))
                Spacer(Modifier.width(12.dp))
                Text(app.entry.label, color = if (full) cs.onSurfaceVariant else cs.onSurface, modifier = Modifier.weight(1f))
                Text(if (inDock) "✓" else if (full) "" else "＋", color = cs.primary, fontWeight = FontWeight.Bold)
            }
        }
}

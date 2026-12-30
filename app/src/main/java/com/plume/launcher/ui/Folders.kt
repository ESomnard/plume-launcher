package com.plume.launcher.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.data.NotificationCounts
import com.plume.launcher.engine.AppSearch
import com.plume.launcher.engine.FolderOps
import com.plume.launcher.model.AppFolder
import com.plume.launcher.model.BadgeStyle
import com.plume.launcher.model.LauncherDesign

// ------------------------------------------------------------------------------- Pastilles

/** Pastille de notification posée sur le coin d'une icône (point ou nombre). */
@Composable
fun NotificationBadge(count: Int, design: LauncherDesign, position: Modifier = Modifier) {
    if (count <= 0 || design.badges == BadgeStyle.OFF) return
    val modifier = position.clearAndSetSemantics { contentDescription = if (count == 1) "1 notification" else "$count notifications" }
    val accent = Color(design.accent)
    val ring = Modifier.border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)
    if (design.badges == BadgeStyle.DOT) {
        Box(modifier.size(12.dp).clip(CircleShape).background(accent).then(ring))
    } else {
        Box(
            modifier.defaultMinSize(18.dp, 18.dp).clip(CircleShape).background(accent).then(ring).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (count > 99) "99+" else count.toString(), color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Nombre de notifications non lues pour ces apps (0 si l'accès n'est pas donné). */
@Composable
fun rememberUnread(pkgs: Collection<String>): Int {
    val counts by NotificationCounts.counts.collectAsState()
    return pkgs.sumOf { counts[it] ?: 0 }
}

// ------------------------------------------------------------------------------- Dossiers

/** Un dossier sur l'accueil : aperçu 2×2 de ses apps. Toucher l'ouvre, appui long pour ses options ou le déplacer. */
@Composable
fun FolderIcon(
    e: HomeEntry.Folder, vm: LauncherViewModel, design: LauncherDesign, size: Int = (50 * design.iconScale).toInt(),
    showLabel: Boolean = design.showLabels, onMenu: (Boolean) -> Unit = {},
) {
    EntryTouch(e, vm, design, Modifier.width((size + 22).dp).clip(RoundedCornerShape(12.dp)), onMenu) {
        Column(Modifier.fillMaxWidth().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Sans nom écrit dessous, TalkBack doit quand même l'annoncer.
            FolderBadge(e, design, size.dp, if (showLabel) Modifier else Modifier.semantics { contentDescription = "Dossier ${e.folder.name}" })
            if (showLabel) IconLabel(e.folder.name, design)
        }
    }
}

/** Aperçu du dossier et sa pastille de notifications. */
@Composable
fun FolderBadge(e: HomeEntry.Folder, design: LauncherDesign, size: Dp, modifier: Modifier = Modifier) {
    val unread = rememberUnread(e.folder.apps)
    Box(modifier) {
        FolderPreview(e.apps, design, size)
        NotificationBadge(unread, design, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
fun FolderPreview(apps: List<InstalledApp>, design: LauncherDesign, size: Dp) {
    val cs = MaterialTheme.colorScheme
    val filter = rememberIconFilter(design)
    BoxWithConstraints(Modifier.square(size)) {
        val side = maxWidth
        val shape = RoundedCornerShape(side * 0.28f)
        Column(
            Modifier.fillMaxSize().clip(shape).background(cs.surface.copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), shape).padding(side * 0.1f),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            apps.take(4).chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { Image(it.icon, null, Modifier.size(side * 0.36f), colorFilter = filter) }
                    if (row.size == 1) Spacer(Modifier.size(side * 0.36f))
                }
            }
        }
    }
}

@Composable
fun FolderMenu(folder: AppFolder, vm: LauncherViewModel, expanded: Boolean, dismiss: () -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    PressMenu(expanded, dismiss) {
        Text("📁 " + folder.name, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        DropdownMenuItem(text = { Text("✏️ Renommer") }, onClick = { dismiss(); renaming = true })
        DropdownMenuItem(text = { Text("🗂 Défaire le dossier") }, onClick = { dismiss(); vm.deleteFolder(folder.id) })
    }
    if (renaming) NameDialog("Renommer le dossier", folder.name, onDismiss = { renaming = false }) { vm.renameFolder(folder.id, it); renaming = false }
}

/** Dossier ouvert par-dessus l'accueil. Il est dans la même fenêtre : on peut en sortir une app en la glissant. */
@Composable
fun FolderLayer(vm: LauncherViewModel, design: LauncherDesign, ui: HomeUi) {
    AnimatedContent(
        design.folders.firstOrNull { it.id == ui.folder },
        contentKey = { it?.id },
        transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith (fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.9f)) },
        label = "folder",
    ) { folder -> if (folder != null) OpenFolder(folder, vm, design) { ui.folder = null } }
}

@Composable
private fun OpenFolder(folder: AppFolder, vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val map = vm.byPackage
    val apps = folder.apps.mapNotNull { map[it] }
    var renaming by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Fermer le dossier", onClick = close)
            .windowInsetsPadding(WindowInsets.screenEdges).padding(16.dp),
        // Une main : le dossier s'ouvre en bas, à portée de pouce.
        contentAlignment = if (design.oneHanded) Alignment.BottomCenter else Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = if (design.oneHanded) 56.dp else 0.dp)
                .clip(RoundedCornerShape(design.cornerRadius.dp + 8.dp)).background(cs.surface.copy(alpha = 0.96f))
                // Toucher l'intérieur du dossier ne le ferme pas.
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(folder.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                RoundButton(PlumeIcons.Edit, "Renommer le dossier", cs.onSurfaceVariant) { renaming = true }
                RoundButton(PlumeIcons.Add, "Ajouter des apps", cs.onSurfaceVariant) { adding = true }
            }
            FlowGrid(4, Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), gap = 8.dp) {
                apps.forEach { app -> key(app.id) { AppIcon(app, vm, design, size = 48, showLabel = true, entrance = false, onLaunch = close) } }
            }
            Text("Appui long puis glisse une app pour la sortir du dossier", fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
    }
    if (renaming) NameDialog("Renommer le dossier", folder.name, onDismiss = { renaming = false }) { vm.renameFolder(folder.id, it); renaming = false }
    if (adding) AppPickDialog("Ajouter à « ${folder.name} »", vm, design, exclude = folder.apps.toSet(), onDismiss = { adding = false }) { picked ->
        vm.addToFolder(folder.id, picked)
        adding = false
    }
}

/** Choix de plusieurs apps dans une liste à cocher. */
@Composable
fun AppPickDialog(
    title: String, vm: LauncherViewModel, design: LauncherDesign, exclude: Set<String> = emptySet(), selected: List<String> = emptyList(),
    max: Int = Int.MAX_VALUE, onDismiss: () -> Unit, onOk: (List<String>) -> Unit,
) {
    var picked by remember { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    val apps = remember(vm.installed, query, exclude) {
        // Celles déjà choisies d'abord : pas besoin de les chercher pour les retirer.
        vm.installed.filter { it.id !in exclude && it.id !in design.hidden && (query.isBlank() || AppSearch.score(query, design.labelOf(it)) > 0) }
            .sortedBy { it.id !in selected }
    }
    InputDialog(
        title, onDismiss,
        text = {
            Column {
                OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Rechercher") }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(apps, key = { it.id }) { app ->
                        val on = app.id in picked
                        // Une seule app à choisir : la nouvelle remplace l'ancienne.
                        val full = !on && max > 1 && picked.size >= max
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).alpha(if (full) 0.4f else 1f)
                                .toggleable(on, enabled = !full, role = Role.Checkbox) { picked = if (on) picked - app.id else if (max == 1) listOf(app.id) else picked + app.id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(on, onCheckedChange = null, enabled = !full, modifier = Modifier.padding(8.dp))
                            Image(app.icon, null, Modifier.size(32.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(design.labelOf(app), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onOk(picked) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Choix du dossier où ranger une app (ou création d'un nouveau). */
@Composable
fun AddToFolderDialog(app: InstalledApp, vm: LauncherViewModel, design: LauncherDesign, dismiss: () -> Unit) {
    CloseWithHome(dismiss)
    var creating by remember { mutableStateOf(design.folders.isEmpty()) }
    if (creating) {
        NameDialog("Nouveau dossier", FolderOps.suggestName(listOf(app.entry.category)), onDismiss = dismiss) { name ->
            vm.createFolder(name, listOf(app.id)); dismiss()
        }
        return
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Ranger « ${design.labelOf(app)} »") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                design.folders.forEach { f ->
                    Text(
                        "📁 ${f.name}  (${f.apps.size})",
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .clickable { vm.addToFolder(f.id, app.id); dismiss() }.padding(12.dp),
                    )
                }
                Text(
                    "＋ Nouveau dossier", color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { creating = true }.padding(12.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Annuler") } },
    )
}

/** Fenêtre avec un champ de texte : clavier ouvert, elle se tasse au-dessus et ses boutons restent visibles. */
@Composable
internal fun InputDialog(
    title: String, onDismiss: () -> Unit, confirmButton: @Composable () -> Unit, dismissButton: (@Composable () -> Unit)? = null, text: @Composable () -> Unit,
) {
    CloseWithHome(onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss, confirmButton = confirmButton, dismissButton = dismissButton, title = { Text(title) }, text = text,
        properties = DialogProperties(decorFitsSystemWindows = false),
        // Aussi haute que l'écran, elle connaît la vraie place du clavier. Toucher à côté du cadre la ferme toujours.
        modifier = Modifier.fillMaxHeight().pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            .safeDrawingPadding().padding(vertical = 8.dp).wrapContentHeight().pointerInput(Unit) { detectTapGestures {} },
    )
}

/** Demande un nom. Le clavier s'ouvre tout seul et [initial] est déjà sélectionné : taper le remplace. */
@Composable
fun NameDialog(
    title: String, initial: String, onDismiss: () -> Unit, placeholder: String = "", other: Pair<String, () -> Unit> = "Annuler" to onDismiss,
    onOk: (String) -> Unit,
) {
    var name by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    InputDialog(
        title, onDismiss,
        text = {
            OutlinedTextField(
                name, { name = it.copy(text = it.text.take(30)) }, Modifier.focusRequester(focus), singleLine = true, placeholder = { Text(placeholder) },
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onOk(name.text) }),
            )
        },
        confirmButton = { TextButton(onClick = { onOk(name.text) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = other.second) { Text(other.first) } },
    )
}

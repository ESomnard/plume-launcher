package com.plume.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.data.NotificationCounts
import com.plume.launcher.engine.FolderOps
import com.plume.launcher.model.AppFolder
import com.plume.launcher.model.BadgeStyle
import com.plume.launcher.model.LauncherDesign

// ------------------------------------------------------------------------------- Pastilles

/** Pastille de notification posée sur le coin d'une icône (point ou nombre). */
@Composable
fun NotificationBadge(count: Int, design: LauncherDesign, modifier: Modifier = Modifier) {
    if (count <= 0 || design.badges == BadgeStyle.OFF) return
    val accent = Color(design.accent)
    val ring = Modifier.border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)
    if (design.badges == BadgeStyle.DOT) {
        Box(modifier.size(12.dp).clip(CircleShape).background(accent).then(ring))
    } else {
        Box(
            modifier.defaultMinSize(18.dp, 18.dp).clip(CircleShape).background(accent).then(ring).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (count > 99) "99+" else count.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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

/** Un dossier sur l'accueil : aperçu 2×2 de ses apps. Toucher l'ouvre. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderIcon(folder: AppFolder, vm: LauncherViewModel, design: LauncherDesign, size: Int = (50 * design.iconScale).toInt()) {
    val map = vm.byPackage
    val apps = folder.apps.mapNotNull { map[it] }
    var open by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val unread = rememberUnread(folder.apps)
    Box {
        Column(
            Modifier.width((size + 22).dp).clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = { open = true }, onLongClick = { menu = true })
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                FolderPreview(apps, design, size.dp)
                NotificationBadge(unread, design, Modifier.align(Alignment.TopEnd))
            }
            if (design.showLabels) Text(
                folder.name, fontSize = (11 * design.iconScale).sp, fontFamily = LocalPlumeFont.current,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                color = cs.onSurface, modifier = Modifier.padding(top = 4.dp),
            )
        }
        DropdownMenu(menu, { menu = false }) {
            Text("📁 " + folder.name, fontSize = 12.sp, color = cs.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            DropdownMenuItem(text = { Text("✏️ Renommer") }, onClick = { menu = false; renaming = true })
            DropdownMenuItem(text = { Text("🗂 Défaire le dossier") }, onClick = { menu = false; vm.deleteFolder(folder.id) })
        }
    }
    if (open) FolderDialog(folder, apps, vm, design) { open = false }
    if (renaming) NameDialog("Renommer le dossier", folder.name, onDismiss = { renaming = false }) { vm.renameFolder(folder.id, it); renaming = false }
}

@Composable
private fun FolderPreview(apps: List<InstalledApp>, design: LauncherDesign, size: Dp) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(size * 0.28f)
    Column(
        Modifier.size(size).clip(shape).background(cs.surface.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape).padding(size * 0.1f),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        apps.take(4).chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { Image(it.icon, null, Modifier.size(size * 0.36f), colorFilter = if (design.monochrome) MonochromeFilter else null) }
                if (row.size == 1) Spacer(Modifier.size(size * 0.36f))
            }
        }
    }
}

/** Dossier ouvert : ses apps en grille, appui long pour les sortir du dossier. */
@Composable
private fun FolderDialog(folder: AppFolder, apps: List<InstalledApp>, vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Dialog(onDismissRequest = close) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(design.cornerRadius.dp + 8.dp))
                .background(cs.surface.copy(alpha = 0.96f)).padding(16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(folder.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
            Text("Appui long sur une app pour la sortir du dossier", fontSize = 12.sp, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            apps.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    row.forEach { app ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            AppIcon(app, vm, design, size = 46, showLabel = true, onLaunch = close)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Choix du dossier où ranger une app (ou création d'un nouveau). */
@Composable
fun AddToFolderDialog(app: InstalledApp, vm: LauncherViewModel, design: LauncherDesign, dismiss: () -> Unit) {
    var creating by remember { mutableStateOf(design.folders.isEmpty()) }
    if (creating) {
        NameDialog("Nouveau dossier", FolderOps.suggestName(listOf(app.entry.category)), onDismiss = dismiss) { name ->
            vm.createFolder(name, listOf(app.entry.packageName)); dismiss()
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
                            .clickable { vm.addToFolder(f.id, app.entry.packageName); dismiss() }.padding(12.dp),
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

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(30) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onOk(name) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

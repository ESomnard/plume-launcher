package com.plume.launcher.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.plume.launcher.data.IconPackInfo
import com.plume.launcher.data.InstalledApp
import com.plume.launcher.data.LoadedIconPack
import com.plume.launcher.engine.AppSearch
import com.plume.launcher.model.LauncherDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Page du Play Store où trouver des packs d'icônes. */
fun findIconPacks(vm: LauncherViewModel) = vm.apps.safeStart(Intent(Intent.ACTION_VIEW, "market://search?q=icon%20pack&c=apps".toUri()))

/** Icône d'une app au choix : la sienne, une image du téléphone, ou un dessin d'un pack installé. */
@Composable
fun IconDialog(app: InstalledApp, vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var unreadable by remember { mutableStateOf(false) }
    val images = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val icon = vm.readIcon(uri)
            if (icon == null) unreadable = true else { vm.setIcon(app, icon); close() }
        }
    }
    val packs by produceState<List<IconPackInfo>?>(null) { value = withContext(Dispatchers.IO) { vm.iconPacks.installed() } }
    var chosen by remember { mutableStateOf(vm.custom.iconPack) }
    InputDialog(
        "Icône de « ${design.labelOf(app)} »", close,
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ShapedIcon(app, design, 52.dp)
                    FilledTonalButton(onClick = { images.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Une image") }
                    if (app.id in vm.custom.icons) TextButton(onClick = { vm.setIcon(app, null); close() }) { Text("D'origine") }
                }
                if (unreadable) Text("Cette image est illisible.", color = cs.error, modifier = Modifier.padding(top = 8.dp))
                val list = packs ?: return@Column
                if (list.isEmpty()) {
                    Text(
                        "Avec un pack d'icônes du Play Store, tu peux aussi choisir parmi des milliers de dessins.",
                        fontSize = 13.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp),
                    )
                    TextButton(onClick = { findIconPacks(vm) }) { Text("Trouver des packs") }
                    return@Column
                }
                val pack = list.firstOrNull { it.packageName == chosen } ?: list.first()
                if (list.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { p -> FilterChip(selected = p == pack, onClick = { chosen = p.packageName }, label = { Text(p.label) }) }
                }
                PackDrawings(pack, app.entry.label, vm) { vm.setIcon(app, it); close() }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Annuler") } },
    )
}

/** Un pack ouvert, prêt à être fouillé ; [pack] = null s'il est illisible. */
private class Drawings(val pack: LoadedIconPack?, private val names: List<String>) {
    private val index = AppSearch.Index(names.map { AppSearch.Item(it, listOf(it)) })

    /** Dessins au nom proche de [query] ; sans recherche, tous, en commençant par ceux qui ressemblent à [label]. */
    fun find(query: String, label: String): List<String> = if (query.isBlank()) (index.search(label) + names).distinct() else index.search(query)
}

@Composable
private fun PackDrawings(info: IconPackInfo, label: String, vm: LauncherViewModel, onPick: (Bitmap) -> Unit) {
    var query by remember { mutableStateOf("") }
    // Un pack a parfois dix mille dessins : tout se passe en arrière-plan.
    val drawings by produceState<Drawings?>(null, info) {
        value = null
        value = withContext(Dispatchers.IO) { vm.iconPacks.load(info.packageName).let { p -> Drawings(p, p?.let(vm.iconPacks::drawings).orEmpty()) } }
    }
    val shown by produceState<List<String>?>(null, drawings, query) {
        value = withContext(Dispatchers.Default) { drawings?.find(query, label) }
    }
    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Chercher un dessin") }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp))
    val pack = drawings?.pack
    val names = shown
    if (pack == null || names.isNullOrEmpty()) {
        Text(if (names == null) "Je cherche les dessins…" else "Aucun dessin trouvé", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
        Spacer(Modifier.height(GRID_DP.dp - 44.dp))
    } else LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.height(GRID_DP.dp)) {
        items(names, key = { it }) { name -> Drawing(pack, name, vm.apps.iconPx, onPick) }
    }
}

/** Hauteur de la grille : fixe, la fenêtre ne change pas de taille à chaque lettre tapée. */
private const val GRID_DP = 260

@Composable
private fun Drawing(pack: LoadedIconPack, name: String, size: Int, onPick: (Bitmap) -> Unit) {
    val image by produceState<Bitmap?>(null, pack, name) { value = withContext(Dispatchers.IO) { pack.bitmap(name, size) } }
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
            .clickable(enabled = image != null, role = Role.Button) { image?.let(onPick) }.padding(6.dp),
    ) { image?.let { Image(it.asImageBitmap(), name.replace('_', ' '), Modifier.fillMaxSize()) } }
}

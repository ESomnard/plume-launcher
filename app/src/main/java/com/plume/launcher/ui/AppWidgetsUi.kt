package com.plume.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.widget.TextView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.plume.launcher.data.WidgetProvider
import com.plume.launcher.engine.AppSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Liste de tous les widgets proposés par les applis installées. Choisir un widget
 * demande, si besoin, l'accord d'Android puis lance l'écran de réglage de l'appli.
 */
@Composable
fun AppWidgetPicker(vm: LauncherViewModel, onAdded: (Int) -> Unit, modifier: Modifier = Modifier, close: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val activity = remember { ctx.findActivity() }
    // Lus en arrière-plan : il peut y en avoir des centaines.
    val providers by produceState<List<WidgetProvider>?>(null) { value = withContext(Dispatchers.IO) { vm.appWidgets.providers() } }
    var q by remember { mutableStateOf("") }
    var pendingId by remember { mutableIntStateOf(-1) }

    fun finish(id: Int) {
        val act = activity
        if (act == null) { onAdded(id); close(); return }
        vm.beginConfigure(act, id) { ready -> onAdded(ready) }
        close()
    }
    val bindLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val id = pendingId
        if (id < 0) return@rememberLauncherForActivityResult
        if (r.resultCode == Activity.RESULT_OK) finish(id) else vm.appWidgets.delete(id)
        pendingId = -1
    }
    fun pick(p: WidgetProvider) {
        val id = vm.appWidgets.allocate()
        if (vm.appWidgets.bindIfAllowed(id, p)) finish(id)
        else { pendingId = id; bindLauncher.launch(vm.appWidgets.bindIntent(id, p)) }
    }

    val groups = remember(providers, q) {
        providers.orEmpty().filter { q.isBlank() || AppSearch.score(q, it.appLabel) > 0 || AppSearch.score(q, it.label) > 0 }.groupBy { it.appLabel }
    }
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Widgets de tes applis", color = cs.onSurface, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = close) { Icon(PlumeIcons.Close, "Fermer", tint = cs.onSurface) }
        }
        OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Chercher (Gmail, Spotify, Météo…)") }, modifier = Modifier.fillMaxWidth())
        if (groups.isEmpty()) Text(
            if (providers == null) "Je cherche les widgets…" else "Aucun widget trouvé",
            color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            groups.forEach { (app, list) ->
                item(key = "app:$app") { Text(app, color = cs.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                items(list) { p -> ProviderRow(vm, p) { pick(p) } }
            }
        }
    }
}

/** Réduit une image d'aperçu dans 240 × 160, sans la déformer. */
private fun Drawable.thumbnail(): Bitmap {
    val w = intrinsicWidth.takeIf { it > 0 } ?: 240
    val h = intrinsicHeight.takeIf { it > 0 } ?: 160
    val k = minOf(240f / w, 160f / h, 1f)
    return toBitmap((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1))
}

@Composable
private fun ProviderRow(vm: LauncherViewModel, p: WidgetProvider, pick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val preview by produceState<ImageBitmap?>(null, p) {
        value = withContext(Dispatchers.IO) { vm.appWidgets.preview(p)?.let { d -> runCatching { d.thumbnail().asImageBitmap() }.getOrNull() } }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = pick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(84.dp, 56.dp).clip(RoundedCornerShape(10.dp)).background(cs.onSurface.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            preview?.let { Image(it, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit) }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(p.label, color = cs.onSurface)
            Text("${vm.appWidgets.cells(p.info.minWidth)} × ${vm.appWidgets.cells(p.info.minHeight)} cases", color = cs.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

/** Affiche un widget Android hébergé ; il s'adapte à la place qu'on lui donne. */
@Composable
fun HostedAppWidget(vm: LauncherViewModel, id: Int, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val w = maxWidth.value.toInt()
        val h = if (maxHeight.value.isFinite()) maxHeight.value.toInt() else 180
        AndroidView(
            factory = { c -> vm.appWidgets.createView(id) ?: TextView(c).apply { text = "Widget indisponible"; setTextColor(android.graphics.Color.WHITE) } },
            update = { v -> if (v is android.appwidget.AppWidgetHostView) vm.appWidgets.resize(v, w, h) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Les widgets d'applis ajoutés à l'accueil (styles classiques). */
@Composable
fun AppWidgetsBlock(vm: LauncherViewModel) {
    vm.custom.appWidgets.forEach { id ->
        // Chaque vue reste liée à son widget : en enlever un ne décale pas les autres.
        key(id) {
            val usual = remember { vm.appWidgets.defaultHeight(id) }
            val height = vm.custom.appWidgetHeights[id] ?: usual
            HostedAppWidget(vm, id, Modifier.fillMaxWidth().height(height.dp).padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)))
        }
    }
}

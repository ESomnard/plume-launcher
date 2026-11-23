package com.plume.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.TextView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.plume.launcher.data.WidgetProvider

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
fun AppWidgetPicker(vm: LauncherViewModel, onAdded: (Int) -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    val activity = remember { ctx.findActivity() }
    val providers = remember { vm.appWidgets.providers() }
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

    Column(
        Modifier.fillMaxWidth().heightIn(max = 560.dp)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color(0xF7141418))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔌 Widgets de tes applis", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text("✕", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickable(onClick = close).padding(8.dp))
        }
        Text("${providers.size} widgets disponibles", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Chercher (Gmail, Spotify, Météo…)") }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val filtered = providers.filter { q.isBlank() || it.appLabel.contains(q, true) || it.label.contains(q, true) }
            if (filtered.isEmpty()) Text("Aucun widget trouvé", color = Color.White.copy(alpha = 0.7f))
            filtered.groupBy { it.appLabel }.forEach { (app, list) ->
                Text(app, color = Color(0xFFFFB86B), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                list.forEach { p ->
                    val preview = remember(p) { vm.appWidgets.preview(p)?.let { d -> runCatching { d.toBitmap(240, 160).asImageBitmap() }.getOrNull() } }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { pick(p) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(84.dp, 56.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                            if (preview != null) Image(preview, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
                            else Text("🔌", fontSize = 22.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(p.label, color = Color.White)
                            val dens = ctx.resources.displayMetrics.density
                            Text("${(p.info.minWidth / dens / 70).toInt() + 1} × ${(p.info.minHeight / dens / 70).toInt() + 1} cases", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                        }
                    }
                }
            }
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
        val info = remember(id) { vm.appWidgets.info(id) }
        val height = ((info?.minHeight ?: 160) / android.content.res.Resources.getSystem().displayMetrics.density).coerceIn(90f, 400f)
        HostedAppWidget(vm, id, Modifier.fillMaxWidth().height(height.dp + 24.dp).padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)))
    }
}

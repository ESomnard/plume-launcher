package com.plume.launcher.ui

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.data.DefaultHome
import com.plume.launcher.data.Prefs
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.WallpaperStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Remplace l'accueil quand il plante en boucle : sans lui, le téléphone serait inutilisable.
 * Volontairement tout simple, car la panne vient peut-être d'un réglage ou d'un widget.
 */
@Composable
fun SafeScreen(retry: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val prefs = remember { Prefs(ctx) }
    val launcherApps = remember { ctx.getSystemService(LauncherApps::class.java) }
    val apps by produceState(emptyList<LauncherActivityInfo>()) {
        value = withContext(Dispatchers.IO) {
            runCatching { launcherApps.getActivityList(null, Process.myUserHandle()).sortedBy { it.label.toString().lowercase() } }.getOrDefault(emptyList())
        }
    }
    BackHandler { }
    LazyColumn(Modifier.fillMaxSize().background(cs.background).safeDrawingPadding().padding(horizontal = 20.dp)) {
        item {
            Column(Modifier.padding(top = 24.dp)) {
                Text("Plume a planté plusieurs fois", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cs.onBackground)
                Text(
                    "Rien n'est perdu : tes réglages sont toujours là. Réessaie d'abord. Si ça recommence, passe à un accueil simple.",
                    color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp),
                )
                Button(onClick = retry, modifier = Modifier.fillMaxWidth()) { Text("Réessayer") }
                OutlinedButton(onClick = { runCatching { simplify(prefs) }; retry() }, modifier = Modifier.fillMaxWidth()) { Text("Accueil simple, sans effets") }
                if (remember { prefs.loadCustom().appWidgets.isNotEmpty() }) OutlinedButton(
                    onClick = { runCatching { prefs.saveCustom(prefs.loadCustom().copy(appWidgets = emptyList(), appWidgetHeights = emptyMap())) }; retry() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Retirer les widgets d'applis") }
                Row {
                    TextButton(onClick = { ctx.open(DefaultHome.settings()) }) { Text("Changer de launcher") }
                    TextButton(onClick = { ctx.open(Intent(Settings.ACTION_SETTINGS)) }) { Text("Paramètres") }
                }
                Text("Tes apps", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = cs.onBackground, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            }
        }
        items(apps, key = { it.componentName.flattenToString() }) { app ->
            Text(
                app.label.toString(), color = cs.onBackground,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable { runCatching { launcherApps.startMainActivity(app.componentName, app.user, null, null) } }.padding(vertical = 14.dp, horizontal = 8.dp),
            )
        }
    }
}

/** Retire tout ce qui bouge ou se dessine ; les apps rangées, les dossiers et les gestes restent. */
private fun simplify(prefs: Prefs) {
    prefs.saveCustom(prefs.loadCustom().withoutLook().copy(effects = EffectLevel.OFF))
    // Enregistrer des réponses met fin au questionnaire : seulement s'il était déjà rempli.
    if (prefs.hasAnswers) prefs.saveAnswers(prefs.loadAnswers().copy(wallpaper = WallpaperStyle.SYSTEM))
}

private fun Context.open(page: Intent) { runCatching { startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }

package com.plume.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WallpaperStyle

// ------------------------------------------------------------------------------- Fonds d'écran

/** Choix du fond d'écran ; l'accueil, en miniature au-dessus, change tout de suite de couleurs. */
@Composable
fun GalleryPanel(vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    BottomPanel(
        "Fermer les fonds d'écran", close,
        header = {
            Text("Fonds d'écran", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f))
            TextButton(onClick = close) { Text("OK") }
        },
    ) {
        WallpaperGallery(
            design.wallpaper, design.recommendedWallpaper, Modifier.weight(1f).padding(horizontal = 16.dp), columns = 3,
            photo = vm.photo, importing = vm.importingPhoto,
            onPhoto = { vm.importPhoto(it) },
            header = {
                if (design.wallpaper == WallpaperStyle.PHOTO) PhotoPlacement(vm, design.layout)
                else Text("★ = mon conseil pour toi", fontSize = 13.sp, color = cs.onSurfaceVariant)
            },
            footer = { PhotoInsights(design) },
        ) { vm.setWallpaper(it) }
    }
}

@Composable
private fun PhotoPlacement(vm: LauncherViewModel, layout: HomeLayout) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceVariant).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Icônes placées selon l'image", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            Text(
                if (layout.placesOnPhoto) "Elles se posent autour du sujet de ta photo"
                else "Seulement avec les styles « ${HomeLayout.GLASS.label} » et « ${HomeLayout.DOTS.label} »",
                fontSize = 13.sp, color = cs.onSurfaceVariant,
            )
        }
        Switch(checked = vm.answers.photoLayout, onCheckedChange = { vm.setPhotoLayout(it) }, enabled = layout.placesOnPhoto)
    }
}

@Composable
private fun PhotoInsights(design: LauncherDesign) {
    if (design.photo == null) return
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = 8.dp)) {
        Text("Analyse de ta photo", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
        design.insights.filter { it.contains("photo") || it.contains("horloge") }.forEach {
            Text("• $it", color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 3.dp))
        }
    }
}

// ------------------------------------------------------------------------------- Réglages

/** Ce que Plume a compris de ton usage, et tous les réglages en bas de l'écran, sous le pouce. */
@Composable
fun AnalysisPanel(vm: LauncherViewModel, design: LauncherDesign, openGallery: () -> Unit, openStudio: () -> Unit, openChat: () -> Unit, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(cs.background).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ton profil Plume", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, modifier = Modifier.weight(1f))
                IconButton(onClick = close) { Icon(PlumeIcons.Close, "Fermer", tint = cs.onSurface) }
            }
            Spacer(Modifier.height(8.dp))
            design.insights.forEach { Text("• $it", color = cs.onSurface, modifier = Modifier.padding(vertical = 4.dp)) }
            TopApps(vm, design)
            Spacer(Modifier.height(16.dp))
        }
        Actions(vm, design, openGallery, openStudio, openChat, close)
    }
}

@Composable
private fun TopApps(vm: LauncherViewModel, design: LauncherDesign) {
    val cs = MaterialTheme.colorScheme
    val map = vm.byPackage
    val top = vm.usage.totalMs.entries.filter { it.key in map && it.value >= 60_000 }.sortedByDescending { it.value }.take(8)
    if (top.isEmpty()) return
    Spacer(Modifier.height(20.dp))
    val days = vm.usage.days
    Text("Tes apps les plus utilisées" + if (days > 1) " ($days derniers jours)" else "", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
    Spacer(Modifier.height(8.dp))
    val max = top.first().value.coerceAtLeast(1)
    top.forEach { (pkg, ms) ->
        val app = map.getValue(pkg)
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(app.icon, null, Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(design.labelOf(app), fontSize = 13.sp, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.fillMaxWidth(ms / max.toFloat()).height(6.dp).clip(RoundedCornerShape(50)).background(cs.primary))
            }
            Spacer(Modifier.width(8.dp))
            Text(DesignEngine.formatDuration(ms), fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun Actions(vm: LauncherViewModel, design: LauncherDesign, openGallery: () -> Unit, openStudio: () -> Unit, openChat: () -> Unit, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val isDefault = rememberIsDefaultHome()
    val askDefault = rememberAskDefaultHome(vm)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(cs.surface)
            .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!isDefault) Button(onClick = askDefault, modifier = Modifier.fillMaxWidth()) { Text("Mettre Plume par défaut") }
        if (!vm.hasUsagePermission) FilledTonalButton(onClick = { vm.apps.safeStart(vm.usageRepo.permissionIntent()) }, modifier = Modifier.fillMaxWidth()) {
            Text("Autoriser les statistiques d'utilisation")
        }
        if (design.layout == HomeLayout.FREE) Button(onClick = { close(); vm.editMode(true) }, modifier = Modifier.fillMaxWidth()) { Text("✏️  Modifier mon écran") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction("Refaire le questionnaire", Modifier.weight(1f)) { close(); vm.restartOnboarding() }
            SmallAction(if (vm.loading) "Analyse en cours…" else "Réanalyser mes apps", Modifier.weight(1f)) { vm.refresh() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction("Changer de launcher", Modifier.weight(1f)) { vm.apps.safeStart(Intent(Settings.ACTION_HOME_SETTINGS)) }
            SmallAction("Réglages du téléphone", Modifier.weight(1f)) { vm.apps.safeStart(Intent(Settings.ACTION_SETTINGS)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigAction("🎨", "Studio", Modifier.weight(1f), openStudio)
            BigAction("🖼", "Fonds d'écran", Modifier.weight(1f), openGallery)
            BigAction("💬", "Designer IA", Modifier.weight(1f), openChat)
        }
    }
}

@Composable
private fun SmallAction(label: String, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(cs.onSurface.copy(alpha = 0.07f))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 13.sp, lineHeight = 16.sp, color = cs.onSurface, textAlign = TextAlign.Center) }
}

@Composable
private fun BigAction(emoji: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(cs.primary.copy(alpha = 0.18f)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 26.sp)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1)
    }
}

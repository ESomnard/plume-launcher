package com.plume.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.ui.fx.LiveWallpaper
import com.plume.launcher.ui.fx.glowBorder
import com.plume.launcher.ui.fx.popIn
import com.plume.launcher.ui.fx.rememberTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin

/** Galerie de fonds d'écran animés, chacun avec un aperçu du design qui en découle. */
@Composable
fun WallpaperGallery(
    selected: WallpaperStyle,
    recommended: WallpaperStyle,
    photo: ImageBitmap? = null,
    importing: Boolean = false,
    onPhoto: (Uri) -> Unit = {},
    onSelect: (WallpaperStyle) -> Unit,
) {
    val time = rememberTime()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        android.util.Log.d("Plume", "photo choisie : $uri")
        uri?.let(onPhoto)
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val now = remember { SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date()) }
    // Le fond recommandé en premier.
    val order = listOf(WallpaperStyle.PHOTO, recommended) +
        WallpaperStyle.entries.filter { it != recommended && it != WallpaperStyle.PHOTO }
    order.chunked(2).forEachIndexed { row, pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEachIndexed { col, w ->
                Box(Modifier.weight(1f).popIn(row * 2 + col, stepMs = 70)) {
                    WallpaperTile(w, w == selected, w == recommended, now, time, photo, importing) {
                        // La tuile photo ouvre toujours le sélecteur : on peut changer d'image à tout moment.
                        if (it == WallpaperStyle.PHOTO) pick() else onSelect(it)
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun WallpaperTile(
    w: WallpaperStyle,
    selected: Boolean,
    recommended: Boolean,
    now: String,
    time: androidx.compose.runtime.State<Float>,
    photo: ImageBitmap?,
    importing: Boolean,
    onSelect: (WallpaperStyle) -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val palette = if (w.palette.isEmpty()) listOf(Color(0xFFFF5CAA), Color(0xFF00D1FF), Color(0xFFFFD23F)) else w.palette.map { Color(it) }
    val textColor = if (w.dark == false) Color(0xFF1A1A1F) else Color.White
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.62f)
                .graphicsLayer {
                    val s = if (selected) 1f + 0.015f * sin(time.value * 3f) else 0.94f
                    scaleX = s; scaleY = s
                }
                .clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xFF30303A), Color(0xFF15151C))))
                .then(
                    if (selected) Modifier.glowBorder(time, palette, 22.dp, width = 3.dp, speed = 1.5f)
                    else Modifier.border(1.dp, Color.White.copy(alpha = 0.15f), shape)
                )
                .clickable { onSelect(w) },
        ) {
            if (w == WallpaperStyle.PHOTO) {
                if (photo != null) {
                    Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().background(Brush.sweepGradient(listOf(Color(0xFFFF5CAA), Color(0xFF7B5CFF), Color(0xFF00D1FF), Color(0xFF3DFFB4), Color(0xFFFFD23F), Color(0xFFFF5CAA)))))
                }
                Column(
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (importing) CircularProgressIndicator(Modifier.size(28.dp), color = Color.White)
                    else Text("📷", fontSize = 30.sp)
                    Text(
                        if (importing) "J'analyse…" else if (photo == null) "Choisir une photo" else "Changer de photo",
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                LiveWallpaper(w, Modifier.fillMaxSize(), time = time, density = 0.6f)
            }
            if (w == WallpaperStyle.SYSTEM) {
                Text("🖼", fontSize = 40.sp, modifier = Modifier.align(Alignment.Center))
            }
            // Mini-aperçu du design : horloge + fausses icônes aux couleurs du fond.
            if (w != WallpaperStyle.PHOTO) Column(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalAlignment = Alignment.End) {
                Text(
                    now,
                    style = TextStyle(
                        brush = Brush.verticalGradient(palette.take(2)),
                        fontSize = 30.sp, fontWeight = FontWeight.Thin,
                    ),
                )
            }
            if (w != WallpaperStyle.PHOTO) Row(
                Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)).background(textColor.copy(alpha = 0.12f)).padding(6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                palette.take(3).plus(palette.first()).forEach { c ->
                    Box(Modifier.padding(2.dp).height(18.dp).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(c))
                }
            }
            if (recommended) {
                Text(
                    "★ Pour toi",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                        .graphicsLayer { val s = 1f + 0.06f * sin(time.value * 4f); scaleX = s; scaleY = s }
                        .clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(Color(0xFFFFE07A), Color(0xFFFFA94D))))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(w.label, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
        Text(w.description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2)
    }
}

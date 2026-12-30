package com.plume.launcher.data

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import com.plume.launcher.engine.ColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/**
 * Le fond d'écran du téléphone demande-t-il un texte clair ? Suivi en direct, sans aucune autorisation.
 * null = Android ne le dit pas (avant Android 8.1, ou certains fonds animés).
 */
fun phoneWallpaperDark(context: Context): Flow<Boolean?> = callbackFlow {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
        close()
        return@callbackFlow
    }
    val manager = WallpaperManager.getInstance(context)
    val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) trySend(colors?.let(::needsLightText))
    }
    manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
    // Android analyse parfois l'image à ce moment-là : jamais sur le fil principal.
    trySend(withContext(Dispatchers.IO) { runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull() }?.let(::needsLightText))
    awaitClose { manager.removeOnColorsChangedListener(listener) }
}

@RequiresApi(Build.VERSION_CODES.O_MR1)
private fun needsLightText(c: WallpaperColors): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) c.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT == 0
    else ColorUtils.luminance(c.primaryColor.toArgb()) < 0.5

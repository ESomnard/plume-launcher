package com.plume.launcher.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.plume.launcher.model.LauncherDesign

@Composable
fun isDark(design: LauncherDesign?): Boolean = design?.dark ?: isSystemInDarkTheme()

/** Couleur d'un texte posé directement sur le fond. */
@Composable
fun inkOn(design: LauncherDesign?): Int = if (isDark(design)) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()

@Composable
fun PlumeTheme(design: LauncherDesign?, content: @Composable () -> Unit) {
    val dark = isDark(design)
    val accent = design?.let { Color(it.accent) } ?: Color(0xFF8C84FF)
    val scheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.Black,
            secondary = lerp(accent, Color.White, 0.3f),
            surface = Color(0xFF16161A),
            surfaceVariant = lerp(Color(0xFF22222A), accent, 0.12f),
            onSurface = Color(0xFFF2F2F5),
            onSurfaceVariant = Color(0xFFC5C5CF),
            background = Color(0xFF0E0E12),
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            secondary = lerp(accent, Color.Black, 0.2f),
            surface = Color(0xFFFDFDFF),
            surfaceVariant = lerp(Color(0xFFF0F0F4), accent, 0.10f),
            onSurface = Color(0xFF1A1A1F),
            onSurfaceVariant = Color(0xFF4A4A55),
            background = Color(0xFFF7F7FA),
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

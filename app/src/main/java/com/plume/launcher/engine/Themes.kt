package com.plume.launcher.engine

import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconColors
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.WallpaperStyle

/** Un look complet prêt à appliquer. */
data class Theme(val label: String, val emoji: String, val patch: DesignPatch)

/** Thèmes prêts de Plume : chacun règle tout ce qui se voit, sans toucher aux apps ni aux widgets. */
object Themes {
    val all: List<Theme> = listOf(
        theme("Néon rétro", "🌆", HomeLayout.GLASS, WallpaperStyle.SYNTHWAVE, 0xFFFF2BD6, FontStyle.DEFAULT, IconShape.ORIGINAL, ClockStyle.NEON, DockStyle.GLASS, 0.35f, 22, EffectLevel.MAX),
        theme("Zen", "🍃", HomeLayout.LIST, WallpaperStyle.AURORA, 0xFF9BE8C4, FontStyle.SERIF, IconShape.CIRCLE, ClockStyle.MINIMAL, DockStyle.NONE, 0.3f, 24, EffectLevel.SUBTLE),
        theme("Hacker", "💻", HomeLayout.TERMINAL, WallpaperStyle.CONSTELLATION, 0xFF39FF14, FontStyle.MONO, IconShape.ORIGINAL, ClockStyle.TERMINAL, DockStyle.NONE, 0.6f, 6, EffectLevel.SUBTLE, IconColors.TINTED),
        theme("Matrice", "🔴", HomeLayout.DOTS, WallpaperStyle.CONSTELLATION, 0xFFD71921, FontStyle.MONO, IconShape.CIRCLE, ClockStyle.DOTS, DockStyle.PILL, 0.5f, 26, EffectLevel.SUBTLE, IconColors.GRAY, labels = false),
        theme("Grand large", "🌊", HomeLayout.GLASS, WallpaperStyle.OCEAN, 0xFF00E5FF, FontStyle.DEFAULT, IconShape.CIRCLE, ClockStyle.BOLD, DockStyle.PILL, 0.25f, 30, EffectLevel.MAX),
        theme("Mosaïque", "🍱", HomeLayout.BENTO, WallpaperStyle.NEBULA, 0xFFB28CFF, FontStyle.DEFAULT, IconShape.SQUIRCLE, ClockStyle.BOLD, DockStyle.PILL, 0.45f, 28, EffectLevel.SUBTLE, labels = false),
        theme("Volcan", "🌋", HomeLayout.TILES, WallpaperStyle.LAVA, 0xFFFF6B35, FontStyle.CONDENSED, IconShape.ORIGINAL, ClockStyle.BOLD, DockStyle.NONE, 0.4f, 10, EffectLevel.MAX),
        theme("Bonbon", "🍬", HomeLayout.GLASS, WallpaperStyle.PASTEL, 0xFFE0568A, FontStyle.DEFAULT, IconShape.SQUIRCLE, ClockStyle.BOLD, DockStyle.PILL, 0.55f, 34, EffectLevel.SUBTLE),
        theme("Système solaire", "🪐", HomeLayout.ORBIT, WallpaperStyle.NEBULA, 0xFFFFC76B, FontStyle.DEFAULT, IconShape.CIRCLE, ClockStyle.ANALOG, DockStyle.GLASS, 0.3f, 26, EffectLevel.MAX, labels = false),
        theme("Papier", "📖", HomeLayout.TEXT, WallpaperStyle.PASTEL, 0xFF8A5A44, FontStyle.SERIF, IconShape.ORIGINAL, ClockStyle.MINIMAL, DockStyle.NONE, 0.6f, 8, EffectLevel.OFF),
    )

    private fun theme(
        label: String, emoji: String, layout: HomeLayout, wallpaper: WallpaperStyle, accent: Long, font: FontStyle, shape: IconShape,
        clock: ClockStyle, dock: DockStyle, glass: Float, corner: Int, effects: EffectLevel, colors: IconColors = IconColors.ORIGINAL, labels: Boolean = true,
    ) = Theme(
        label, emoji,
        DesignPatch(
            layout = layout, wallpaper = wallpaper, accent = accent.toInt(), font = font, iconShape = shape, clock = clock, dock = dock,
            glass = glass, corner = corner, effects = effects, iconColors = colors, showLabels = labels,
        ),
    )
}

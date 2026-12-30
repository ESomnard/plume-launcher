package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.Customization
import com.plume.launcher.model.Density
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.Interest
import com.plume.launcher.model.Style
import com.plume.launcher.model.ThemeMode
import com.plume.launcher.model.UsageSnapshot
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.WidgetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignEngineTest {

    private val green = 0xFF1DB954.toInt()
    private val pink = 0xFFE1306C.toInt()

    private val apps = listOf(
        AppEntry("com.google.android.dialer", "Téléphone", AppCategory.COMMUNICATION, null),
        AppEntry("com.google.android.apps.messaging", "Messages", AppCategory.COMMUNICATION, null),
        AppEntry("com.android.chrome", "Chrome", AppCategory.TOOLS, null),
        AppEntry("com.android.camera2", "Appareil photo", AppCategory.PHOTO, null),
        AppEntry("com.spotify.music", "Spotify", AppCategory.MEDIA, green),
        AppEntry("com.instagram.android", "Instagram", AppCategory.SOCIAL, pink),
        AppEntry("com.supercell.clashroyale", "Clash Royale", AppCategory.GAME, null),
        AppEntry("notion.id", "Notion", AppCategory.PRODUCTIVITY, null),
        AppEntry("com.strava", "Strava", AppCategory.HEALTH, null),
    )

    private fun hours(vararg pairs: Pair<Int, Int>) = IntArray(24).also { a -> pairs.forEach { (h, n) -> a[h] = n } }

    private val usage = UsageSnapshot(
        totalMs = mapOf(
            "com.instagram.android" to 20 * 3_600_000L,
            "com.spotify.music" to 30 * 3_600_000L,
            "notion.id" to 2 * 3_600_000L,
        ),
        launchesByHour = mapOf(
            "com.spotify.music" to hours(8 to 20, 18 to 5),
            "com.instagram.android" to hours(21 to 30),
            "notion.id" to hours(9 to 10),
        ),
        days = 14,
    )

    @Test
    fun withoutUsageEssentialsGoToDock() {
        val design = DesignEngine.build(Answers(density = Density.AIRY), apps, UsageSnapshot())
        assertEquals(4, design.dockApps.size)
        assertEquals("com.google.android.dialer", design.dockApps[0])
        assertEquals("com.google.android.apps.messaging", design.dockApps[1])
        assertTrue(design.insights.any { it.contains("statistiques") })
    }

    @Test
    fun interestsBoostRankingWithoutUsage() {
        val design = DesignEngine.build(Answers(interests = setOf(Interest.SPORT)), apps, UsageSnapshot())
        val strava = design.ranking.indexOf("com.strava")
        val notion = design.ranking.indexOf("notion.id")
        assertTrue(strava < notion)
    }

    @Test
    fun usageDrivesRanking() {
        val design = DesignEngine.build(Answers(), apps, usage)
        assertEquals("com.spotify.music", design.ranking.first())
        assertTrue(design.insights.any { it.contains("Spotify") })
    }

    @Test
    fun focusModeKeepsDistractionsOffHome() {
        val design = DesignEngine.build(Answers(focusMode = true), apps, usage)
        val shown = design.dockApps + design.homeApps
        assertFalse("com.instagram.android" in shown)
        assertFalse("com.supercell.clashroyale" in shown)
        assertTrue(WidgetType.SCREEN_TIME in design.widgets)
    }

    @Test
    fun musicWidgetAddedForHeavyListener() {
        val design = DesignEngine.build(Answers(widgets = setOf(WidgetType.CLOCK)), apps, usage)
        assertTrue(WidgetType.MUSIC in design.widgets)
        assertEquals("com.spotify.music", design.musicApp)
        assertEquals(WidgetType.CLOCK, design.widgets.first())
    }

    @Test
    fun removedWidgetIsNotAddedBack() {
        val answers = Answers(widgets = setOf(WidgetType.CLOCK))
        val design = DesignEngine.build(answers, apps, usage, custom = Customization(widgetsOff = setOf(WidgetType.MUSIC)))
        assertFalse(WidgetType.MUSIC in design.widgets)
        assertFalse(design.insights.any { it.contains("Musique") })
        // Remis à la main : le choix explicite gagne.
        val back = DesignEngine.build(answers.copy(widgets = setOf(WidgetType.MUSIC)), apps, usage, custom = Customization(widgetsOff = setOf(WidgetType.MUSIC)))
        assertTrue(WidgetType.MUSIC in back.widgets)
    }

    @Test
    fun styleWithoutWidgetsPromisesNone() {
        val design = DesignEngine.build(Answers(widgets = setOf(WidgetType.CLOCK)), apps, usage, custom = Customization(layout = HomeLayout.ORBIT))
        assertEquals(listOf(WidgetType.CLOCK), design.widgets)
        assertFalse(design.insights.any { it.contains("Widget") })
    }

    @Test
    fun widgetsFollowTheChosenOrder() {
        val answers = Answers(widgets = setOf(WidgetType.CLOCK, WidgetType.BATTERY, WidgetType.WEATHER, WidgetType.NOTE))
        val design = DesignEngine.build(
            answers, apps, UsageSnapshot(), custom = Customization(widgetOrder = listOf(WidgetType.WEATHER, WidgetType.MOON, WidgetType.NOTE)),
        )
        assertEquals(listOf(WidgetType.CLOCK, WidgetType.WEATHER, WidgetType.NOTE, WidgetType.BATTERY), design.widgets)
    }

    @Test
    fun accentComesFromFavouriteAppIcons() {
        val design = DesignEngine.build(Answers(style = Style.AUTO, themeMode = ThemeMode.DARK, wallpaper = WallpaperStyle.SYSTEM), apps, usage)
        val hue = ColorUtils.toHsv(design.accent)[0]
        val spotifyHue = ColorUtils.toHsv(green)[0]
        assertEquals(spotifyHue.toDouble(), hue.toDouble(), 15.0)
    }

    @Test
    fun minimalStyleIsAlmostGrey() {
        val design = DesignEngine.build(Answers(style = Style.MINIMAL), apps, usage)
        assertTrue(ColorUtils.toHsv(design.accent)[1] < 0.15f)
    }

    @Test
    fun densityControlsColumnsAndDock() {
        val compact = DesignEngine.build(Answers(density = Density.COMPACT), apps, usage)
        assertEquals(6, compact.columns)
        assertEquals(5, compact.dockApps.size)
        val large = DesignEngine.build(Answers(density = Density.LARGE), apps, usage)
        assertEquals(3, large.columns)
        assertEquals(4, large.dockApps.size)
    }

    @Test
    fun themeModeMapsToDarkFlag() {
        val sys = WallpaperStyle.SYSTEM
        assertEquals(true, DesignEngine.build(Answers(themeMode = ThemeMode.DARK, wallpaper = sys), apps, usage).dark)
        assertEquals(false, DesignEngine.build(Answers(themeMode = ThemeMode.LIGHT, wallpaper = sys), apps, usage).dark)
        assertEquals(null, DesignEngine.build(Answers(themeMode = ThemeMode.SYSTEM, wallpaper = sys), apps, usage).dark)
    }

    @Test
    fun suggestionsDependOnHour() {
        val ranking = DesignEngine.rank(Answers(), apps, usage)
        assertEquals("com.spotify.music", DesignEngine.suggestionsFor(8, usage, ranking).first())
        assertEquals("com.instagram.android", DesignEngine.suggestionsFor(21, usage, ranking).first())
        assertEquals(4, DesignEngine.suggestionsFor(3, usage, ranking).size)
    }

    @Test
    fun wallpaperRecommendationFollowsProfile() {
        fun rec(a: Answers, u: UsageSnapshot = UsageSnapshot()) = DesignEngine.recommendWallpaper(a, apps, u).first
        assertEquals(WallpaperStyle.PASTEL, rec(Answers(themeMode = ThemeMode.LIGHT)))
        assertEquals(WallpaperStyle.SYNTHWAVE, rec(Answers(interests = setOf(Interest.GAMES))))
        assertEquals(WallpaperStyle.OCEAN, rec(Answers(interests = setOf(Interest.SPORT))))
        assertEquals(WallpaperStyle.LAVA, rec(Answers(interests = setOf(Interest.CREATIVE), style = Style.COLORFUL)))
        assertEquals(WallpaperStyle.CONSTELLATION, rec(Answers(interests = setOf(Interest.WORK), style = Style.MINIMAL)))
        // Utilisation surtout à 23h → oiseau de nuit.
        val night = UsageSnapshot(launchesByHour = mapOf("x" to hours(23 to 99)))
        assertEquals(WallpaperStyle.NEBULA, rec(Answers(), night))
    }

    @Test
    fun wallpaperDrivesDesign() {
        val d = DesignEngine.build(Answers(wallpaper = WallpaperStyle.SYNTHWAVE, themeMode = ThemeMode.LIGHT), apps, usage)
        assertEquals(WallpaperStyle.SYNTHWAVE, d.wallpaper)
        assertEquals(true, d.dark) // le fond synthwave impose le sombre
        assertEquals(3, d.palette.size)
        val paletteHues = WallpaperStyle.SYNTHWAVE.palette.map { ColorUtils.toHsv(it)[0] }
        val accentHue = ColorUtils.toHsv(d.accent)[0]
        assertTrue(paletteHues.any { kotlin.math.abs(it - accentHue) < 20f })
        assertTrue(d.insights.any { it.contains("Synthwave") })
    }

    @Test
    fun autoWallpaperIsRecommended() {
        val d = DesignEngine.build(Answers(interests = setOf(Interest.SPORT)), apps, UsageSnapshot())
        assertEquals(d.recommendedWallpaper, d.wallpaper)
        assertEquals(WallpaperStyle.OCEAN, d.wallpaper)
    }

    @Test
    fun closestByHuePicksMatchingColor() {
        val pal = listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt())
        assertEquals(0xFF00FF00.toInt(), DesignEngine.closestByHue(pal, 0xFF22DD44.toInt()))
        assertEquals(0xFFFF0000.toInt(), DesignEngine.closestByHue(pal, null))
    }

    @Test
    fun suggestionsSkipDockApps() {
        val ranking = DesignEngine.rank(Answers(), apps, usage)
        val exclude = setOf("com.spotify.music")
        val s = DesignEngine.suggestionsFor(8, usage, ranking, 4, exclude)
        assertFalse("com.spotify.music" in s)
        assertEquals(4, s.size)
    }

    @Test
    fun peakHourAndDuration() {
        assertEquals(21, DesignEngine.peakHour(usage))
        assertEquals("1 h 05", DesignEngine.formatDuration(65 * 60_000L))
        assertEquals("45 min", DesignEngine.formatDuration(45 * 60_000L))
        assertEquals("2 h", DesignEngine.formatDuration(120 * 60_000L))
    }

    @Test
    fun emptyPhoneDoesNotCrash() {
        val design = DesignEngine.build(Answers(), emptyList(), UsageSnapshot())
        assertTrue(design.dockApps.isEmpty())
        assertTrue(design.homeApps.isEmpty())
    }

    @Test
    fun homeFallsAsleepOnlyWhenNothingImportantMoves() {
        fun sleeps(w: WallpaperStyle, l: HomeLayout, e: EffectLevel) =
            DesignEngine.build(Answers(wallpaper = w), apps, usage, custom = Customization(layout = l, effects = e)).sleeps
        // Fond animé et effets au maximum : il vit toujours.
        assertFalse(sleeps(WallpaperStyle.SYNTHWAVE, HomeLayout.LIST, EffectLevel.MAX))
        assertTrue(sleeps(WallpaperStyle.SYNTHWAVE, HomeLayout.LIST, EffectLevel.SUBTLE))
        // Fond du téléphone : rien à animer, sauf dans les styles où les apps bougent.
        assertTrue(sleeps(WallpaperStyle.SYSTEM, HomeLayout.LIST, EffectLevel.MAX))
        assertFalse(sleeps(WallpaperStyle.SYSTEM, HomeLayout.ORBIT, EffectLevel.MAX))
        assertTrue(sleeps(WallpaperStyle.SYSTEM, HomeLayout.ORBIT, EffectLevel.SUBTLE))
    }

    @Test
    fun phoneWallpaperKeepsTextReadable() {
        val design = DesignEngine.build(Answers(wallpaper = WallpaperStyle.SYSTEM), apps, usage)
        fun on(night: Boolean, wallpaperDark: Boolean?) = DesignEngine.onPhoneWallpaper(design, night, wallpaperDark)
        // Fond sombre : texte clair, même en plein jour.
        assertEquals(true, on(night = false, wallpaperDark = true).dark)
        assertFalse(on(night = false, wallpaperDark = true).veiled)
        // Fond clair : texte foncé, et un accent qui se voit sur du clair.
        val day = on(night = false, wallpaperDark = false)
        assertEquals(false, day.dark)
        (day.palette + day.accent).forEach { assertTrue(ColorUtils.contrast(it, 0xFFFAFAFA.toInt()) >= 4.5) }
        // Fond clair la nuit : on reste en mode nuit, avec un voile.
        assertEquals(true, on(night = true, wallpaperDark = false).dark)
        assertTrue(on(night = true, wallpaperDark = false).veiled)
        // Luminosité inconnue : comme le téléphone.
        assertEquals(false, on(night = false, wallpaperDark = null).dark)
        assertFalse(on(night = true, wallpaperDark = null).veiled)
        // Les fonds de Plume ont déjà leurs couleurs.
        val plume = DesignEngine.build(Answers(wallpaper = WallpaperStyle.PASTEL), apps, usage)
        assertTrue(DesignEngine.onPhoneWallpaper(plume, night = true, wallpaperDark = true) === plume)
    }
}

package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.Mood
import com.plume.launcher.model.PhotoAnalysis
import com.plume.launcher.model.UsageSnapshot
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoAnalyzerTest {
    private val w = 30
    private val h = 60

    private fun image(f: (x: Int, y: Int) -> Int) = IntArray(w * h) { f(it % w, it / w) }

    @Test
    fun sunsetIsWarmAndDarkTextOnLight() {
        // Coucher de soleil : orange vif en haut, rose en bas, assez lumineux.
        val img = image { _, y -> if (y < h / 2) 0xFFFF9A3C.toInt() else 0xFFFF5C8A.toInt() }
        val a = PhotoAnalyzer.analyze(img, w, h)
        assertEquals(3, a.palette.size)
        val hue = ColorUtils.toHsv(a.palette.first())[0]
        assertTrue("teinte chaude attendue, obtenu $hue", hue < 60f || hue > 300f)
        assertTrue(a.mood == Mood.WARM || a.mood == Mood.VIVID)
    }

    @Test
    fun nightPhotoIsNight() {
        val img = image { x, y -> if ((x * 7 + y * 13) % 97 == 0) 0xFFFFFFFF.toInt() else 0xFF05060A.toInt() }
        val a = PhotoAnalyzer.analyze(img, w, h)
        assertEquals(Mood.NIGHT, a.mood)
        assertFalse(a.isLight)
    }

    @Test
    fun greyPhotoIsSoftWithNeutralPalette() {
        val img = image { x, _ -> if (x % 2 == 0) 0xFFB0B0B0.toInt() else 0xFFC0C0C0.toInt() }
        val a = PhotoAnalyzer.analyze(img, w, h)
        assertEquals(Mood.SOFT, a.mood)
        assertTrue(a.isLight)
        assertEquals(3, a.palette.size)
    }

    @Test
    fun clockGoesToCalmestTopZone() {
        // Haut de l'image : damier très chargé à gauche et au centre, uni à droite.
        val img = image { x, y ->
            if (y < h / 2 && x < 2 * w / 3) (if ((x + y) % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            else 0xFF3060A0.toInt()
        }
        val a = PhotoAnalyzer.analyze(img, w, h)
        assertEquals(Zone.END, a.clockAlign)
        assertTrue(a.busyness > 0.3f)
    }

    @Test
    fun paletteHasDistinctMajorHues() {
        val img = image { x, _ -> if (x < w / 2) 0xFF1E88E5.toInt() else 0xFF43A047.toInt() }
        val p = PhotoAnalyzer.palette(img)
        val hues = p.take(2).map { ColorUtils.toHsv(it)[0] }
        assertTrue(hues.any { it in 190f..230f })
        assertTrue(hues.any { it in 100f..140f })
    }

    @Test
    fun serializationRoundTrip() {
        val a = PhotoAnalysis(listOf(1, -2, 3), 0.42f, 0.3f, Zone.CENTER, Mood.COOL)
        assertEquals(a, PhotoAnalysis.parse(a.serialize()))
        assertNull(PhotoAnalysis.parse("n'importe quoi"))
    }

    @Test
    fun photoDrivesDesign() {
        val photo = PhotoAnalysis(listOf(0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFFFC107.toInt()), 0.8f, 0.6f, Zone.START, Mood.COOL)
        val d = DesignEngine.build(Answers(wallpaper = WallpaperStyle.PHOTO), emptyList(), UsageSnapshot(), photo)
        assertEquals(WallpaperStyle.PHOTO, d.wallpaper)
        assertEquals(photo, d.photo)
        assertEquals(false, d.dark) // photo claire → thème clair, texte foncé
        val hue = ColorUtils.toHsv(d.accent)[0]
        assertEquals(ColorUtils.toHsv(photo.palette[0])[0].toDouble(), hue.toDouble(), 10.0)
        assertTrue(d.insights.any { it.contains("ta photo") })
    }

    @Test
    fun photoWithoutAnalysisFallsBackToRecommended() {
        val d = DesignEngine.build(Answers(wallpaper = WallpaperStyle.PHOTO), emptyList(), UsageSnapshot(), null)
        assertEquals(d.recommendedWallpaper, d.wallpaper)
        assertNull(d.photo)
    }
}

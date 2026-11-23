package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.PhotoAnalysis
import com.plume.launcher.model.UsageSnapshot
import com.plume.launcher.model.WallpaperStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class IconLayoutTest {
    private val w = 48
    private val h = 104
    private val apps = (1..10).map { "app$it" }

    /** Ciel bleu uni avec un gros soleil orange au milieu de l'écran. */
    private fun sunPhoto(): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        if (hypot((x - w / 2.0), (y - h * 0.55)) < 11) 0xFFFF8A00.toInt() else 0xFF3A6EA5.toInt()
    }

    @Test
    fun saliencyHighlightsTheSubject() {
        val s = PhotoAnalyzer.saliency(sunPhoto(), w, h)
        assertEquals(PhotoAnalysis.GRID_W * PhotoAnalysis.GRID_H, s.size)
        val gw = PhotoAnalysis.GRID_W
        val center = s[(PhotoAnalysis.GRID_H * 55 / 100) * gw + gw / 2]
        val corner = s[2 * gw + 1]
        assertTrue("le soleil doit ressortir ($center vs $corner)", center > corner + 0.3f)
    }

    @Test
    fun iconsAvoidTheSubjectAndHugIt() {
        val sal = PhotoAnalyzer.saliency(sunPhoto(), w, h)
        val res = IconLayout.place(sal, apps)
        assertEquals(IconLayout.Strategy.AROUND_SUBJECT, res.strategy)
        assertTrue(res.spots.size >= 6)
        val sunX = 0.5f
        val sunY = 0.55f
        val sunR = 11f / w // rayon en fraction de largeur
        for (s in res.spots) {
            // Distance en « largeurs d'écran » (y converti avec le ratio de l'image).
            val d = hypot((s.x - sunX).toDouble(), ((s.y - sunY) * h / w).toDouble())
            assertTrue("icône sur le soleil : $s", d > sunR * 0.9)
            assertTrue(s.y in 0.30f..0.74f)
        }
        // La plupart des icônes encadrent le soleil plutôt que de fuir dans les coins.
        val near = res.spots.count { hypot((it.x - sunX).toDouble(), ((it.y - sunY) * h / w).toDouble()) < sunR * 3.2 }
        assertTrue("icônes proches du soleil : $near/${res.spots.size}", near >= res.spots.size / 2)
    }

    @Test
    fun iconsDoNotOverlap() {
        val res = IconLayout.place(PhotoAnalyzer.saliency(sunPhoto(), w, h), apps)
        for (a in res.spots) for (b in res.spots) if (a !== b) {
            val d = hypot(((a.x - b.x) * PhotoAnalysis.GRID_W).toDouble(), ((a.y - b.y) * PhotoAnalysis.GRID_H).toDouble())
            assertTrue("trop proches : $a $b", d >= 2.5)
        }
    }

    @Test
    fun mostImportantAppIsFirstInReadingOrder() {
        val res = IconLayout.place(PhotoAnalyzer.saliency(sunPhoto(), w, h), apps)
        assertEquals("app1", res.spots.first().packageName)
        val first = res.spots.first()
        assertTrue(res.spots.all { it.y >= first.y - 0.1f })
    }

    @Test
    fun flatImageUsesCalmLines() {
        val res = IconLayout.place(List(PhotoAnalysis.GRID_W * PhotoAnalysis.GRID_H) { 0f }, apps)
        assertEquals(IconLayout.Strategy.ALONG_LINES, res.strategy)
        assertTrue(res.spots.isNotEmpty())
    }

    @Test
    fun engineProducesSpotsOnlyForPhotoWithLayoutOn() {
        val entries = apps.map { AppEntry(it, it, AppCategory.OTHER, null) }
        val photo = PhotoAnalyzer.analyze(sunPhoto(), w, h)
        val on = DesignEngine.build(Answers(wallpaper = WallpaperStyle.PHOTO), entries, UsageSnapshot(), photo)
        assertTrue(on.iconSpots.isNotEmpty())
        assertTrue(on.insights.any { it.contains("icônes") })
        val off = DesignEngine.build(Answers(wallpaper = WallpaperStyle.PHOTO, photoLayout = false), entries, UsageSnapshot(), photo)
        assertTrue(off.iconSpots.isEmpty())
        val aurora = DesignEngine.build(Answers(wallpaper = WallpaperStyle.AURORA), entries, UsageSnapshot(), photo)
        assertTrue(aurora.iconSpots.isEmpty())
    }

    @Test
    fun saliencySurvivesSerialization() {
        val a = PhotoAnalyzer.analyze(sunPhoto(), w, h)
        val b = PhotoAnalysis.parse(a.serialize())!!
        assertEquals(a.saliency.size, b.saliency.size)
        assertEquals(a.saliency[100], b.saliency[100], 0.01f)
    }
}

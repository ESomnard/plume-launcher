package com.plume.launcher.data

import com.plume.launcher.engine.DesignPatch
import com.plume.launcher.engine.Theme
import com.plume.launcher.engine.Themes
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.WallpaperStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeCodecTest {
    @Test
    fun everyReadyThemeSurvivesSharing() {
        Themes.all.forEach { t ->
            val back = ThemeCodec.find("Salut ! " + ThemeCodec.share(t) + "\nÀ plus")!!
            assertEquals(t.label, back.label)
            assertEquals(t.emoji, back.emoji)
            assertEquals(t.patch, back.patch)
        }
    }

    @Test
    fun badTextIsRefused() {
        assertNull(ThemeCodec.find("bonjour"))
        assertNull(ThemeCodec.find("plume-theme:pasdubase64valide"))
        assertNull(ThemeCodec.find(""))
    }

    @Test
    fun photoAndFreeCanvasStayOnThePhone() {
        val t = Theme("À moi", "🎨", DesignPatch(layout = HomeLayout.FREE, wallpaper = WallpaperStyle.PHOTO, columns = 5))
        val back = ThemeCodec.find(ThemeCodec.share(t))!!
        assertNull(back.patch.layout)
        assertNull(back.patch.wallpaper)
        assertEquals(5, back.patch.columns)
        assertEquals("À moi", back.label)
    }

    @Test
    fun longNamesAreCut() {
        val t = Theme("x".repeat(500), "🎨", DesignPatch(columns = 4))
        assertEquals(40, ThemeCodec.fromJson(ThemeCodec.toJson(t)).label.length)
    }
}

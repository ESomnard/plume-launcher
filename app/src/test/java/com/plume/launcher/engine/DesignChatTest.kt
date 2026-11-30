package com.plume.launcher.engine

import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.Customization
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.WallpaperStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignChatTest {
    @Test fun hackerStyle() {
        val p = DesignChat.interpret("Je veux un style hacker, vert !")
        assertEquals(HomeLayout.TERMINAL, p.layout)
        assertEquals(FontStyle.MONO, p.font)
        assertEquals(0xFF6BCB77.toInt(), p.accent)
        assertEquals(WallpaperStyle.CONSTELLATION, p.wallpaper)
    }

    @Test fun zenAndOcean() {
        val p = DesignChat.interpret("zen, ambiance océan avec icônes rondes")
        assertEquals(HomeLayout.LIST, p.layout)
        assertEquals(WallpaperStyle.OCEAN, p.wallpaper)
        assertEquals(IconShape.CIRCLE, p.iconShape)
        assertEquals(EffectLevel.SUBTLE, p.effects)
    }

    @Test fun noFalsePositives() {
        // « arrondi » ne doit pas donner des icônes rondes, « ouvert » pas du vert, « beau » pas l'océan.
        val p = DesignChat.interpret("un accueil beau et ouvert, cartes très arrondies")
        assertTrue(p.iconShape != IconShape.CIRCLE)
        assertNull(p.accent)
        assertNull(p.wallpaper)
    }

    @Test fun retroAndClock() {
        val p = DesignChat.interpret("néon rétro années 80 avec horloge à aiguilles, 5 colonnes")
        assertEquals(WallpaperStyle.SYNTHWAVE, p.wallpaper)
        assertEquals(ClockStyle.ANALOG, p.clock)
        assertEquals(5, p.columns)
    }

    @Test fun unknownGivesHelp() {
        val p = DesignChat.interpret("bonjour")
        assertTrue(p.isEmpty)
        assertTrue(p.reply.isNotBlank())
    }

    @Test fun applyClampsAndKeeps() {
        val base = Customization(font = FontStyle.SERIF, columns = 4)
        val c = DesignPatch(iconSize = 9f, corner = -3, layout = HomeLayout.BENTO).applyTo(base)
        assertEquals(1.5f, c.iconSize)
        assertEquals(0, c.corner)
        assertEquals(HomeLayout.BENTO, c.layout)
        assertEquals(FontStyle.SERIF, c.font)
        assertEquals(4, c.columns)
    }

    @Test fun colors() {
        assertEquals(0xFF7B5CFF.toInt(), DesignChat.parseColor("#7b5cff"))
        assertNull(DesignChat.parseColor("violet"))
        assertEquals(FontStyle.CURSIVE, DesignChat.parseEnum<FontStyle>("cursive"))
    }

    @Test fun promptListsSettings() {
        assertTrue(DesignChat.systemPrompt.contains("SYNTHWAVE"))
        assertTrue(!DesignChat.systemPrompt.contains("PHOTO ("))
    }

    @Test fun leftHandedBigPhone() {
        val p = DesignChat.interpret("fait moi un design je suis gaucher et j'ai un grand téléphone c'est chiant")
        assertEquals(true, p.leftHanded)
        assertEquals(HomeLayout.LIST, p.layout)
        assertTrue((p.iconSize ?: 0f) > 1f)
    }

    @Test fun keyFormat() {
        assertTrue(com.plume.launcher.data.DesignAssistant.formatProblem("sk-ant-oat01-abc")!!.contains("abonnement"))
        assertNull(com.plume.launcher.data.DesignAssistant.formatProblem("sk-ant-api03-abcdef"))
        assertTrue(com.plume.launcher.data.DesignAssistant.formatProblem("bonjour") != null)
    }
}

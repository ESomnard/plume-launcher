package com.plume.launcher.engine

import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.Customization
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconColors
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

    /** Mots qui contiennent un mot-clé sans le vouloir dire. */
    @Test fun wholeWordsOnly() {
        assertNull(DesignChat.interpret("j'aimerais une feuille de route").wallpaper.takeIf { it == WallpaperStyle.OCEAN || it == WallpaperStyle.LAVA })
        assertNull(DesignChat.interpret("mets 180 widgets").wallpaper)
        assertNull(DesignChat.interpret("fais simplement au mieux").layout)
        assertNull(DesignChat.interpret("je veux un texte plus grand").layout)
        assertNull(DesignChat.interpret("un code couleur").layout)
    }

    @Test fun iconColours() {
        assertEquals(IconColors.TINTED, DesignChat.interpret("des icônes assorties au fond").iconColors)
        assertEquals(IconColors.TINTED, DesignChat.interpret("icônes toutes teintées en violet").iconColors)
        assertEquals(IconColors.GRAY, DesignChat.interpret("en noir et blanc").iconColors)
        assertEquals(IconColors.ORIGINAL, DesignChat.interpret("remets les icônes en couleurs").iconColors)
        // Une teinte demandée pour l'ensemble change la couleur principale, pas les icônes.
        val hue = DesignChat.interpret("une teinte bleue")
        assertNull(hue.iconColors)
        assertTrue(hue.accent != null)
    }

    @Test fun iconsInCircleAreNotOrbit() {
        val p = DesignChat.interpret("des icônes en cercle")
        assertNull(p.layout)
        assertEquals(IconShape.CIRCLE, p.iconShape)
        assertEquals(HomeLayout.ORBIT, DesignChat.interpret("mes applis qui tournent en orbite").layout)
    }

    @Test fun lightAndDarkColours() {
        val light = DesignChat.interpret("en bleu clair")
        assertNull(light.wallpaper)
        val dark = DesignChat.interpret("en bleu foncé")
        val base = DesignChat.interpret("en bleu").accent!!
        assertTrue(ColorUtils.toHsv(light.accent!!)[1] < ColorUtils.toHsv(base)[1])
        assertTrue(ColorUtils.toHsv(dark.accent!!)[2] < ColorUtils.toHsv(base)[2])
        assertEquals(WallpaperStyle.PASTEL, DesignChat.interpret("un thème clair").wallpaper)
        assertEquals(WallpaperStyle.CONSTELLATION, DesignChat.interpret("un thème sombre").wallpaper)
    }

    @Test fun biggerClockIsNotBiggerIcons() {
        val now = DesignChat.Now(iconSize = 1f, clockSize = 1f)
        val p = DesignChat.interpret("horloge plus grande", now)
        assertEquals(1.2f, p.clockSize!!, 0.01f)
        assertNull(p.iconSize)
        val both = DesignChat.interpret("horloge plus petite et icônes plus grandes", now)
        assertEquals(0.8f, both.clockSize!!, 0.01f)
        assertEquals(1.2f, both.iconSize!!, 0.01f)
        assertEquals(0.8f, DesignChat.interpret("les icônes sont trop grosses", now).iconSize!!, 0.01f)
    }

    @Test fun refusalsAreRespected() {
        assertNull(DesignChat.interpret("sans néon").layout)
        assertNull(DesignChat.interpret("pas de rouge").accent)
        assertEquals(0xFF4D96FF.toInt(), DesignChat.interpret("bleu, pas de rouge").accent)
        assertEquals(EffectLevel.OFF, DesignChat.interpret("sans animations").effects)
        assertEquals(EffectLevel.SUBTLE, DesignChat.interpret("moins d'effets").effects)
        assertEquals(DockStyle.NONE, DesignChat.interpret("enlève le dock").dock)
        assertEquals(HomeLayout.TEXT, DesignChat.interpret("sans icônes").layout)
    }

    @Test fun adjustsFromCurrentValues() {
        val now = DesignChat.Now(glass = 0.5f, corner = 20)
        assertEquals(0.35f, DesignChat.interpret("plus transparent", now).glass!!, 0.01f)
        assertEquals(30, DesignChat.interpret("des cartes plus arrondies", now).corner)
        assertEquals(6, DesignChat.interpret("six icônes par ligne").columns)
    }

    @Test fun moreOrFewerColumns() {
        val now = DesignChat.Now(columns = 5)
        assertEquals(6, DesignChat.interpret("plus de colonnes", now).columns)
        assertEquals(6, DesignChat.interpret("plus d'icônes par ligne", now).columns)
        assertEquals(4, DesignChat.interpret("une colonne de moins", now).columns)
        assertEquals(4, DesignChat.interpret("moins d'applis par ligne", now).columns)
    }

    /** « Plus transparent » alors que c'est déjà au maximum : jamais « Opacité cartes : -10 % ». */
    @Test fun announcesOnlyWhatIsPossible() {
        val glass = DesignChat.interpret("plus transparent", DesignChat.Now(glass = 0.05f)).bounded()
        assertEquals(listOf("Opacité cartes : 5 %"), glass.summary())
        val icons = DesignChat.interpret("icônes plus grandes", DesignChat.Now(iconSize = 1.5f)).bounded()
        assertEquals(listOf("Taille icônes : 150 %"), icons.summary())
        assertEquals(7, DesignChat.interpret("plus de colonnes", DesignChat.Now(columns = 7)).bounded().columns)
    }

    @Test fun surpriseGivesACompleteTheme() {
        val p = DesignChat.interpret("surprends-moi !")
        assertTrue(Themes.all.any { it.patch == p.copy(reply = "") })
    }

    @Test fun themesAreComplete() {
        assertEquals(Themes.all.size, Themes.all.map { it.label }.distinct().size)
        Themes.all.forEach { t ->
            assertTrue(t.label, t.patch.layout != null && t.patch.wallpaper != null && t.patch.accent != null && t.patch.font != null)
            assertTrue(t.label, t.patch.layout != HomeLayout.FREE && t.patch.wallpaper != WallpaperStyle.PHOTO)
        }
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
        val c = DesignPatch(iconSize = 9f, corner = -3, layout = HomeLayout.BENTO).bounded().applyTo(base)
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

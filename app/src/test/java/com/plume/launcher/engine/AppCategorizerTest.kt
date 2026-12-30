package com.plume.launcher.engine

import com.plume.launcher.model.AppCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppCategorizerTest {

    private fun cat(pkg: String, label: String, android: Int = -1) = AppCategorizer.categorize(pkg, label, android)

    @Test
    fun knownApps() {
        assertEquals(AppCategory.COMMUNICATION, cat("com.whatsapp", "WhatsApp"))
        assertEquals(AppCategory.SOCIAL, cat("com.instagram.android", "Instagram"))
        assertEquals(AppCategory.SOCIAL, cat("com.zhiliaoapp.musically", "TikTok"))
        assertEquals(AppCategory.MEDIA, cat("com.spotify.music", "Spotify"))
        assertEquals(AppCategory.MEDIA, cat("com.google.android.youtube", "YouTube"))
        assertEquals(AppCategory.PHOTO, cat("com.google.android.apps.photos", "Photos"))
        assertEquals(AppCategory.TRAVEL, cat("com.waze", "Waze"))
        assertEquals(AppCategory.TRAVEL, cat("com.sncf.connect", "SNCF Connect"))
        assertEquals(AppCategory.HEALTH, cat("com.strava", "Strava"))
        assertEquals(AppCategory.SHOPPING, cat("fr.vinted", "Vinted"))
        assertEquals(AppCategory.FINANCE, cat("com.revolut.revolut", "Revolut"))
        assertEquals(AppCategory.PRODUCTIVITY, cat("notion.id", "Notion"))
        assertEquals(AppCategory.TOOLS, cat("com.android.chrome", "Chrome"))
        assertEquals(AppCategory.GAME, cat("com.supercell.clashroyale", "Clash Royale"))
    }

    @Test
    fun transportIsTravelNotSport() {
        assertEquals(AppCategory.TRAVEL, cat("fr.transport.app", "Bus"))
    }

    /** Ranger une banque ou Booking dans les jeux les cacherait en mode concentration. */
    @Test
    fun lookalikesAreNotMistaken() {
        assertEquals(AppCategory.TRAVEL, cat("com.booking", "Booking.com : hôtels et voyages"))
        assertEquals(AppCategory.FINANCE, cat("com.acme.banking.mobile", "Acme Bank"))
        assertEquals(AppCategory.TRAVEL, cat("com.paybyphone", "PayByPhone"))
        assertEquals(AppCategory.TRAVEL, cat("com.acme.parking.app", "Parkings"))
        assertEquals(AppCategory.TRAVEL, cat("com.acme.passport", "Mon passeport"))
        assertEquals(AppCategory.PHOTO, cat("com.joeware.android.gpulumera", "Candy Camera"))
        assertEquals(AppCategory.TOOLS, cat("com.acme.vault", "Password Manager"))
        assertEquals(AppCategory.COMMUNICATION, cat("com.facebook.orca", "Messenger"))
        assertEquals(AppCategory.COMMUNICATION, cat("com.android.phone", "Phone"))
        assertEquals(AppCategory.SOCIAL, cat("com.facebook.katana", "Facebook"))
        assertEquals(AppCategory.GAME, cat("com.king.candycrushsaga", "Candy Crush Saga"))
        assertEquals(AppCategory.PRODUCTIVITY, cat("com.microsoft.office.word", "Word"))
    }

    @Test
    fun declaredGamesWinOverTheirName() {
        assertEquals(AppCategory.GAME, cat("com.studio.idlebank", "Idle Bank Tycoon", android = 0))
        assertEquals(AppCategory.GAME, cat("com.studio.radio", "Radio Player Story", android = 0))
    }

    @Test
    fun fallsBackToAndroidCategory() {
        assertEquals(AppCategory.GAME, cat("com.unknown.xyz", "Zork", android = 0))
        assertEquals(AppCategory.NEWS, cat("com.unknown.abc", "Abc", android = 5))
        assertEquals(AppCategory.OTHER, cat("com.unknown.abc", "Abc", android = -1))
    }

    @Test
    fun essentials() {
        assertEquals(0, AppCategorizer.essentialRank("com.google.android.dialer", "Téléphone"))
        assertEquals(1, AppCategorizer.essentialRank("com.google.android.apps.messaging", "Messages"))
        assertEquals(2, AppCategorizer.essentialRank("com.android.chrome", "Chrome"))
        assertEquals(3, AppCategorizer.essentialRank("com.android.camera2", "Appareil photo"))
        assertNull(AppCategorizer.essentialRank("com.spotify.music", "Spotify"))
    }
}

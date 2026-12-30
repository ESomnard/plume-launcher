package com.plume.launcher.engine

import com.plume.launcher.engine.AppSearch.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {
    private val items = listOf(
        Item("maps", listOf("Google Maps"), "Voyages & cartes"),
        Item("meteo", listOf("Météo"), "Lecture & infos"),
        Item("messages", listOf("Messages"), "Messages & appels"),
        Item("messenger", listOf("Messenger"), "Réseaux sociaux"),
        Item("spotify", listOf("Spotify"), "Musique & vidéo"),
        Item("tel", listOf("Boulot", "Téléphone"), "Messages & appels"),
        Item("oeuvre", listOf("Chef-d'œuvre"), "Autres"),
    )

    private fun find(q: String, rank: Map<String, Int> = emptyMap()) = AppSearch.search(q, items, rank)

    @Test
    fun ignoresAccentsCaseAndPunctuation() {
        assertEquals("meteo", find("meteo").first())
        assertEquals("meteo", find("MÉTÉO").first())
        assertEquals("oeuvre", find("oeuvre").first())
        assertEquals("oeuvre", find("chef d").first())
    }

    @Test
    fun understandsWordStartsAndInitials() {
        assertEquals("maps", find("maps").first())
        assertEquals("maps", find("goo map").first())
        assertEquals("maps", find("gm").first())
        assertTrue(find("map goo").isEmpty())
    }

    @Test
    fun toleratesTypos() {
        assertEquals("spotify", find("spotfy").first())
        assertEquals("spotify", find("sptoify").first())
        assertEquals("messenger", find("messanger").first())
        // Trop court pour deviner, ou première lettre différente : pas de résultat farfelu.
        assertTrue(find("spx").isEmpty())
        assertTrue(find("notify").isEmpty())
    }

    @Test
    fun renamedAppsKeepTheirOriginalName() {
        assertEquals("tel", find("boulot").first())
        assertEquals("tel", find("telephone").first())
    }

    @Test
    fun usageBreaksTies() {
        assertEquals("messages", find("mess", mapOf("messages" to 0, "messenger" to 1)).first())
        assertEquals("messenger", find("mess", mapOf("messages" to 5, "messenger" to 1)).first())
    }

    @Test
    fun exactNameBeatsMoreUsedApp() {
        assertEquals("messages", find("messages", mapOf("messenger" to 0, "messages" to 90)).first())
    }

    @Test
    fun categoryIsALastResort() {
        assertEquals(listOf("spotify"), find("musique"))
        // Deux lettres ne suffisent pas pour chercher dans les catégories.
        assertFalse("spotify" in find("mu"))
    }

    @Test
    fun emptyQueryKeepsEverythingInOrder() {
        assertEquals(items.map { it.key }, find("  "))
    }

    @Test
    fun distanceCountsSwapsAsOne() {
        assertEquals(1, AppSearch.distance("spotify", "sptoify"))
        assertEquals(0, AppSearch.distance("abc", "abc"))
        assertEquals(3, AppSearch.distance("", "abc"))
    }

    @Test
    fun indexLetters() {
        assertEquals('E', AppSearch.indexLetter("Écrans"))
        assertEquals('#', AppSearch.indexLetter("2048"))
        assertEquals('#', AppSearch.indexLetter("微信"))
        assertEquals('#', AppSearch.indexLetter(""))
    }
}

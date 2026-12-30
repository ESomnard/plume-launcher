package com.plume.launcher.engine

import com.plume.launcher.model.AppFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeArrangeTest {
    private val base = HomeArrange(listOf("a", "b", "folder:f", "c"), listOf("x", "y"))

    @Test
    fun reordersHome() {
        assertEquals(listOf("b", "folder:f", "a", "c"), base.toHome("a", 2).home)
        assertEquals(listOf("a", "b", "c", "folder:f"), base.toHome("folder:f", 99).home)
        assertEquals(base.home, base.toHome("a", -3).home)
    }

    @Test
    fun movesBetweenHomeAndDock() {
        val docked = base.toDock("a", 1)!!
        assertEquals(listOf("x", "a", "y"), docked.dock)
        assertEquals(listOf("b", "folder:f", "c"), docked.home)
        assertEquals(base.copy(home = listOf("a", "b", "folder:f", "c")), docked.toHome("a", 0))
    }

    @Test
    fun dockRefusesFoldersAndOverflow() {
        assertNull(base.toDock("folder:f", 0))
        val full = HomeArrange(listOf("z"), List(DockChoice.MAX) { "d$it" })
        assertNull(full.toDock("z", 0))
        // Changer l'ordre d'un dock plein reste possible.
        assertEquals("d5", full.toDock("d5", 0)!!.dock.first())
    }

    @Test
    fun removeAndShift() {
        assertEquals(HomeArrange(listOf("b", "folder:f", "c"), listOf("x", "y")), base.without("a"))
        assertEquals(listOf("b", "a", "folder:f", "c"), base.shift("a", 1).home)
        assertEquals(listOf("a", "b", "folder:f", "c"), base.shift("a", -1).home)
        assertEquals(listOf("y", "x"), base.shift("y", -1).dock)
        assertEquals(base, base.shift("inconnu", 1))
    }

    private fun items(
        manual: Boolean = false, pinned: List<String> = emptyList(), auto: List<String> = listOf("a", "b"),
        dock: List<String> = listOf("x"), dockVisible: Boolean = true, folders: List<AppFolder> = emptyList(),
        exists: (String) -> Boolean = { it != "partie" },
    ) = HomeArrange.items(manual, pinned, auto, dock, dockVisible, folders, exists)

    @Test
    fun automaticHome() {
        assertEquals(listOf("a", "b"), items())
        // Style sans dock : ses apps passent en premier sur l'accueil.
        assertEquals(listOf("x", "a", "b"), items(dockVisible = false))
    }

    @Test
    fun manualHomeCanBeEmpty() {
        assertTrue(items(manual = true).isEmpty())
        assertEquals(listOf("c", "a"), items(manual = true, pinned = listOf("c", "partie", "a", "x")))
        // Sans dock, l'ordre choisi à la main est respecté même pour les apps du dock.
        assertEquals(listOf("c", "x", "a"), items(manual = true, pinned = listOf("c", "x", "a"), dockVisible = false))
    }

    @Test
    fun foldersComeFirstUntilMoved() {
        val f = listOf(AppFolder("f", "Jeux", listOf("b")))
        assertEquals(listOf("folder:f", "a"), items(folders = f))
        assertEquals(listOf("a", "folder:f"), items(manual = true, pinned = listOf("a", "folder:f", "folder:supprimé"), folders = f))
    }

    @Test
    fun keys() {
        assertEquals("f1", HomeArrange.folderId(HomeArrange.folderKey("f1")))
        assertNull(HomeArrange.folderId("com.app"))
    }

    @Test
    fun newFolderTakesThePlaceOfTheAppItWasDroppedOn() {
        val a = HomeArrange(listOf("a", "b", "c", "d"), listOf("x"))
        assertEquals(listOf("b", "c", "folder:1"), a.grouped(listOf("d", "a"), "folder:1").home)
        assertEquals(listOf("a", "folder:1", "c"), a.grouped(listOf("b", "d"), "folder:1").home)
        // Une app prise dans le dock le quitte ; une app absente de l'accueil : le dossier va à la fin.
        assertEquals(HomeArrange(listOf("a", "folder:1", "c", "d"), emptyList()), a.grouped(listOf("b", "x"), "folder:1"))
        assertEquals(listOf("a", "b", "c", "d", "folder:1"), a.grouped(listOf("z"), "folder:1").home)
    }
}

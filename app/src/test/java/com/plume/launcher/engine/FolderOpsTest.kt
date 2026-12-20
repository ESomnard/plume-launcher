package com.plume.launcher.engine

import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.AppFolder
import com.plume.launcher.model.Customization
import com.plume.launcher.model.Gesture
import com.plume.launcher.model.GestureAction
import com.plume.launcher.model.UsageSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderOpsTest {
    private val base = FolderOps.create(emptyList(), "Jeux", listOf("a", "b", "a"), id = "f1")

    @Test
    fun createDeduplicatesAndNames() {
        assertEquals(listOf(AppFolder("f1", "Jeux", listOf("a", "b"))), base)
        assertEquals("Dossier", FolderOps.create(emptyList(), "  ", listOf("x"), id = "f").single().name)
        assertEquals(base, FolderOps.create(base, "Vide", emptyList()))
    }

    @Test
    fun appLivesInOneFolderOnly() {
        val two = FolderOps.create(base, "Autre", listOf("b", "c"), id = "f2")
        assertEquals(listOf("a"), two.first { it.id == "f1" }.apps)
        val moved = FolderOps.add(two, "f1", "c")
        assertEquals(listOf("a", "c"), moved.first { it.id == "f1" }.apps)
        assertEquals(listOf("b"), moved.first { it.id == "f2" }.apps)
        assertEquals(two, FolderOps.add(two, "inconnu", "z"))
    }

    @Test
    fun emptyFolderDisappears() {
        val one = FolderOps.remove(base, "a")
        assertEquals(listOf("b"), one.single().apps)
        assertTrue(FolderOps.remove(one, "b").isEmpty())
    }

    @Test
    fun renameDeleteFind() {
        assertEquals("Fun", FolderOps.rename(base, "f1", " Fun ").single().name)
        assertEquals("Jeux", FolderOps.rename(base, "f1", "").single().name)
        assertTrue(FolderOps.delete(base, "f1").isEmpty())
        assertEquals("f1", FolderOps.folderOf(base, "b")?.id)
        assertNull(FolderOps.folderOf(base, "z"))
    }

    @Test
    fun suggestName() {
        assertEquals(AppCategory.GAME.label, FolderOps.suggestName(listOf(AppCategory.GAME, AppCategory.GAME)))
        assertEquals("Dossier", FolderOps.suggestName(listOf(AppCategory.GAME, AppCategory.SOCIAL)))
        assertEquals("Dossier", FolderOps.suggestName(listOf(AppCategory.OTHER)))
    }

    @Test
    fun folderAppsLeaveTheHomeGrid() {
        val apps = (1..10).map { AppEntry("app$it", "App $it", AppCategory.OTHER, null) }
        val c = Customization(folders = listOf(AppFolder("f", "D", listOf("app5", "app6", "absente"))), hidden = setOf("app6"))
        val d = DesignEngine.build(Answers(), apps, UsageSnapshot(), null, c)
        assertEquals(listOf(AppFolder("f", "D", listOf("app5"))), d.folders)
        assertFalse("app5" in d.homeApps)
    }

    @Test
    fun gestureDefaultsAndOverrides() {
        val c = Customization(gestures = mapOf(Gesture.DOUBLE_TAP to GestureAction.NONE))
        assertEquals(GestureAction.NONE, c.actionFor(Gesture.DOUBLE_TAP))
        assertEquals(GestureAction.DRAWER, c.actionFor(Gesture.SWIPE_UP))
        assertEquals(GestureAction.NOTIFICATIONS, c.actionFor(Gesture.SWIPE_DOWN))
    }
}

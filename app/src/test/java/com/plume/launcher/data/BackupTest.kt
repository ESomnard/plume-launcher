package com.plume.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    @Test
    fun settingsKeepTheirTypes() {
        val all = mapOf("onboarded" to true, "name" to "Zoé « test »", "columns" to 5, "when" to 12L, "size" to 1.25f)
        assertEquals(all, Backup.decode(Backup.encode(all).toString()))
    }

    @Test
    fun secretsAndCountersNeverLeaveThePhone() {
        val text = Backup.encode(mapOf("ai_key" to "sk-ant-api-secret", "steps_counter" to 42L, "name" to "Zoé")).toString()
        assertFalse(text.contains("secret"))
        assertEquals(mapOf("name" to "Zoé"), Backup.decode(text))
        // Même un fichier modifié à la main ne peut pas écrire une clé.
        assertEquals(emptyMap<String, Any>(), Backup.decode("""{"format":1,"settings":{"ai_key":{"t":"s","v":"x"}}}"""))
    }

    @Test
    fun otherFilesAreRefused() {
        assertNull(Backup.decode("pas du json"))
        assertNull(Backup.decode("{}"))
        assertNull(Backup.decode("""{"format":99,"settings":{}}"""))
    }

    @Test
    fun onlyPlumeFilesAreExtracted() {
        assertTrue(Backup.isAllowed("free_canvas.json"))
        assertTrue(Backup.isAllowed("stickers/3f2a-9b.png"))
        assertTrue(Backup.isAllowed("icons/i2k9x.png"))
        listOf("../plume_secrets.xml", "stickers/../../x.png", "icons/../x.png", "autre/x.png", "/etc/hosts", "stickers/x.sh", "stickers/a/b.png").forEach { assertFalse(it, Backup.isAllowed(it)) }
    }
}

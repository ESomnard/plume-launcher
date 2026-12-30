package com.plume.launcher.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemPageTest {
    @Test
    fun findsPagesByNameOrKeyword() {
        assertEquals(SystemPage.WIFI, SystemPage.search("wifi").first())
        assertEquals(SystemPage.WIFI, SystemPage.search("wi-fi").first())
        assertEquals(SystemPage.BLUETOOTH, SystemPage.search("écouteurs").first())
        assertEquals(SystemPage.DEVELOPER, SystemPage.search("débogage usb").first())
    }

    @Test
    fun shortOrUnknownQueriesFindNothing() {
        assertTrue(SystemPage.search("wi").isEmpty())
        assertTrue(SystemPage.search("spotify").isEmpty())
    }

    @Test
    fun resultsAreLimited() {
        assertTrue(SystemPage.search("son").size <= 3)
    }
}

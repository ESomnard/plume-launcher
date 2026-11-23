package com.plume.launcher.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorUtilsTest {
    private val red = 0xFFFF0000.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun hsvRoundTrip() {
        for (c in listOf(red, blue, 0xFF33AA77.toInt(), 0xFF884422.toInt())) {
            val hsv = ColorUtils.toHsv(c)
            val back = ColorUtils.fromHsv(hsv[0], hsv[1], hsv[2])
            assertEquals(ColorUtils.red(c).toDouble(), ColorUtils.red(back).toDouble(), 2.0)
            assertEquals(ColorUtils.green(c).toDouble(), ColorUtils.green(back).toDouble(), 2.0)
            assertEquals(ColorUtils.blue(c).toDouble(), ColorUtils.blue(back).toDouble(), 2.0)
        }
    }

    @Test
    fun dominantColorIgnoresGreyAndPicksMajorityHue() {
        val pixels = IntArray(100) { i ->
            when {
                i < 50 -> white          // fond blanc, ignoré
                i < 80 -> blue           // majorité colorée
                else -> red
            }
        }
        assertEquals(blue, ColorUtils.dominantColor(pixels))
    }

    @Test
    fun dominantColorOfGreyImageIsNull() {
        assertNull(ColorUtils.dominantColor(IntArray(50) { 0xFF808080.toInt() }))
    }

    @Test
    fun transparentPixelsAreIgnored() {
        val pixels = IntArray(10) { if (it < 9) 0x00FF0000 else blue }
        assertEquals(blue, ColorUtils.dominantColor(pixels))
    }

    @Test
    fun weightedDominantFollowsWeights() {
        val result = ColorUtils.weightedDominant(listOf(red to 1.0, blue to 10.0))
        assertEquals(blue, result)
    }

    @Test
    fun readableOnDarkBackgroundHasContrast() {
        val darkBlue = 0xFF000044.toInt()
        val adjusted = ColorUtils.readableOn(darkBlue, darkBackground = true)
        assertTrue(ColorUtils.contrast(adjusted, 0xFF121212.toInt()) >= 3.0)
    }

    @Test
    fun readableOnLightBackgroundHasContrast() {
        val yellow = 0xFFFFFF66.toInt()
        val adjusted = ColorUtils.readableOn(yellow, darkBackground = false)
        assertNotNull(adjusted)
        assertTrue(ColorUtils.contrast(adjusted, 0xFFFAFAFA.toInt()) >= 3.0)
    }

    @Test
    fun hexFormat() {
        assertEquals("#FF0000", ColorUtils.toHex(red))
    }
}

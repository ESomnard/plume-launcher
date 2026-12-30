package com.plume.launcher.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatorTest {
    private fun calc(s: String) = Calculator.evaluate(s)

    @Test
    fun basics() {
        assertEquals("4", calc("2+2"))
        assertEquals("50", calc("12,5 x 4"))
        assertEquals("14", calc("2 + 3 * 4"))
        assertEquals("20", calc("(2+3)×4"))
        assertEquals("2,5", calc("5 ÷ 2 ="))
        assertEquals("-3", calc("2-5"))
        assertEquals("-6", calc("2*-3"))
    }

    @Test
    fun powersAndPercents() {
        assertEquals("25", calc("(3+2)^2"))
        assertEquals("30", calc("200*15%"))
        assertEquals("0,15", calc("15%"))
        assertEquals("0,5", calc("2^-1"))
    }

    @Test
    fun percentsAddUpLikeOnAPhone() {
        assertEquals("220", calc("200 + 10 %"))
        assertEquals("180", calc("200 - 10%"))
        assertEquals("231", calc("200 + 10% + 5%"))
        assertEquals("12", calc("15 % de 80"))
        assertEquals("110", calc("(50+50)+10%"))
        // Multiplié, divisé ou entre parenthèses, un pourcentage reste un nombre ordinaire.
        assertEquals("201", calc("200 + 10% * 10"))
        assertEquals("200,1", calc("200 + (10%)"))
    }

    @Test
    fun decimalsAreExactAndGrouped() {
        assertEquals("0,3", calc("0,1+0,2"))
        assertEquals("1\u202F000\u202F000", calc("1000*1000"))
        assertEquals("0,333333333333", calc("1/3"))
    }

    @Test
    fun rejectsWhatIsNotACalculation() {
        listOf("", "42", "spotify", "2048", "2+", "(2+3", "1/0", "2^999", "3.14.15+1", "06 12 34", "-5", "x", "9^99").forEach {
            assertNull(it, calc(it))
        }
    }
}

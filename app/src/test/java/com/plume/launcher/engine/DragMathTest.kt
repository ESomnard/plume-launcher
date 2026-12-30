package com.plume.launcher.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DragMathTest {
    /** Grille de 4 colonnes de 100 × 100, clés « a », « b », « c »… */
    private fun grid(n: Int) = (0 until n).map { i ->
        val x = (i % 4) * 100f
        val y = (i / 4) * 100f
        DragMath.Slot(('a' + i).toString(), x, y, x + 100f, y + 100f)
    }

    /** Liste verticale : lignes de 300 × 60. */
    private fun rows(n: Int) = (0 until n).map { i -> DragMath.Slot(('a' + i).toString(), 0f, i * 60f, 300f, i * 60f + 60f) }

    @Test
    fun middleOfAnIconMakesAFolder() {
        assertEquals("b", DragMath.target(150f, 50f, grid(8), canGroup = true).group)
        assertEquals("g", DragMath.target(250f, 150f, grid(8), canGroup = true).group)
    }

    @Test
    fun edgesInsertBeforeOrAfter() {
        val before = DragMath.target(108f, 50f, grid(8), canGroup = true)
        assertNull(before.group)
        assertEquals(1, before.index)
        val after = DragMath.target(192f, 50f, grid(8), canGroup = true)
        assertNull(after.group)
        assertEquals(2, after.index)
    }

    @Test
    fun foldersCannotBeNested() {
        val t = DragMath.target(150f, 50f, grid(8), canGroup = false)
        assertNull(t.group)
        assertTrue(t.index in 1..2)
    }

    @Test
    fun belowTheLastOneGoesToTheEnd() {
        assertEquals(6, DragMath.target(390f, 260f, grid(6), canGroup = true).index)
    }

    @Test
    fun listsCompareVertically() {
        val top = DragMath.target(20f, 124f, rows(5), canGroup = true)
        assertNull(top.group)
        assertEquals(2, top.index)
        val bottom = DragMath.target(280f, 176f, rows(5), canGroup = true)
        assertNull(bottom.group)
        assertEquals(3, bottom.index)
        assertEquals("c", DragMath.target(150f, 150f, rows(5), canGroup = true).group)
    }

    @Test
    fun emptyHomeAcceptsTheFirstApp() {
        val t = DragMath.target(10f, 10f, emptyList(), canGroup = true)
        assertEquals(0, t.index)
        assertNull(t.group)
    }
}

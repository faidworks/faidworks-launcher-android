package com.faidworks.launcher.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class CellAtTest {
    private val bounds = Rect(100f, 200f, 500f, 700f)

    private fun at(x: Float, y: Float, rtl: Boolean = false) =
        cellAt(bounds, columns = 4, rows = 5, Offset(x, y), rtl)

    @Test
    fun mapsPointsToCells() {
        assertEquals(0 to 0, at(100f, 200f))
        assertEquals(1 to 2, at(250f, 450f))
        assertEquals(3 to 4, at(500f, 700f))
    }

    @Test
    fun pointsOutsideMapToClosestCell() {
        assertEquals(0 to 1, at(20f, 350f))
        assertEquals(3 to 1, at(540f, 350f))
    }

    @Test
    fun mirrorsColumnsInRtl() {
        assertEquals(3 to 0, at(100f, 200f, rtl = true))
        assertEquals(0 to 4, at(499f, 699f, rtl = true))
    }

    @Test
    fun middleOfCellExcludesItsEdges() {
        fun middle(x: Float, y: Float) = isInMiddle(bounds, 4, 5, Offset(x, y))
        assertEquals(true, middle(250f, 450f))
        assertEquals(false, middle(210f, 450f))
        assertEquals(false, middle(250f, 410f))
        assertEquals(false, middle(50f, 450f))
    }
}

package com.faidworks.launcher.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.faidworks.launcher.layout.Edge
import com.faidworks.launcher.layout.GridSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class LineAtTest {
    private val bounds = Rect(100f, 200f, 500f, 700f)
    private val grid = GridSpec(columns = 4, rows = 5)

    @Test
    fun snapsToClosestLine() {
        assertEquals(1, lineAt(Edge.END, bounds, grid, Offset(240f, 0f), rtl = false))
        assertEquals(2, lineAt(Edge.END, bounds, grid, Offset(260f, 0f), rtl = false))
        assertEquals(3, lineAt(Edge.TOP, bounds, grid, Offset(0f, 480f), rtl = false))
    }

    @Test
    fun staysInsideGridAndMirrorsInRtl() {
        assertEquals(4, lineAt(Edge.END, bounds, grid, Offset(900f, 0f), rtl = false))
        assertEquals(0, lineAt(Edge.END, bounds, grid, Offset(900f, 0f), rtl = true))
        assertEquals(5, lineAt(Edge.BOTTOM, bounds, grid, Offset(0f, 900f), rtl = true))
    }
}

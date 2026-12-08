package com.faidworks.launcher.layout

import com.faidworks.launcher.apps.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeLayoutTest {
    private val grid = GridSpec(columns = 2, rows = 2, dockColumns = 2)
    private val app = AppEntry("new", "Main", userSerial = 0, label = "New")

    private fun home(column: Int, row: Int, page: Int = 0) = Place(Container.HOME, page, column, row)
    private fun dock(column: Int) = Place(Container.DOCK, 0, column, 0)
    private fun layout(vararg places: Place) =
        places.mapIndexed { i, place -> HomeItem(i + 1L, "pkg$i", "Main", 0, place) }

    private fun List<HomeItem>.placeOf(id: Long) = single { it.id == id }.place

    @Test
    fun moveToFreeCell() {
        val result = layout(home(0, 0), home(1, 0)).move(1, home(1, 1, page = 2))
        assertEquals(home(1, 1, page = 2), result.placeOf(1))
        assertEquals(home(1, 0), result.placeOf(2))
    }

    @Test
    fun moveToTakenCellSwapsEvenWithDock() {
        val result = layout(home(0, 0), dock(1)).move(1, dock(1))
        assertEquals(dock(1), result.placeOf(1))
        assertEquals(home(0, 0), result.placeOf(2))
    }

    @Test
    fun moveToOwnCellOrOfUnknownItemChangesNothing() {
        val items = layout(home(0, 0), home(1, 0))
        assertEquals(items, items.move(1, home(0, 0)))
        assertEquals(items, items.move(99, home(1, 0)))
    }

    @Test
    fun addUsesRequestedCellWithFreshId() {
        val added = layout(home(0, 0)).add(app, home(1, 1), grid)!!.last()
        assertEquals(home(1, 1), added.place)
        assertEquals(2L, added.id)
        assertEquals(app.key, added.appKey)
    }

    @Test
    fun addToTakenCellUsesNearestFreeOne() {
        val items = layout(home(0, 0), home(1, 0))
        assertEquals(home(0, 1), items.add(app, home(0, 0), grid)!!.last().place)
        assertEquals(dock(1), layout(dock(0)).add(app, dock(0), grid)!!.last().place)
    }

    @Test
    fun addToFullPageFails() {
        assertNull(layout(dock(0), dock(1)).add(app, dock(0), grid))
    }

    @Test
    fun addAnywhereStartsNewPageWhenFull() {
        val full = layout(home(0, 0), home(1, 0), home(0, 1), home(1, 1))
        assertEquals(home(0, 0, page = 1), full.addAnywhere(app, grid).last().place)
        assertEquals(home(1, 0), full.filter { it.id != 2L }.addAnywhere(app, grid).last().place)
        assertEquals(home(0, 0), layout(dock(0)).addAnywhere(app, grid).last().place)
    }

    @Test
    fun pageCountIgnoresDockAndIsAtLeastOne() {
        assertEquals(1, layout(dock(0)).pageCount())
        assertEquals(3, layout(home(0, 0), home(0, 0, page = 2)).pageCount())
    }
}

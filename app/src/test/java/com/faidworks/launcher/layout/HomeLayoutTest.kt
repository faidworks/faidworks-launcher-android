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
        val result = layout(home(0, 0), home(1, 0)).move(1, home(1, 1, page = 2), grid)
        assertEquals(home(1, 1, page = 2), result.placeOf(1))
        assertEquals(home(1, 0), result.placeOf(2))
    }

    @Test
    fun moveToTakenCellSwapsEvenWithDock() {
        val result = layout(home(0, 0), dock(1)).move(1, dock(1), grid)
        assertEquals(dock(1), result.placeOf(1))
        assertEquals(home(0, 0), result.placeOf(2))
    }

    @Test
    fun moveToOwnCellOrOfUnknownItemChangesNothing() {
        val items = layout(home(0, 0), home(1, 0))
        assertEquals(items, items.move(1, home(0, 0), grid))
        assertEquals(items, items.move(99, home(1, 0), grid))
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

    // Widgets, on a 4 x 4 grid.
    private val big = GridSpec(columns = 4, rows = 4, dockColumns = 4)
    private fun widget(id: Long, column: Int, row: Int, columns: Int, rows: Int) =
        HomeItem(id, "w$id", "Widget", 0, home(column, row), id.toInt(), columns, rows)
    private fun icon(id: Long, place: Place) = HomeItem(id, "i$id", "Main", 0, place)

    @Test
    fun itemAtFindsWidgetByAnyOfItsCells() {
        val items = listOf(widget(1, 1, 1, columns = 2, rows = 2))
        assertEquals(1L, items.itemAt(home(2, 2))?.id)
        assertNull(items.itemAt(home(3, 2)))
        assertNull(items.itemAt(home(2, 2, page = 1)))
    }

    @Test
    fun widgetMayMoveOverItsOwnCells() {
        val items = listOf(widget(1, 0, 0, columns = 2, rows = 2))
        assertEquals(home(1, 0), items.move(1, home(1, 0), big).placeOf(1))
    }

    @Test
    fun widgetStaysInsideGridAndOffOtherItems() {
        val alone = listOf(widget(1, 0, 0, columns = 2, rows = 2))
        assertEquals(home(2, 2), alone.move(1, home(3, 3), big).placeOf(1))
        val items = alone + icon(2, home(3, 3))
        val moved = items.move(1, home(2, 2), big)
        assertEquals(home(3, 3), moved.placeOf(2))
        assertNoOverlap(moved)
    }

    @Test
    fun widgetCannotGoToDock() {
        val items = listOf(widget(1, 0, 0, columns = 1, rows = 1), icon(2, dock(0)))
        assertEquals(items, items.move(1, dock(1), big))
        // Nor may an icon from the dock swap places with a widget.
        val moved = items.move(2, home(0, 0), big)
        assertEquals(home(0, 0), moved.placeOf(1))
        assertEquals(home(1, 0), moved.placeOf(2))
    }

    @Test
    fun widgetThatDoesNotFitStartsNewPage() {
        val items = listOf(icon(1, home(1, 1)), icon(2, home(2, 2)))
        val added = items.addWidget(7, "w", "Widget", 0, Span(4, 3), page = 0, big).last()
        assertEquals(Area(home(0, 0, page = 1), Span(4, 3)), added.area)
        assertEquals(7, added.widgetId)
    }

    @Test
    fun resizeMovesEachEdge() {
        val items = listOf(widget(1, 1, 1, columns = 2, rows = 2))
        fun resized(edge: Edge, line: Int) =
            items.resize(1, edge, line, Span.Single, big).single().area
        assertEquals(Area(home(0, 1), Span(3, 2)), resized(Edge.START, 0))
        assertEquals(Area(home(1, 0), Span(2, 3)), resized(Edge.TOP, 0))
        assertEquals(Area(home(1, 1), Span(3, 2)), resized(Edge.END, 4))
        assertEquals(Area(home(1, 1), Span(2, 1)), resized(Edge.BOTTOM, 2))
    }

    @Test
    fun resizeRespectsMinimumAndOtherItems() {
        val items = listOf(widget(1, 0, 0, columns = 3, rows = 1), icon(2, home(3, 0)))
        assertEquals(2, items.resize(1, Edge.END, 0, Span(2, 1), big).first().columnSpan)
        assertEquals(home(1, 0), items.resize(1, Edge.START, 3, Span(2, 1), big).placeOf(1))
        assertEquals(items, items.resize(1, Edge.END, 4, Span(2, 1), big))
    }

    // Folders.

    private fun folderOf(vararg ids: Long): List<HomeItem> {
        var items = ids.mapIndexed { i, id -> icon(id, home(i, 0)) }
        for (id in ids.drop(1)) {
            val target = items.itemAt(home(0, 0))!!.id
            items = items.putInFolder(target, items.single { it.id == id })
        }
        return items
    }

    private fun List<HomeItem>.folder() = single { it.isFolder }

    @Test
    fun appOnAppMakesFolderInItsPlace() {
        val items = folderOf(1, 2)
        assertEquals(home(0, 0), items.folder().place)
        assertEquals(listOf(1L, 2L), items.inFolder(items.folder().id).map { it.id })
        assertEquals(3, items.map { it.id }.toSet().size)
        assertEquals(items.toSet(), items.tidyFolders().toSet())
    }

    @Test
    fun newAppJoinsFolderAtTheEnd() {
        val items = folderOf(1, 2)
        val result = items.putInFolder(items.folder().id, items.newItem(app))
        assertEquals(listOf("i1", "i2", "new"), result.inFolder(items.folder().id).map { it.packageName })
    }

    @Test
    fun newAppOnAppGetsItsOwnId() {
        val items = listOf(icon(1, home(0, 0)))
        val result = items.putInFolder(1, items.newItem(app))
        assertEquals(3, result.map { it.id }.toSet().size)
        assertEquals(2, result.inFolder(result.folder().id).size)
    }

    @Test
    fun onlyAppsGoIntoFolders() {
        val items = folderOf(1, 2) + widget(8, 2, 2, columns = 1, rows = 1) + icon(9, home(3, 3))
        val widget = items.single { it.isWidget }
        assertEquals(items, items.putInFolder(items.folder().id, widget))
        assertEquals(items, items.putInFolder(9, items.folder()))
        assertEquals(items, items.putInFolder(widget.id, items.single { it.id == 9L }))
        assertEquals(items, items.putInFolder(9, items.single { it.id == 9L }))
    }

    @Test
    fun folderWithOneAppLeftTurnsIntoThatApp() {
        val items = folderOf(1, 2).move(1, home(2, 2), big).tidyFolders()
        assertEquals(setOf(home(2, 2), home(0, 0)), items.map { it.place }.toSet())
        assertEquals(home(0, 0), items.placeOf(2))
    }

    @Test
    fun appFromFolderNeverSwapsIntoIt() {
        val items = folderOf(1, 2, 3) + icon(9, home(1, 0))
        val moved = items.move(1, home(1, 0), big).tidyFolders()
        assertEquals(home(1, 0), moved.placeOf(9))
        assertEquals(Container.HOME, moved.placeOf(1).container)
        assertEquals(listOf(0, 1), moved.inFolder(moved.folder().id).map { it.place.column })
        assertNoOverlap(moved)
    }

    @Test
    fun appMovesWithinItsFolder() {
        val items = folderOf(1, 2, 3, 4) + icon(9, home(3, 3))
        fun orderAfter(id: Long, position: Int) =
            items.moveInFolder(id, position).also(::assertNoOverlap).inFolder(items.folder().id).map { it.id }
        assertEquals(listOf(2L, 3L, 1L, 4L), orderAfter(1, 2))
        assertEquals(listOf(4L, 1L, 2L, 3L), orderAfter(4, 0))
        assertEquals(listOf(1L, 3L, 4L, 2L), orderAfter(2, 99))
        assertEquals(items, items.moveInFolder(2, 1))
        assertEquals(items, items.moveInFolder(9, 0))
    }

    @Test
    fun removingFolderRemovesItsApps() {
        val items = folderOf(1, 2) + icon(9, home(3, 3))
        assertEquals(listOf(9L), items.filter { !it.isFolder }.tidyFolders().map { it.id })
    }

    // Changing the grid size.

    @Test
    fun fitToLargerGridChangesNothing() {
        val items = folderOf(1, 2) + widget(8, 2, 2, columns = 2, rows = 2) + icon(9, dock(3))
        assertEquals(items, items.fitTo(GridSpec(6, 6, 6)))
    }

    @Test
    fun fitToSmallerGridKeepsEveryItem() {
        val items = listOf(
            icon(1, home(0, 0)), icon(2, home(3, 0)), icon(3, home(3, 3, page = 1)),
            widget(4, 0, 1, columns = 4, rows = 3), icon(5, dock(0)), icon(6, dock(3)), icon(7, dock(1)),
        )
        val small = GridSpec(columns = 3, rows = 3, dockColumns = 2)
        val result = items.fitTo(small)
        assertEquals(items.map { it.id }.toSet(), result.map { it.id }.toSet())
        assertEquals(emptyList<HomeItem>(), result.filterNot { small.contains(it.area) })
        assertNoOverlap(result)
        assertEquals(home(0, 0), result.placeOf(1))
        assertEquals(Span(3, 3), result.single { it.isWidget }.area.span)
        assertEquals(result, result.fitTo(small))
    }

    @Test
    fun fitToSeparatesOverlappingItems() {
        val items = listOf(icon(1, home(0, 0)), icon(2, home(0, 0)), widget(3, 0, 0, 2, 2))
        val result = items.fitTo(big)
        assertEquals(home(0, 0), result.placeOf(1))
        assertEquals(3, result.size)
        assertNoOverlap(result)
    }

    private fun assertNoOverlap(items: List<HomeItem>) {
        val cells = items.flatMap { it.area.cells }
        assertEquals(cells.size, cells.toSet().size)
    }
}

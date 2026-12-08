package com.faidworks.launcher.layout

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.appKey

enum class Container { HOME, DOCK }

/** One cell. The dock is a single row, so its page and row are always 0. */
data class Place(val container: Container, val page: Int, val column: Int, val row: Int)

data class Span(val columns: Int, val rows: Int) {
    companion object {
        val Single = Span(1, 1)
    }
}

/** A block of cells. [place] is its top start corner. */
data class Area(val place: Place, val span: Span = Span.Single) {
    val cells: List<Place>
        get() = List(span.columns * span.rows) {
            place.copy(
                column = place.column + it % span.columns,
                row = place.row + it / span.columns,
            )
        }
}

/** An app icon, or a widget if [widgetId] is set. Then the class is the widget's provider. */
@Entity(
    tableName = "home_items",
    indices = [Index("container", "page", "column", "row", unique = true)],
)
data class HomeItem(
    @PrimaryKey val id: Long,
    val packageName: String,
    val className: String,
    val userSerial: Long,
    @Embedded val place: Place,
    val widgetId: Int? = null,
    @ColumnInfo(defaultValue = "1") val columnSpan: Int = 1,
    @ColumnInfo(defaultValue = "1") val rowSpan: Int = 1,
) {
    val appKey: String get() = appKey(packageName, className, userSerial)
    val isWidget: Boolean get() = widgetId != null
    val area: Area get() = Area(place, Span(columnSpan, rowSpan))

    fun withArea(area: Area) =
        copy(place = area.place, columnSpan = area.span.columns, rowSpan = area.span.rows)
}

data class GridSpec(val columns: Int = 4, val rows: Int = 5, val dockColumns: Int = 4) {
    fun cells(container: Container, page: Int): List<Place> = when (container) {
        Container.DOCK -> List(dockColumns) { Place(container, 0, it, 0) }
        Container.HOME -> List(rows * columns) { Place(container, page, it % columns, it / columns) }
    }
}

enum class Edge { START, TOP, END, BOTTOM }

// Every function below that returns a layout keeps at most one item per cell.

/** Up to the last page in use. There is always at least one page. */
fun List<HomeItem>.pageCount(): Int =
    filter { it.place.container == Container.HOME }.maxOfOrNull { it.place.page + 1 } ?: 1

fun List<HomeItem>.itemAt(place: Place): HomeItem? = find { place in it.area.cells }

/**
 * Where an item ends up when dropped on [to], or null if it cannot go there. An icon dropped on
 * another icon takes its cell, as [move] swaps them. Anything else goes to the closest free area.
 */
fun List<HomeItem>.landing(item: HomeItem, to: Place, grid: GridSpec): Area? {
    if (item.isWidget && to.container == Container.DOCK) return null
    if (!item.isWidget && itemAt(to)?.isWidget == false) return Area(to)
    return closestFree(Area(to, item.area.span), grid, ignoredId = item.id)
}

fun List<HomeItem>.move(id: Long, to: Place, grid: GridSpec): List<HomeItem> {
    val item = find { it.id == id } ?: return this
    val area = landing(item, to, grid) ?: return this
    return map {
        when {
            it.id == id -> it.withArea(area)
            it.place == area.place -> it.copy(place = item.place)
            else -> it
        }
    }
}

/** Adds an app at [at], or the closest free cell on that page. Null if the page is full. */
fun List<HomeItem>.add(app: AppEntry, at: Place, grid: GridSpec): List<HomeItem>? {
    val area = closestFree(Area(at), grid) ?: return null
    return plus(app.toItem(nextId(), area.place))
}

/** Adds an app to the first free home screen cell, on a new page if all are full. */
fun List<HomeItem>.addAnywhere(app: AppEntry, grid: GridSpec): List<HomeItem> =
    plus(app.toItem(nextId(), firstFree(Span.Single, 0, grid).place))

/** Adds a widget to [page] or the first later page with room. [span] must fit in the grid. */
fun List<HomeItem>.addWidget(
    widgetId: Int,
    packageName: String,
    className: String,
    userSerial: Long,
    span: Span,
    page: Int,
    grid: GridSpec,
): List<HomeItem> {
    val area = firstFree(span, page, grid)
    return plus(
        HomeItem(nextId(), packageName, className, userSerial, area.place, widgetId)
            .withArea(area),
    )
}

/**
 * Moves one edge of an item to a grid line, where line 0 is the start or top of the grid. The item
 * keeps at least [min] cells. Changes nothing if that would cover another item.
 */
fun List<HomeItem>.resize(
    id: Long, edge: Edge, line: Int, min: Span, grid: GridSpec,
): List<HomeItem> {
    val item = find { it.id == id } ?: return this
    var left = item.place.column
    var top = item.place.row
    var right = left + item.columnSpan
    var bottom = top + item.rowSpan
    // The minimum can exceed the current size, for example after the app was updated.
    when (edge) {
        Edge.START -> left = line.coerceAtMost(right - min.columns).coerceAtLeast(0)
        Edge.TOP -> top = line.coerceAtMost(bottom - min.rows).coerceAtLeast(0)
        Edge.END -> right = line.coerceAtLeast(left + min.columns).coerceAtMost(grid.columns)
        Edge.BOTTOM -> bottom = line.coerceAtLeast(top + min.rows).coerceAtMost(grid.rows)
    }
    val area = Area(item.place.copy(column = left, row = top), Span(right - left, bottom - top))
    if (area.cells.any { cell -> itemAt(cell).let { it != null && it.id != id } }) return this
    return map { if (it.id == id) it.withArea(area) else it }
}

private fun List<HomeItem>.closestFree(
    wanted: Area, grid: GridSpec, ignoredId: Long? = null,
): Area? {
    val free = grid.cells(wanted.place.container, wanted.place.page).toMutableSet()
    forEach { if (it.id != ignoredId) free.removeAll(it.area.cells.toSet()) }
    return free
        .map { wanted.copy(place = it) }
        .filter { free.containsAll(it.cells) }
        .minByOrNull {
            val dx = it.place.column - wanted.place.column
            val dy = it.place.row - wanted.place.row
            dx * dx + dy * dy
        }
}

private fun List<HomeItem>.firstFree(span: Span, fromPage: Int, grid: GridSpec): Area =
    (fromPage..maxOf(fromPage, pageCount())).firstNotNullOf {
        closestFree(Area(Place(Container.HOME, it, 0, 0), span), grid)
    }

private fun List<HomeItem>.nextId() = (maxOfOrNull { it.id } ?: 0) + 1

private fun AppEntry.toItem(id: Long, place: Place) =
    HomeItem(id, packageName, className, userSerial, place)

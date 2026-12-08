package com.faidworks.launcher.layout

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.appKey

enum class Container { HOME, DOCK, FOLDER }

/**
 * One cell. The dock is a single row, so its page and row are always 0. In a folder, the page is the
 * id of the folder's own item, the column is the position and the row is always 0.
 */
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

/**
 * An app icon, a widget or a folder. For a widget, [widgetId] is set and the class is its provider.
 * For a folder, [folderName] is set, though it may be empty, and there is no package or class.
 */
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
    val folderName: String? = null,
) {
    val appKey: String get() = appKey(packageName, className, userSerial)
    val isWidget: Boolean get() = widgetId != null
    val isFolder: Boolean get() = folderName != null
    val isApp: Boolean get() = !isWidget && !isFolder
    val area: Area get() = Area(place, Span(columnSpan, rowSpan))

    fun withArea(area: Area) =
        copy(place = area.place, columnSpan = area.span.columns, rowSpan = area.span.rows)
}

data class GridSpec(val columns: Int = 4, val rows: Int = 5, val dockColumns: Int = 4) {
    fun cells(container: Container, page: Int): List<Place> = when (container) {
        Container.DOCK -> List(dockColumns) { Place(container, 0, it, 0) }
        Container.HOME -> List(rows * columns) { Place(container, page, it % columns, it / columns) }
        Container.FOLDER -> emptyList()
    }

    fun contains(area: Area): Boolean {
        val endColumn = area.place.column + area.span.columns
        val endRow = area.place.row + area.span.rows
        return when (area.place.container) {
            Container.DOCK -> endColumn <= dockColumns && endRow <= 1
            Container.HOME -> endColumn <= columns && endRow <= rows
            Container.FOLDER -> true
        }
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
 * another icon takes its cell, as [move] swaps them, unless it comes from a folder. Anything else
 * goes to the closest free area.
 */
fun List<HomeItem>.landing(item: HomeItem, to: Place, grid: GridSpec): Area? {
    if (item.isWidget && to.container == Container.DOCK) return null
    val canSwap = !item.isWidget && item.place.container != Container.FOLDER
    if (canSwap && itemAt(to)?.isWidget == false) return Area(to)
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

/** A new item for an app. It has no place yet, so it must go through [putInFolder]. */
fun List<HomeItem>.newItem(app: AppEntry): HomeItem =
    app.toItem(nextId(), Place(Container.FOLDER, 0, 0, 0))

/** The apps in a folder, in order. */
fun List<HomeItem>.inFolder(folderId: Long): List<HomeItem> =
    filter { it.place.container == Container.FOLDER && it.place.page == folderId.toInt() }
        .sortedBy { it.place.column }

/**
 * Puts an app into the folder [targetId]. If that is an app too, a folder with both takes its
 * place. [added] may be new or already on the home screen.
 */
fun List<HomeItem>.putInFolder(targetId: Long, added: HomeItem): List<HomeItem> {
    val target = find { it.id == targetId } ?: return this
    if (!added.isApp || target.isWidget || target.id == added.id) return this
    var items = filter { it.id != added.id }
    var folder = target
    if (target.isApp) {
        folder = HomeItem(
            maxOf(nextId(), added.id + 1), "", "", 0, target.place, folderName = "",
        )
        items = items.map {
            if (it.id == target.id) it.copy(place = folderPlace(folder.id, 0)) else it
        } + folder
    }
    val position = items.inFolder(folder.id).lastOrNull()?.let { it.place.column + 1 } ?: 0
    return items + added.copy(place = folderPlace(folder.id, position))
}

/** Moves an app to another position in its folder. The apps in between make room. */
fun List<HomeItem>.moveInFolder(id: Long, position: Int): List<HomeItem> {
    val item = find { it.id == id && it.place.container == Container.FOLDER } ?: return this
    val folderId = item.place.page.toLong()
    val others = inFolder(folderId).filter { it.id != id }
    val order = others.toMutableList().apply { add(position.coerceIn(0, others.size), item) }
    val places = order.withIndex().associate { (i, app) -> app.id to folderPlace(folderId, i) }
    return map { app -> places[app.id]?.let { app.copy(place = it) } ?: app }
}

/**
 * Cleans up after items were moved or removed: a folder with one app turns into that app, an empty
 * folder goes away, and so do the apps of a folder that was removed.
 */
fun List<HomeItem>.tidyFolders(): List<HomeItem> =
    filter { it.place.container != Container.FOLDER }.flatMap { item ->
        if (!item.isFolder) return@flatMap listOf(item)
        val apps = inFolder(item.id)
        when (apps.size) {
            0 -> emptyList()
            1 -> listOf(apps.single().copy(place = item.place))
            else -> apps.mapIndexed { i, app -> app.copy(place = folderPlace(item.id, i)) } + item
        }
    }

/**
 * Adapts the layout to another grid size. Items that still fit stay where they are. The others are
 * shrunk if needed and go to the closest free area, or to a later page. The same happens to items
 * that overlap, as they might in an edited backup.
 */
fun List<HomeItem>.fitTo(grid: GridSpec): List<HomeItem> {
    val taken = HashSet<Place>()
    val (fitting, others) = partition {
        // Positions in a folder are up to tidyFolders.
        it.place.container == Container.FOLDER ||
            grid.contains(it.area) && it.area.cells.none(taken::contains) && taken.addAll(it.area.cells)
    }
    return others
        .sortedWith(compareBy({ it.place.page }, { it.place.row }, { it.place.column }))
        .fold(fitting) { items, item ->
            val span = Span(
                item.columnSpan.coerceAtMost(grid.columns), item.rowSpan.coerceAtMost(grid.rows),
            )
            val area = items.closestFree(Area(item.place, span), grid)
                ?: items.firstFree(span, item.place.page, grid)
            items + item.withArea(area)
        }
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

private fun folderPlace(folderId: Long, position: Int) =
    Place(Container.FOLDER, folderId.toInt(), position, 0)

private fun List<HomeItem>.nextId() = (maxOfOrNull { it.id } ?: 0) + 1

private fun AppEntry.toItem(id: Long, place: Place) =
    HomeItem(id, packageName, className, userSerial, place)

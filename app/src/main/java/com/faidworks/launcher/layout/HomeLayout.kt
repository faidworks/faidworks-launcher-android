package com.faidworks.launcher.layout

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.appKey

enum class Container { HOME, DOCK }

/** One cell. The dock is a single row, so its page and row are always 0. */
data class Place(val container: Container, val page: Int, val column: Int, val row: Int)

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
) {
    val appKey: String get() = appKey(packageName, className, userSerial)
}

data class GridSpec(val columns: Int = 4, val rows: Int = 5, val dockColumns: Int = 4) {
    fun cells(container: Container, page: Int): List<Place> = when (container) {
        Container.DOCK -> List(dockColumns) { Place(container, 0, it, 0) }
        Container.HOME -> List(rows * columns) { Place(container, page, it % columns, it / columns) }
    }
}

// Every function below returns a new layout with at most one item per cell.

/** Up to the last page in use. There is always at least one page. */
fun List<HomeItem>.pageCount(): Int =
    filter { it.place.container == Container.HOME }.maxOfOrNull { it.place.page + 1 } ?: 1

/** Moves an item. If the cell is taken, the two items swap. */
fun List<HomeItem>.move(id: Long, to: Place): List<HomeItem> {
    val from = find { it.id == id }?.place ?: return this
    return map {
        when {
            it.id == id -> it.copy(place = to)
            it.place == to -> it.copy(place = from)
            else -> it
        }
    }
}

/** Adds an app at [at], or the closest free cell on that page. Null if the page is full. */
fun List<HomeItem>.add(app: AppEntry, at: Place, grid: GridSpec): List<HomeItem>? {
    val place = freeCells(at.container, at.page, grid).minByOrNull {
        val dx = it.column - at.column
        val dy = it.row - at.row
        dx * dx + dy * dy
    } ?: return null
    return plus(app.toItem(nextId(), place))
}

/** Adds an app to the first free home screen cell, on a new page if all are full. */
fun List<HomeItem>.addAnywhere(app: AppEntry, grid: GridSpec): List<HomeItem> {
    val place = (0..pageCount()).firstNotNullOf {
        freeCells(Container.HOME, it, grid).firstOrNull()
    }
    return plus(app.toItem(nextId(), place))
}

private fun List<HomeItem>.freeCells(container: Container, page: Int, grid: GridSpec): List<Place> {
    val taken = mapTo(HashSet()) { it.place }
    return grid.cells(container, page).filter { it !in taken }
}

private fun List<HomeItem>.nextId() = (maxOfOrNull { it.id } ?: 0) + 1

private fun AppEntry.toItem(id: Long, place: Place) =
    HomeItem(id, packageName, className, userSerial, place)

package com.faidworks.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.Profile
import com.faidworks.launcher.layout.Container
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.Place

/**
 * What is being dragged. [source] is null for an app that comes from the drawer.
 * For a widget, [picture] shows it and [grabbedAt] is where in the picture the finger is.
 */
class Dragged(
    val app: AppEntry?,
    val source: HomeItem?,
    val picture: ImageBitmap? = null,
    val grabbedAt: Offset = Offset.Zero,
) {
    /** An app of the Private Space has a menu, but cannot go on the home screen. */
    val canMove: Boolean get() = app?.profile != Profile.PRIVATE
}

sealed interface DropTarget {
    /** [onIcon] is true over the middle of the cell, where an icon there would be. */
    data class Cell(val place: Place, val onIcon: Boolean) : DropTarget
    data object Remove : DropTarget
}

/**
 * The drag in progress, if any. A long press picks an item up; the drag proper starts once the
 * finger also moves, so a long press alone moves nothing. Positions are in root coordinates.
 */
class DragState {
    private var held by mutableStateOf<Dragged?>(null)
    private var moving by mutableStateOf(false)
    private var start = Offset.Zero

    var pointer by mutableStateOf(Offset.Zero)
        private set

    /** Set only while the drag proper is under way. */
    val dragged: Dragged? get() = held.takeIf { moving }

    var gridBounds by mutableStateOf(Rect.Zero)
    var dockBounds by mutableStateOf(Rect.Zero)
    var removeBounds by mutableStateOf(Rect.Zero)

    fun pickUp(item: Dragged) {
        held = item
        moving = false
        start = pointer
    }

    fun end() {
        held = null
        moving = false
    }

    /** The home screen cell under the finger. */
    fun homeCell(page: Int, grid: GridSpec, rtl: Boolean): Place {
        val (column, row) = cellAt(gridBounds, grid.columns, grid.rows, pointer, rtl)
        return Place(Container.HOME, page, column, row)
    }

    /** Margins beside the grid count as its outer columns, as a drag often ends at the edge. */
    fun target(page: Int, grid: GridSpec, rtl: Boolean): DropTarget? = when {
        removeBounds.contains(pointer) -> DropTarget.Remove
        pointer.y in dockBounds.top..<dockBounds.bottom -> {
            val (column, _) = cellAt(dockBounds, grid.dockColumns, 1, pointer, rtl)
            DropTarget.Cell(
                Place(Container.DOCK, 0, column, 0),
                isInMiddle(dockBounds, grid.dockColumns, 1, pointer),
            )
        }
        pointer.y in gridBounds.top..<gridBounds.bottom ->
            DropTarget.Cell(
                homeCell(page, grid, rtl).minus(grabbedCell(grid, rtl)),
                isInMiddle(gridBounds, grid.columns, grid.rows, pointer),
            )
        else -> null
    }

    /** How many columns and rows into a widget the finger took hold of it. */
    private fun grabbedCell(grid: GridSpec, rtl: Boolean): Pair<Int, Int> {
        val item = held ?: return 0 to 0
        val source = item.source?.takeIf { it.isWidget } ?: return 0 to 0
        val fromLeft = (item.grabbedAt.x / gridBounds.width * grid.columns).toInt()
            .coerceIn(0, source.columnSpan - 1)
        val row = (item.grabbedAt.y / gridBounds.height * grid.rows).toInt()
            .coerceIn(0, source.rowSpan - 1)
        return (if (rtl) source.columnSpan - 1 - fromLeft else fromLeft) to row
    }

    private fun Place.minus(cells: Pair<Int, Int>) = copy(
        column = (column - cells.first).coerceAtLeast(0),
        row = (row - cells.second).coerceAtLeast(0),
    )

    /**
     * Follows the finger for the whole screen. This must sit on a parent of every drag source:
     * the source may leave the screen mid-drag, as when the drawer closes, but the parent keeps
     * receiving the gesture. Using the initial pass stops lists, pagers and widgets from reacting.
     * [onHold] is called if the finger lifts without having moved.
     */
    fun Modifier.trackDrag(
        onStart: (Dragged) -> Unit,
        onDrop: (Dragged) -> Unit,
        onHold: (Dragged) -> Unit,
    ): Modifier = pointerInput(this@DragState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            end()
            pointer = down.position
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.find { it.id == down.id } ?: break
                // A cancelled gesture arrives as a release that is already consumed.
                val cancelled = change.isConsumed
                pointer = change.position
                val item = held
                if (item != null) {
                    event.changes.forEach { it.consume() }
                    if (!moving && item.canMove && (pointer - start).getDistance() > viewConfiguration.touchSlop) {
                        moving = true
                        onStart(item)
                    }
                }
                if (!change.pressed) {
                    if (item != null && !cancelled) if (moving) onDrop(item) else onHold(item)
                    break
                }
            }
            end()
        }
    }
}

/** Column and row of the cell under [point], or of the closest one if it is outside [bounds]. */
internal fun cellAt(
    bounds: Rect, columns: Int, rows: Int, point: Offset, rtl: Boolean,
): Pair<Int, Int> {
    val fromLeft = ((point.x - bounds.left) / bounds.width * columns).toInt().coerceIn(0, columns - 1)
    val row = ((point.y - bounds.top) / bounds.height * rows).toInt().coerceIn(0, rows - 1)
    return (if (rtl) columns - 1 - fromLeft else fromLeft) to row
}

/** Whether [point] is in the middle half of a cell, both ways. */
internal fun isInMiddle(bounds: Rect, columns: Int, rows: Int, point: Offset): Boolean {
    val x = (point.x - bounds.left) / bounds.width * columns
    val y = (point.y - bounds.top) / bounds.height * rows
    return x in 0f..columns.toFloat() && x % 1 in 0.25f..0.75f && y % 1 in 0.2f..0.8f
}

package com.faidworks.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.layout.Edge
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.HomeItem
import kotlin.math.roundToInt

private val HandleTouchSize = 48.dp

/** Covers the grid with a frame around [item] whose handles resize it. A tap elsewhere ends it. */
@Composable
fun ResizeFrame(
    viewModel: LauncherViewModel,
    item: HomeItem,
    rtl: Boolean,
    modifier: Modifier = Modifier,
) {
    val grid = viewModel.grid
    val resizeMode = item.widgetId?.let(viewModel.widgets::info)?.resizeMode ?: return
    val edges = buildList {
        if (resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0) addAll(listOf(Edge.START, Edge.END))
        if (resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0) addAll(listOf(Edge.TOP, Edge.BOTTOM))
    }
    BoxWithConstraints(
        modifier.pointerInput(viewModel) { detectTapGestures { viewModel.stopResizing() } },
    ) {
        val cell = DpSize(maxWidth / grid.columns, maxHeight / grid.rows)
        Box(Modifier.cellArea(item.area, cell)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
            )
            edges.forEach { edge ->
                Handle(viewModel, item, edge, rtl, Modifier.align(edge.alignment).offset(edge.outwardX, edge.outwardY))
            }
        }
    }
}

@Composable
private fun Handle(
    viewModel: LauncherViewModel, item: HomeItem, edge: Edge, rtl: Boolean, modifier: Modifier,
) {
    val haptics = LocalHaptics.current
    val currentItem by rememberUpdatedState(item)
    Box(
        modifier = modifier
            .size(HandleTouchSize)
            .pointerInput(edge, rtl) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val drag = viewModel.drag
                    val line = lineAt(edge, drag.gridBounds, viewModel.grid, drag.pointer, rtl)
                    val before = viewModel.layout
                    viewModel.resize(currentItem, edge, line)
                    if (viewModel.layout != before) haptics.step()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(16.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
    }
}

private val Edge.alignment
    get() = when (this) {
        Edge.START -> Alignment.CenterStart
        Edge.TOP -> Alignment.TopCenter
        Edge.END -> Alignment.CenterEnd
        Edge.BOTTOM -> Alignment.BottomCenter
    }

// Centers each handle on the frame line.
private val Edge.outwardX
    get() = when (this) {
        Edge.START -> -HandleTouchSize / 2
        Edge.END -> HandleTouchSize / 2
        else -> 0.dp
    }
private val Edge.outwardY
    get() = when (this) {
        Edge.TOP -> -HandleTouchSize / 2
        Edge.BOTTOM -> HandleTouchSize / 2
        else -> 0.dp
    }

/** The grid line closest to [point]: a column line for the side edges, otherwise a row line. */
internal fun lineAt(edge: Edge, bounds: Rect, grid: GridSpec, point: Offset, rtl: Boolean): Int =
    when (edge) {
        Edge.START, Edge.END -> {
            val fromLeft = ((point.x - bounds.left) / bounds.width * grid.columns).roundToInt()
                .coerceIn(0, grid.columns)
            if (rtl) grid.columns - fromLeft else fromLeft
        }
        Edge.TOP, Edge.BOTTOM ->
            ((point.y - bounds.top) / bounds.height * grid.rows).roundToInt().coerceIn(0, grid.rows)
    }

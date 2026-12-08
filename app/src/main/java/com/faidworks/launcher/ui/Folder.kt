package com.faidworks.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.AppRepository
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.inFolder
import com.faidworks.launcher.notifications.NotificationDotService

@Composable
fun folderLabel(folder: HomeItem): String =
    folder.folderName?.ifBlank { null } ?: stringResource(R.string.folder)

/** Shows the folder's first four apps. */
@Composable
fun FolderIcon(viewModel: LauncherViewModel, folder: HomeItem, size: Dp) {
    val apps = viewModel.layout.orEmpty().inFolder(folder.id).take(4)
    FolderIcon(
        apps.map { viewModel.appsByKey?.get(it.appKey) }, viewModel.repository, size,
        background = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
    )
}

/** Shows the first four of [apps], where null stands for one that is unavailable. */
@Composable
fun FolderIcon(apps: List<AppEntry?>, repository: AppRepository, size: Dp, background: Color) {
    Column(
        modifier = Modifier
            .size(size)
            .background(background, RoundedCornerShape(size * 0.3f))
            .padding(size * 0.12f),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        apps.take(4).chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                row.forEach {
                    AppIcon(it, repository, size * 0.35f)
                }
            }
        }
    }
}

/** An open folder over the home screen. */
@Composable
fun FolderPopup(viewModel: LauncherViewModel, folder: HomeItem, onLaunch: (AppEntry) -> Unit) {
    val drag = viewModel.drag
    val gridState = rememberLazyGridState()
    // Not Compose state: only read while dragging, once per frame.
    val bounds = remember { FolderBounds() }
    DragInFolder(viewModel, gridState, bounds)
    val iconSize = viewModel.settings.iconSize
    val dotColor = MaterialTheme.colorScheme.primary
    val dotDescription = stringResource(R.string.has_notifications)
    FolderWindow(
        id = folder.id,
        name = folder.folderName.orEmpty(),
        onRename = { viewModel.renameFolder(folder, it) },
        onClose = viewModel::showHome,
        cardModifier = Modifier.onGloballyPositioned { bounds.card = it.boundsInRoot() },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(iconSize + 28.dp),
            modifier = Modifier
                .heightIn(max = 420.dp)
                .onGloballyPositioned { bounds.grid = it.boundsInRoot() },
            state = gridState,
        ) {
            items(viewModel.layout.orEmpty().inFolder(folder.id), key = { it.id }) { item ->
                val app = viewModel.appsByKey?.get(item.appKey)
                IconCell(
                    label = app?.label ?: stringResource(R.string.unavailable),
                    onClick = { app?.let(onLaunch) },
                    onLongClick = { drag.pickUp(Dragged(app, item)) },
                    actionLabel = stringResource(R.string.remove),
                    onAction = { viewModel.removeItem(item) },
                    modifier = Modifier
                        .animateItem()
                        .graphicsLayer { alpha = if (drag.dragged?.source?.id == item.id) 0.3f else 1f }
                        .padding(vertical = 8.dp),
                ) {
                    AppIcon(
                        app, viewModel.repository, iconSize,
                        Modifier.notificationDot(dotColor, dotDescription) {
                            NotificationDotService.hasDot(app)
                        },
                    )
                }
            }
        }
    }
}

/** A card with the folder's name, which can be edited, above its apps. A tap beside it closes it. */
@Composable
fun FolderWindow(
    id: Any,
    name: String,
    onRename: (String) -> Unit,
    onClose: () -> Unit,
    cardModifier: Modifier = Modifier,
    apps: @Composable () -> Unit,
) {
    val currentOnClose by rememberUpdatedState(onClose)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .pointerInput(Unit) { detectTapGestures { currentOnClose() } }
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = cardModifier
                .widthIn(max = 420.dp)
                // Keeps taps between the icons from closing the folder.
                .pointerInput(Unit) { detectTapGestures {} },
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(16.dp)) {
                FolderName(id, name, onRename)
                apps()
            }
        }
    }
}

private class FolderBounds {
    var card = Rect.Zero
    var grid = Rect.Zero
}

/**
 * While an app of the open folder is dragged, moves it to the position under the finger, scrolls at
 * the top and bottom, and closes the folder once the finger leaves it.
 */
@Composable
private fun DragInFolder(viewModel: LauncherViewModel, gridState: LazyGridState, bounds: FolderBounds) {
    val drag = viewModel.drag
    val dragged = drag.dragged?.source
    val haptics = LocalHaptics.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    LaunchedEffect(dragged?.id) {
        if (dragged == null) return@LaunchedEffect
        val edge = with(density) { 40.dp.toPx() }
        val step = with(density) { 6.dp.toPx() }
        while (true) {
            withFrameNanos {}
            val pointer = drag.pointer
            if (!bounds.card.contains(pointer)) {
                viewModel.showHome()
                break
            }
            when {
                pointer.y < bounds.grid.top + edge -> gridState.scrollBy(-step)
                pointer.y > bounds.grid.bottom - edge -> gridState.scrollBy(step)
            }
            val position = gridState.positionAt(pointer - bounds.grid.topLeft, rtl) ?: continue
            val current = viewModel.layout?.find { it.id == dragged.id }?.place?.column
            if (position != current) {
                // Otherwise the grid would scroll along if its first visible app moves.
                gridState.requestScrollToItem(
                    gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset,
                )
                viewModel.moveInFolder(dragged, position)
                haptics.step()
            }
        }
    }
}

/** The position of the app at [point], or the last one if it is in the empty space after that. */
private fun LazyGridState.positionAt(point: Offset, rtl: Boolean): Int? {
    val items = layoutInfo.visibleItemsInfo
    items.find { Rect(it.offset.toOffset(), it.size.toSize()).contains(point) }?.let { return it.index }
    val last = items.lastOrNull()?.takeIf { it.index == layoutInfo.totalItemsCount - 1 } ?: return null
    val isBeside = if (rtl) point.x < last.offset.x else point.x > last.offset.x + last.size.width
    return last.index.takeIf { point.y > last.offset.y && isBeside }
}

@Composable
private fun FolderName(id: Any, initialName: String, onRename: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    var name by remember(id) { mutableStateOf(initialName) }
    TextField(
        value = name,
        onValueChange = {
            name = it
            onRename(it.trim())
        },
        modifier = Modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
        placeholder = {
            Text(stringResource(R.string.folder_name), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

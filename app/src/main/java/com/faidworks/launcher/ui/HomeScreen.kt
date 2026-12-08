package com.faidworks.launcher.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.gestures.Gesture
import com.faidworks.launcher.layout.Area
import com.faidworks.launcher.layout.Container
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.add
import com.faidworks.launcher.layout.inFolder
import com.faidworks.launcher.layout.itemAt
import com.faidworks.launcher.layout.landing
import com.faidworks.launcher.notifications.NotificationDotService
import kotlinx.coroutines.delay

private val EdgeWidth = 28.dp
private const val EDGE_HOLD_MS = 600L

/** Space that a cell needs besides its icon to fit a label below it. */
private val LabelSpace = 28.dp

@Composable
fun HomeScreen(
    viewModel: LauncherViewModel,
    pagerState: PagerState,
    widgetViews: WidgetViews,
    isDefault: Boolean,
    onSetDefault: () -> Unit,
    onGesture: (Gesture) -> Unit,
    onLaunch: (AppEntry) -> Unit,
) {
    val drag = viewModel.drag
    val grid = viewModel.grid
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // While a folder is open, an app is only dragged around in there.
    val target by remember(rtl, grid) {
        derivedStateOf {
            if (drag.dragged == null || viewModel.openFolder != null) {
                null
            } else {
                drag.target(pagerState.currentPage, grid, rtl)
            }
        }
    }
    val landing = (target as? DropTarget.Cell)?.let { landingAt(viewModel, it) }
    val haptics = LocalHaptics.current
    StepHaptics(spot = landing ?: target?.takeIf { it == DropTarget.Remove }, haptics)
    TurnPageAtEdge(drag, pagerState, rtl)

    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(viewModel) {
                // Sees every touch first, without taking it away from what was touched.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    viewModel.dismissHint()
                }
            }
            .pointerInput(viewModel) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        if (dragged < -SwipeThreshold.toPx()) onGesture(Gesture.SWIPE_UP)
                        if (dragged > SwipeThreshold.toPx()) onGesture(Gesture.SWIPE_DOWN)
                    },
                ) { _, amount -> dragged += amount }
            }
            .systemBarsPadding()
            .displayCutoutPadding()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Always takes up its space, so that the grid does not jump when a drag starts.
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            drag.dragged?.takeIf { viewModel.openFolder == null }?.let { RemoveTarget(drag, it, active = target == DropTarget.Remove) }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(viewModel, rtl, grid) {
                        detectTapGestures(
                            onDoubleTap = { onGesture(Gesture.DOUBLE_TAP) },
                            onLongPress = { position ->
                                val page = pagerState.currentPage
                                val items = viewModel.layout
                                // A widget may let touches through to here.
                                if (items != null && items.itemAt(drag.homeCell(page, grid, rtl)) == null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.openMenu(page, position)
                                }
                            },
                        )
                    },
                userScrollEnabled = drag.dragged == null,
            ) { page ->
                CellGrid(
                    viewModel, widgetViews, Container.HOME, page, grid.columns, grid.rows, landing, onLaunch,
                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                )
            }
            // Measures the visible page; the pages themselves move while scrolling.
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .onGloballyPositioned { drag.gridBounds = it.boundsInRoot() },
            )
            viewModel.menuPosition?.let {
                Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { it.round() }) {
                    HomeMenu(viewModel)
                }
            }
            viewModel.resizing?.takeIf { it.place.page == pagerState.currentPage }?.let {
                ResizeFrame(viewModel, it, rtl, Modifier.fillMaxSize().padding(horizontal = 12.dp))
            }
            if (viewModel.settings.showHint && viewModel.layout?.isEmpty() == true) {
                Text(
                    text = stringResource(R.string.home_hint),
                    modifier = Modifier.align(Alignment.Center).padding(48.dp),
                    color = Color.White,
                    style = wallpaperTextStyle(),
                    textAlign = TextAlign.Center,
                )
            }
        }

        PageDots(pagerState)
        if (viewModel.settings.showDock) {
            // Nothing can be dropped there while it is hidden.
            DisposableEffect(drag) { onDispose { drag.dockBounds = Rect.Zero } }
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                // If the width does not allow both, the size of the icons matters more than the gaps.
                val widestCell = maxWidth / grid.dockColumns
                val iconSize = viewModel.settings.dockIconSize.coerceAtMost(widestCell * MaxOverlap)
                val cellWidth = viewModel.settings.dockSpacing
                    ?.let { (iconSize * (1 + it / 100f)).coerceAtMost(widestCell) }
                    ?: widestCell
                CellGrid(
                    viewModel, widgetViews, Container.DOCK, 0, grid.dockColumns, 1, landing, onLaunch,
                    Modifier
                        .width(cellWidth * grid.dockColumns)
                        .height(iconSize + 16.dp)
                        .onGloballyPositioned { drag.dockBounds = it.boundsInRoot() },
                )
            }
        }

        if (!isDefault) {
            Button(onClick = onSetDefault, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.set_default))
            }
        }
        if (viewModel.settings.homeSearch) {
            Surface(
                onClick = { viewModel.openDrawer(search = true) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    text = stringResource(R.string.search_apps),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                )
            }
        }
    }
}

/** Where a dragged item would go. [inFolder] means into a folder with what is there already. */
private data class Landing(val area: Area, val inFolder: Boolean)

private fun landingAt(viewModel: LauncherViewModel, target: DropTarget.Cell): Landing? {
    val dragged = viewModel.drag.dragged ?: return null
    val items = viewModel.layout ?: return null
    viewModel.folderPartner(dragged, target)?.let { return Landing(it.area, inFolder = true) }
    val area = if (dragged.source != null) {
        items.landing(dragged.source, target.place, viewModel.grid)
    } else {
        dragged.app?.let { items.add(it, target.place, viewModel.grid) }?.last()?.area
    }
    return area?.let { Landing(it, inFolder = false) }
}

@Composable
private fun HomeMenu(viewModel: LauncherViewModel) {
    val context = LocalContext.current
    val wallpaper = stringResource(R.string.wallpaper)
    DropdownMenu(expanded = true, onDismissRequest = viewModel::closeMenu) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.widgets)) },
            onClick = viewModel::openWidgets,
        )
        DropdownMenuItem(
            text = { Text(wallpaper) },
            onClick = {
                viewModel.closeMenu()
                val pick = Intent(Intent.ACTION_SET_WALLPAPER)
                try {
                    context.startActivity(Intent.createChooser(pick, wallpaper))
                } catch (_: ActivityNotFoundException) {
                    // Nothing on this device can set a wallpaper.
                }
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.settings)) },
            onClick = viewModel::openSettings,
        )
    }
}

/** A page of the home screen, or the dock. [landing] is where a dragged item would go. */
@Composable
private fun CellGrid(
    viewModel: LauncherViewModel,
    widgetViews: WidgetViews,
    container: Container,
    page: Int,
    columns: Int,
    rows: Int,
    landing: Landing?,
    onLaunch: (AppEntry) -> Unit,
    modifier: Modifier,
) {
    val items = viewModel.layout.orEmpty()
        .filter { it.place.container == container && it.place.page == page }
        // Where dock icons overlap, each lies on top of the one before it.
        .sortedBy { it.place.column }
    BoxWithConstraints(modifier) {
        val cell = DpSize(maxWidth / columns, maxHeight / rows)
        val settings = viewModel.settings
        val inDock = container == Container.DOCK
        val wantedSize = if (inDock) settings.dockIconSize else settings.iconSize
        val showLabels = !inDock && settings.showLabels &&
            cell.height >= wantedSize + LabelSpace
        val iconSize = wantedSize
            .coerceAtMost(cell.height - 8.dp)
            .coerceAtMost(if (inDock) cell.width * MaxOverlap else cell.width - 8.dp)
        items.forEach { item ->
            key(item.id) {
                Box(Modifier.cellArea(item.area, cell), contentAlignment = Alignment.Center) {
                    if (item.isWidget) {
                        WidgetCell(viewModel, widgetViews, item)
                    } else {
                        HomeCell(viewModel, item, iconSize, showLabels, onLaunch)
                    }
                }
            }
        }
        val place = landing?.area?.place
        if (place?.container == container && place.page == page) {
            Box(Modifier.cellArea(landing.area, cell).dropHighlight(landing.inFolder))
        }
    }
}

/** Places content over [area] in a grid with cells of size [cell]. */
internal fun Modifier.cellArea(area: Area, cell: DpSize): Modifier = this
    .offset(cell.width * area.place.column, cell.height * area.place.row)
    .size(cell.width * area.span.columns, cell.height * area.span.rows)

@Composable
private fun HomeCell(
    viewModel: LauncherViewModel,
    item: HomeItem,
    iconSize: Dp,
    showLabel: Boolean,
    onLaunch: (AppEntry) -> Unit,
) {
    val apps = viewModel.appsByKey ?: return
    // Null for a folder, and for an app that is installed but disabled or out of reach for now.
    val app = apps[item.appKey]
    val isDragged = viewModel.drag.dragged?.source?.id == item.id
    IconCell(
        label = when {
            item.isFolder -> folderLabel(item)
            else -> app?.label ?: stringResource(R.string.unavailable)
        },
        onClick = { if (item.isFolder) viewModel.openFolder(item) else app?.let(onLaunch) },
        onLongClick = { viewModel.drag.pickUp(Dragged(app, item)) },
        actionLabel = stringResource(R.string.remove),
        onAction = { viewModel.removeItem(item) },
        // Unlike Modifier.alpha, this does not cut off an icon that is wider than its cell.
        modifier = if (!isDragged) Modifier else Modifier.graphicsLayer {
            alpha = 0.3f
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
        showLabel = showLabel,
        labelStyle = wallpaperTextStyle(),
    ) {
        // A large dock icon is drawn beyond its cell, but the cell remains what reacts to touch.
        val dotColor = MaterialTheme.colorScheme.primary
        val dotDescription = stringResource(R.string.has_notifications)
        Box(
            Modifier.wrapContentSize(unbounded = true).notificationDot(dotColor, dotDescription) {
                if (item.isFolder) {
                    viewModel.layout.orEmpty().inFolder(item.id)
                        .any { NotificationDotService.hasDot(apps[it.appKey]) }
                } else {
                    NotificationDotService.hasDot(app)
                }
            },
        ) {
            if (item.isFolder) {
                FolderIcon(viewModel, item, iconSize)
            } else {
                AppIcon(app, viewModel.repository, iconSize)
            }
        }
    }
}

@Composable
private fun RemoveTarget(drag: DragState, item: Dragged, active: Boolean) {
    DisposableEffect(drag) { onDispose { drag.removeBounds = Rect.Zero } }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.onGloballyPositioned { drag.removeBounds = it.boundsInRoot() },
        shape = CircleShape,
        color = if (active) colors.errorContainer else colors.surface.copy(alpha = 0.8f),
        contentColor = if (active) colors.onErrorContainer else colors.onSurface,
    ) {
        Text(
            // An app from the drawer is not on the home screen yet, so there is nothing to remove.
            text = stringResource(if (item.source == null) R.string.cancel else R.string.remove),
            modifier = Modifier.padding(horizontal = 40.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun PageDots(pagerState: PagerState) {
    Row(
        modifier = Modifier.height(20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pagerState.pageCount > 1) {
            repeat(pagerState.pageCount) { page ->
                val alpha = if (page == pagerState.currentPage) 1f else 0.4f
                Box(Modifier.size(6.dp).background(Color.White.copy(alpha = alpha), CircleShape))
            }
        }
    }
}

/** Ticks when a dragged item gets to another [spot], but not for the first one, where it starts. */
@Composable
private fun StepHaptics(spot: Any?, haptics: Haptics) {
    var last by remember { mutableStateOf<Any?>(null) }
    LaunchedEffect(spot) {
        if (spot != null && last != null) haptics.step()
        last = spot
    }
}

/** Turns the page, repeatedly, while a dragged item is held at the left or right screen edge. */
@Composable
private fun TurnPageAtEdge(drag: DragState, pagerState: PagerState, rtl: Boolean) {
    val screenWidth = LocalWindowInfo.current.containerSize.width
    val edgeWidth = with(LocalDensity.current) { EdgeWidth.toPx() }
    val step by remember(screenWidth, edgeWidth, rtl) {
        derivedStateOf {
            val toRight = when {
                drag.dragged == null -> 0
                drag.pointer.x < edgeWidth -> -1
                drag.pointer.x > screenWidth - edgeWidth -> 1
                else -> 0
            }
            if (rtl) -toRight else toRight
        }
    }
    LaunchedEffect(step) {
        while (step != 0) {
            delay(EDGE_HOLD_MS)
            val page = pagerState.currentPage + step
            if (page in 0 until pagerState.pageCount) pagerState.animateScrollToPage(page)
        }
    }
}

@Composable
private fun Modifier.dropHighlight(strong: Boolean): Modifier {
    val shape = RoundedCornerShape(16.dp)
    return padding(2.dp)
        .background(Color.White.copy(alpha = if (strong) 0.45f else 0.15f), shape)
        .border(1.5.dp, Color.White.copy(alpha = 0.7f), shape)
}

/** White with a shadow, to stay readable on a light wallpaper. */
@Composable
private fun wallpaperTextStyle() = MaterialTheme.typography.labelMedium.copy(
    color = Color.White,
    shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), blurRadius = 4f),
)

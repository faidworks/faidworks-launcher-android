package com.faidworks.launcher.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.R
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.AppRepository
import com.faidworks.launcher.notifications.NotificationDotService
import kotlinx.coroutines.launch

private val GridPadding = 8.dp
private val SmallestIcon = 28.dp

@Composable
fun AppDrawer(
    apps: List<AppEntry>?,
    query: String,
    onQueryChange: (String) -> Unit,
    showSearch: Boolean,
    focusSearch: Boolean,
    showTabs: Boolean,
    workProfileOn: Boolean,
    onWorkProfileChange: (Boolean) -> Unit,
    showHidden: Boolean,
    onShowHiddenChange: (Boolean) -> Unit,
    repository: AppRepository,
    iconSize: Dp,
    columns: Int?,
    rows: Int?,
    spacing: Int?,
    showLabels: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onAddToHome: (AppEntry) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    val workGridState = rememberLazyGridState()
    val pagerState = rememberPagerState { 2 }
    val closeOnPull = rememberPullToClose(onClose)

    LaunchedEffect(focusSearch) { if (focusSearch) focusRequester.requestFocus() }
    // Item keys would otherwise keep the old position when better matches appear above it.
    LaunchedEffect(query) { gridState.scrollToItem(0) }

    val grid = @Composable { shown: List<AppEntry>, state: LazyGridState ->
        AppGrid(
            shown, state, repository, iconSize, columns, rows, spacing, showLabels,
            onLaunch, onLongPress, onAddToHome,
            Modifier.nestedScroll(closeOnPull),
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.safeDrawingPadding()) {
            if (showSearch) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .focusRequester(focusRequester),
                    placeholder = { Text(stringResource(R.string.search_apps)) },
                    trailingIcon = if (query.isEmpty()) null else {
                        {
                            TextButton(onClick = { onQueryChange("") }) {
                                Text(stringResource(R.string.clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { if (query.isNotBlank()) apps?.firstOrNull()?.let(onLaunch) },
                    ),
                )
            }
            if (apps != null && apps.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_results),
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center,
                )
            }
            // A search covers both profiles, so the tabs only show without one.
            val (workApps, personalApps) =
                remember(apps) { apps.orEmpty().partition { it.isWork } }
            if (showTabs && query.isBlank()) {
                DrawerTabs(pagerState, showHidden, onShowHiddenChange)
                HorizontalPager(pagerState, Modifier.fillMaxSize()) { page ->
                    if (page == 0) {
                        grid(personalApps, gridState)
                    } else {
                        Column {
                            WorkProfileSwitch(workProfileOn, onWorkProfileChange)
                            // Dimmed while off. Android offers to turn it on if one is opened.
                            Box(if (workProfileOn) Modifier else Modifier.alpha(0.4f)) {
                                grid(workApps, workGridState)
                            }
                        }
                    }
                }
            } else {
                grid(apps.orEmpty(), gridState)
            }
        }
    }
}

@Composable
private fun DrawerTabs(
    pagerState: PagerState,
    showHidden: Boolean,
    onShowHiddenChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    PrimaryTabRow(selectedTabIndex = pagerState.currentPage, containerColor = Color.Transparent) {
        listOf(R.string.tab_personal, R.string.tab_work).forEachIndexed { page, label ->
            DrawerTab(
                label = stringResource(label),
                selected = pagerState.currentPage == page,
                onClick = { scope.launch { pagerState.animateScrollToPage(page) } },
                showHidden = showHidden,
                onShowHiddenChange = onShowHiddenChange,
            )
        }
    }
}

/** Like a Material tab, which does not support a long press. */
@Composable
private fun DrawerTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    showHidden: Boolean,
    onShowHiddenChange: (Boolean) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .height(48.dp)
            .semantics { this.selected = selected }
            .combinedClickable(
                role = Role.Tab,
                onLongClickLabel = stringResource(R.string.tab_options),
                onLongClick = { menuOpen = true },
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.run { if (selected) primary else onSurfaceVariant },
            style = MaterialTheme.typography.titleSmall,
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.show_hidden)) },
                onClick = {
                    menuOpen = false
                    onShowHiddenChange(!showHidden)
                },
                modifier = Modifier.semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(showHidden)
                },
                trailingIcon = { Checkbox(checked = showHidden, onCheckedChange = null) },
            )
        }
    }
}

@Composable
private fun WorkProfileSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.work_profile), Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun AppGrid(
    apps: List<AppEntry>,
    state: LazyGridState,
    repository: AppRepository,
    iconSize: Dp,
    columns: Int?,
    rows: Int?,
    spacing: Int?,
    showLabels: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onLongPress: (AppEntry) -> Unit,
    onAddToHome: (AppEntry) -> Unit,
    modifier: Modifier,
) {
    val addToHome = stringResource(R.string.add_to_home)
    val dotColor = MaterialTheme.colorScheme.primary
    val dotDescription = stringResource(R.string.has_notifications)
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        // Everything in a cell except the icon: see IconCell.
        val labelHeight = if (showLabels) {
            with(density) { MaterialTheme.typography.labelMedium.lineHeight.toDp() } + 6.dp
        } else {
            0.dp
        }
        val cellPadding = 8.dp
        val rowHeight = rows?.let {
            // The rows keep their height when the keyboard covers some of them.
            val keyboard = with(density) {
                (WindowInsets.ime.getBottom(this) - WindowInsets.systemBars.getBottom(this))
                    .coerceAtLeast(0).toDp()
            }
            // On a low screen, such as in landscape, fewer rows fit.
            ((maxHeight + keyboard - GridPadding * 2) / it)
                .coerceAtLeast(SmallestIcon + cellPadding + labelHeight)
        }
        // Icons first overlap, then shrink, if the chosen grid has no room for their normal size.
        val width = maxWidth - GridPadding * 2
        val shownSize = minOf(
            iconSize,
            width / (((columns ?: 1) - 1) / MaxOverlap + 1),
            rowHeight?.let { it - cellPadding - labelHeight } ?: iconSize,
        )
        val gap = spacing?.let { shownSize * (it / 100f) }
        val wantedCell = shownSize + (gap ?: 28.dp)
        val columnCount = columns
            ?: minOf(width / wantedCell, (width - shownSize) / wantedCell + 1).toInt().coerceAtLeast(1)
        // Icons can be wider than their cells, but the outer ones must not leave the screen.
        val widestCell = if (columnCount == 1) {
            width
        } else {
            minOf(width / columnCount, (width - shownSize) / (columnCount - 1))
        }
        // With a chosen number of columns, a small gap leaves space on both sides.
        val cellWidth = if (columns == null || gap == null) widestCell else minOf(wantedCell, widestCell)
        val sidePadding = ((width - cellWidth * columnCount) / 2).coerceAtLeast(0.dp)
        val cellModifier = if (rowHeight == null) {
            val outside = gap?.let { (it - cellPadding).coerceAtLeast(0.dp) } ?: 16.dp
            Modifier.padding(vertical = outside / 2)
        } else {
            val spare = rowHeight - shownSize - cellPadding - labelHeight
            Modifier.height(rowHeight).padding(top = spare / 2)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columnCount),
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(GridPadding + sidePadding, GridPadding),
        ) {
            items(apps, key = { it.key }) { app ->
                IconCell(
                    label = app.label,
                    onClick = { onLaunch(app) },
                    onLongClick = { onLongPress(app) },
                    actionLabel = addToHome,
                    onAction = { onAddToHome(app) },
                    modifier = cellModifier,
                    showLabel = showLabels,
                ) {
                    // Unbounded, so that a narrow cell does not squeeze it.
                    AppIcon(
                        app, repository, shownSize,
                        Modifier
                            .wrapContentSize(unbounded = true)
                            .notificationDot(dotColor, dotDescription) { NotificationDotService.hasDot(app) },
                        loadSize = iconSize,
                    )
                }
            }
        }
    }
}

/** Closes the drawer when the user keeps pulling down with the list already at the top. */
@Composable
private fun rememberPullToClose(onClose: () -> Unit): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { SwipeThreshold.toPx() }
    return remember(threshold, onClose) {
        object : NestedScrollConnection {
            private var pulled = 0f

            override fun onPostScroll(
                consumed: Offset, available: Offset, source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput) {
                    pulled = if (consumed.y != 0f) 0f else pulled + available.y
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled > threshold) onClose()
                pulled = 0f
                return Velocity.Zero
            }
        }
    }
}

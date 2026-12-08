package com.faidworks.launcher.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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
import com.faidworks.launcher.apps.PrivateSpace
import com.faidworks.launcher.apps.Profile
import com.faidworks.launcher.apps.ProfileStates
import com.faidworks.launcher.apps.drawerTabs
import com.faidworks.launcher.apps.normalizeForSearch
import com.faidworks.launcher.apps.onTab
import com.faidworks.launcher.drawer.DrawerFolder
import com.faidworks.launcher.drawer.ShownFolder
import com.faidworks.launcher.drawer.shownWith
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
    pullToSearch: Boolean,
    onSearch: () -> Unit,
    profiles: ProfileStates,
    separateWork: Boolean,
    onSwitchProfile: (Profile, Boolean) -> Unit,
    onPrivateSettings: () -> Unit,
    folders: List<DrawerFolder>,
    foldersFirst: Boolean,
    onOpenFolder: (Int, Profile) -> Unit,
    onDeleteFolder: (Int) -> Unit,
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
    val privateGridState = rememberLazyGridState()
    val tabs = remember(profiles, separateWork) { drawerTabs(profiles, separateWork) }
    val pagerState = rememberPagerState { tabs.size }
    var searchFocused by remember { mutableStateOf(false) }
    val pullDown = rememberPullDown {
        if (pullToSearch && !searchFocused) {
            onSearch()
            // If the search bar is not there yet, it gets the focus once it is.
            if (showSearch) focusRequester.requestFocus()
        } else {
            onClose()
        }
    }
    val focusManager = LocalFocusManager.current
    var goToPrivateTab by remember { mutableStateOf(false) }

    LaunchedEffect(focusSearch) { if (focusSearch) focusRequester.requestFocus() }
    // Item keys would otherwise keep the old position when better matches appear above it.
    LaunchedEffect(query) { gridState.scrollToItem(0) }

    // Unlocking a hidden Private Space only adds its tab once the user has confirmed.
    LaunchedEffect(tabs, goToPrivateTab) {
        if (goToPrivateTab && Profile.PRIVATE in tabs) {
            pagerState.scrollToPage(tabs.indexOf(Profile.PRIVATE))
            goToPrivateTab = false
        }
    }

    // A search looks inside folders, so it shows only apps.
    val shownFolders = if (query.isBlank()) folders else emptyList()
    val grid = @Composable { shown: List<AppEntry>, state: LazyGridState, tab: Profile ->
        val foldersHere = remember(shown, shownFolders) { shownFolders.shownWith(shown) }
        val others = remember(shown, foldersHere) {
            val inFolders = foldersHere.flatMapTo(HashSet()) { it.apps }
            shown.filter { it !in inFolders }
        }
        AppGrid(
            foldersHere, foldersFirst, { onOpenFolder(it, tab) }, onDeleteFolder, others, state, repository, iconSize, columns, rows, spacing, showLabels,
            onLaunch, onLongPress, onAddToHome,
            Modifier.nestedScroll(pullDown),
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
                        .focusRequester(focusRequester)
                        .onFocusChanged { searchFocused = it.isFocused },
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
            // A hidden Private Space only shows to someone who searches for it by its full name.
            val foundPrivateSpace = profiles.privateSpace == PrivateSpace.HIDDEN &&
                normalizeForSearch(query) == normalizeForSearch(stringResource(R.string.private_space))
            if (foundPrivateSpace) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        onQueryChange("")
                        goToPrivateTab = true
                        onSwitchProfile(Profile.PRIVATE, true)
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(16.dp),
                ) {
                    Text(stringResource(R.string.private_unlock_found))
                }
            } else if (apps != null && apps.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_results),
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center,
                )
            }
            // A search covers all profiles, so the tabs only show without one.
            if (tabs.size > 1 && query.isBlank()) {
                val appsByTab = remember(apps, tabs) { tabs.associateWith { apps.orEmpty().onTab(it, tabs) } }
                DrawerTabs(tabs, pagerState, showHidden, onShowHiddenChange)
                HorizontalPager(pagerState, Modifier.fillMaxSize(), key = { tabs[it] }) { page ->
                    val tab = tabs[page]
                    val shown = appsByTab.getValue(tab)
                    when (tab) {
                        Profile.PERSONAL -> grid(shown, gridState, tab)
                        Profile.WORK -> Column {
                            val on = profiles.workOn == true
                            WorkProfileSwitch(on) { onSwitchProfile(Profile.WORK, it) }
                            // Dimmed while off. Android offers to turn it on if one is opened.
                            Box(if (on) Modifier else Modifier.alpha(0.4f)) {
                                grid(shown, workGridState, tab)
                            }
                        }
                        Profile.PRIVATE -> if (profiles.privateSpace == PrivateSpace.UNLOCKED) {
                            Column {
                                PrivateSpaceBar(
                                    onSettings = onPrivateSettings,
                                    onLock = { onSwitchProfile(Profile.PRIVATE, false) },
                                )
                                grid(shown, privateGridState, tab)
                            }
                        } else {
                            LockedPrivateSpace(
                                onUnlock = { onSwitchProfile(Profile.PRIVATE, true) },
                                modifier = Modifier.nestedScroll(pullDown),
                            )
                        }
                    }
                }
            } else {
                grid(apps.orEmpty(), gridState, Profile.PERSONAL)
            }
        }
    }
}

@Composable
private fun PrivateSpaceBar(onSettings: () -> Unit, onLock: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.private_space), Modifier.weight(1f))
        if (AppRepository.HAS_PRIVATE_SPACE_SETTINGS) {
            TextButton(onClick = onSettings) { Text(stringResource(R.string.settings)) }
        }
        TextButton(onClick = onLock) { Text(stringResource(R.string.private_lock)) }
    }
}

@Composable
private fun LockedPrivateSpace(onUnlock: () -> Unit, modifier: Modifier) {
    Column(
        // Scrollable, so that pulling down works here too.
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.private_locked))
        Button(onClick = onUnlock) { Text(stringResource(R.string.private_unlock)) }
    }
}

@Composable
private fun DrawerTabs(
    tabs: List<Profile>,
    pagerState: PagerState,
    showHidden: Boolean,
    onShowHiddenChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // The pager only notices later if there are fewer tabs than before.
    val selected = pagerState.currentPage.coerceAtMost(tabs.lastIndex)
    PrimaryTabRow(selectedTabIndex = selected, containerColor = Color.Transparent) {
        tabs.forEachIndexed { page, tab ->
            DrawerTab(
                label = stringResource(
                    when (tab) {
                        Profile.PERSONAL -> R.string.tab_personal
                        Profile.WORK -> R.string.tab_work
                        Profile.PRIVATE -> R.string.tab_private
                    },
                ),
                selected = page == selected,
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
    folders: List<ShownFolder>,
    foldersFirst: Boolean,
    onOpenFolder: (Int) -> Unit,
    onDeleteFolder: (Int) -> Unit,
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
        fun LazyGridScope.folderCells() {
            items(folders, key = { it.folder.id }, contentType = { "folder" }) {
                DrawerFolderCell(
                    it, repository, shownSize, showLabels,
                    onOpen = { onOpenFolder(it.folder.id) },
                    onDelete = { onDeleteFolder(it.folder.id) },
                    modifier = cellModifier,
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columnCount),
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(GridPadding + sidePadding, GridPadding),
        ) {
            if (foldersFirst) folderCells()
            items(apps, key = { it.key }) { app ->
                IconCell(
                    label = app.label,
                    onClick = { onLaunch(app) },
                    onLongClick = { onLongPress(app) },
                    actionLabel = addToHome.takeIf { app.profile != Profile.PRIVATE },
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
            if (!foldersFirst) folderCells()
        }
    }
}

/** Calls [onPull] when the user keeps pulling down with the list already at the top. */
@Composable
private fun rememberPullDown(onPull: () -> Unit): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { SwipeThreshold.toPx() }
    return remember(threshold, onPull) {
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
                if (pulled > threshold) onPull()
                pulled = 0f
                return Velocity.Zero
            }
        }
    }
}

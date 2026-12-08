package com.faidworks.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.Screen
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.AppShortcut
import com.faidworks.launcher.gestures.Gesture
import com.faidworks.launcher.gestures.GestureAction
import com.faidworks.launcher.layout.pageCount
import kotlinx.coroutines.launch

internal val SwipeThreshold = 48.dp

@Composable
fun LauncherScreen(
    viewModel: LauncherViewModel,
    isDefault: Boolean,
    onSetDefault: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onShortcut: (AppShortcut) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    onUninstall: (AppEntry) -> Unit,
    onAddWidget: (AppWidgetProviderInfo) -> Unit,
    onGesture: (Gesture) -> Unit,
    onPrivateSettings: () -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shortcutIconPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    val haptics = LocalHaptics.current
    val drag = viewModel.drag
    val widgetViews = remember(context, viewModel) { WidgetViews(context, viewModel.widgets) }
    LaunchedEffect(viewModel.layout) {
        widgetViews.retain(viewModel.layout.orEmpty().mapNotNullTo(HashSet()) { it.widgetId })
    }
    // Kept here so the page survives opening the drawer. A drag offers one extra, empty page.
    val pagerState = rememberPagerState {
        viewModel.layout.orEmpty().pageCount() + if (drag.dragged != null) 1 else 0
    }

    val iconPx = with(LocalDensity.current) { viewModel.settings.drawerIconSize.roundToPx() }
    val repository = viewModel.repository
    LaunchedEffect(viewModel.apps, iconPx, repository.iconPack, repository.themedIcons) {
        repository.preloadIcons(viewModel.apps.orEmpty(), iconPx)
    }

    LaunchedEffect(viewModel.requestedPage) {
        viewModel.requestedPage?.let {
            pagerState.animateScrollToPage(it)
            viewModel.onPageShown()
        }
    }

    // Back does nothing on a home screen, but must still exit if we are just a normal app.
    BackHandler(
        enabled = viewModel.screen != Screen.HOME || viewModel.resizing != null ||
            viewModel.openFolder != null || isDefault,
        onBack = viewModel::onBack,
    )

    fun drop(item: Dragged) {
        // Dropped inside the folder, which already shows it in its new position.
        if (viewModel.openFolder != null) {
            haptics.drop()
            return
        }
        val target = drag.target(pagerState.currentPage, viewModel.grid, rtl)
        if (target != null) haptics.drop()
        when (target) {
            is DropTarget.Cell -> {
                val partner = viewModel.folderPartner(item, target)
                when {
                    partner != null -> viewModel.putInFolder(partner, item)
                    item.source != null -> viewModel.moveItem(item.source, target.place)
                    item.app != null && !viewModel.addToHome(item.app, target.place) ->
                        Toast.makeText(context, R.string.no_room, Toast.LENGTH_SHORT).show()
                }
            }
            DropTarget.Remove -> item.source?.let(viewModel::removeItem)
            null -> Unit
        }
    }

    Box(
        with(drag) {
            Modifier
                .fillMaxSize()
                .trackDrag(
                    // An open folder stays until the app is dragged out of it.
                    onStart = { if (viewModel.openFolder == null) viewModel.showHome() },
                    onDrop = ::drop,
                    onHold = { viewModel.onHold(it, shortcutIconPx) },
                )
        },
    ) {
        AnimatedVisibility(viewModel.screen == Screen.HOME, enter = fadeIn(), exit = fadeOut()) {
            HomeScreen(
                viewModel = viewModel,
                pagerState = pagerState,
                widgetViews = widgetViews,
                isDefault = isDefault,
                onSetDefault = onSetDefault,
                onGesture = {
                    val action = viewModel.settings.gestures[it]
                    if (action != null && action != GestureAction.NONE) haptics.gesture()
                    onGesture(it)
                },
                onLaunch = onLaunch,
            )
        }
        AnimatedVisibility(
            visible = viewModel.screen == Screen.DRAWER,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            AppDrawer(
                apps = viewModel.results,
                query = viewModel.query,
                onQueryChange = { viewModel.query = it },
                // Also shown if the user asked to search, from the home screen, by gesture or by pulling down.
                showSearch = viewModel.settings.drawerSearch || viewModel.focusSearch,
                focusSearch = viewModel.focusSearch,
                pullToSearch = viewModel.settings.pullToSearch,
                onSearch = viewModel::searchDrawer,
                profiles = viewModel.profiles,
                separateWork = viewModel.settings.workTab,
                onSwitchProfile = { profile, on ->
                    scope.launch {
                        if (!viewModel.switchProfile(profile, on)) {
                            Toast.makeText(context, R.string.profile_failed, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onPrivateSettings = onPrivateSettings,
                folders = viewModel.settings.drawerFolders,
                foldersFirst = viewModel.settings.foldersFirst,
                onOpenFolder = viewModel::openDrawerFolder,
                onDeleteFolder = viewModel::deleteDrawerFolder,
                showHidden = viewModel.showHidden,
                onShowHiddenChange = { viewModel.showHidden = it },
                repository = viewModel.repository,
                iconSize = viewModel.settings.drawerIconSize,
                columns = viewModel.settings.drawerColumns,
                rows = viewModel.settings.drawerRows,
                spacing = viewModel.settings.drawerSpacing,
                showLabels = viewModel.settings.drawerLabels,
                onLaunch = onLaunch,
                onLongPress = { drag.pickUp(Dragged(it, source = null)) },
                onAddToHome = viewModel::addToHome,
                onClose = viewModel::showHome,
            )
        }
        AnimatedVisibility(
            visible = viewModel.screen == Screen.WIDGETS,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            WidgetPicker(viewModel, onPick = onAddWidget)
        }
        AnimatedVisibility(
            visible = viewModel.screen == Screen.SETTINGS,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            SettingsScreen(viewModel, onBackUp, onRestore)
        }
        if (viewModel.askForLockAccess) LockAccessDialog(onClose = { viewModel.askForLockAccess = false })
        viewModel.shownDrawerFolder?.let { DrawerFolderPopup(viewModel, it, onLaunch) }
        viewModel.addingToFolder?.let { AddToFolderDialog(viewModel, it) }
        viewModel.openFolder?.let { FolderPopup(viewModel, it, onLaunch) }
        viewModel.appMenu?.let {
            Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { it.position.round() }) {
                AppMenu(viewModel, it, onShortcut, onAppInfo, onUninstall)
            }
        }
        drag.dragged?.let { DraggedItem(viewModel, it, Modifier.align(AbsoluteAlignment.TopLeft)) }
    }
}

@Composable
private fun DraggedItem(viewModel: LauncherViewModel, item: Dragged, modifier: Modifier) {
    val drag = viewModel.drag
    if (item.source?.isWidget == true) {
        // Without a picture, the highlighted cells alone show where the widget will go.
        item.picture?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = modifier.graphicsLayer {
                    translationX = drag.pointer.x - item.grabbedAt.x
                    translationY = drag.pointer.y - item.grabbedAt.y
                    alpha = 0.8f
                },
            )
        }
        return
    }
    val size = viewModel.settings.iconSize
    Box(
        modifier.graphicsLayer {
            translationX = drag.pointer.x - this.size.width / 2
            translationY = drag.pointer.y - this.size.height / 2
            scaleX = 1.2f
            scaleY = 1.2f
        },
    ) {
        if (item.source?.isFolder == true) {
            FolderIcon(viewModel, item.source, size)
        } else {
            AppIcon(item.app, viewModel.repository, size)
        }
    }
}

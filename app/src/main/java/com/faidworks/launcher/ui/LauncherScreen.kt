package com.faidworks.launcher.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.layout.pageCount

internal val SwipeThreshold = 48.dp

@Composable
fun LauncherScreen(
    viewModel: LauncherViewModel,
    isDefault: Boolean,
    onSetDefault: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
) {
    val context = LocalContext.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val drag = viewModel.drag
    // Kept here so the page survives opening the drawer. A drag offers one extra, empty page.
    val pagerState = rememberPagerState {
        viewModel.layout.orEmpty().pageCount() + if (drag.dragged != null) 1 else 0
    }

    var handledRequests by remember { mutableIntStateOf(viewModel.firstPageRequests) }
    LaunchedEffect(viewModel.firstPageRequests) {
        if (handledRequests != viewModel.firstPageRequests) {
            handledRequests = viewModel.firstPageRequests
            pagerState.animateScrollToPage(0)
        }
    }

    // Back does nothing on a home screen, but must still exit if we are just a normal app.
    BackHandler(enabled = viewModel.drawerOpen || isDefault) { viewModel.closeDrawer() }

    fun drop(item: Dragged) {
        when (val target = drag.target(pagerState.currentPage, viewModel.grid, rtl)) {
            is DropTarget.Cell -> when {
                item.source != null -> viewModel.moveItem(item.source, target.place)
                item.app != null && !viewModel.addToHome(item.app, target.place) ->
                    Toast.makeText(context, R.string.no_room, Toast.LENGTH_SHORT).show()
            }
            DropTarget.Remove -> item.source?.let(viewModel::removeItem)
            null -> Unit
        }
    }

    Box(
        with(drag) {
            Modifier
                .fillMaxSize()
                .trackDrag(onStart = { viewModel.closeDrawer() }, onDrop = ::drop)
        },
    ) {
        AnimatedVisibility(!viewModel.drawerOpen, enter = fadeIn(), exit = fadeOut()) {
            HomeScreen(
                viewModel = viewModel,
                pagerState = pagerState,
                isDefault = isDefault,
                onSetDefault = onSetDefault,
                onLaunch = onLaunch,
            )
        }
        AnimatedVisibility(
            visible = viewModel.drawerOpen,
            enter = slideInVertically { it / 3 } + fadeIn(),
            exit = slideOutVertically { it / 3 } + fadeOut(),
        ) {
            AppDrawer(
                apps = viewModel.results,
                query = viewModel.query,
                onQueryChange = { viewModel.query = it },
                focusSearch = viewModel.focusSearch,
                repository = viewModel.repository,
                onLaunch = onLaunch,
                onLongPress = { drag.pickUp(Dragged(it, source = null)) },
                onAddToHome = viewModel::addToHome,
                onClose = viewModel::closeDrawer,
            )
        }
        drag.dragged?.let { item ->
            AppIcon(
                app = item.app,
                repository = viewModel.repository,
                size = IconSize,
                modifier = Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .graphicsLayer {
                        translationX = drag.pointer.x - size.width / 2
                        translationY = drag.pointer.y - size.height / 2
                        scaleX = 1.2f
                        scaleY = 1.2f
                    },
            )
        }
    }
}

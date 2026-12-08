package com.faidworks.launcher.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.AppShortcut
import com.faidworks.launcher.apps.Profile
import com.faidworks.launcher.layout.HomeItem

/**
 * The menu of an icon, opened by a long press. [app] is null for a folder or an unavailable app,
 * and [item] is null in the drawer. [position] is in root coordinates.
 */
class AppMenuState(
    val app: AppEntry?,
    val item: HomeItem?,
    val shortcuts: List<AppShortcut>,
    val canUninstall: Boolean,
    val position: Offset,
)

@Composable
fun AppMenu(
    viewModel: LauncherViewModel,
    menu: AppMenuState,
    onShortcut: (AppShortcut) -> Unit,
    onAppInfo: (AppEntry) -> Unit,
    onUninstall: (AppEntry) -> Unit,
) {
    val context = LocalContext.current
    val isPrivate = menu.app?.profile == Profile.PRIVATE

    @Composable
    fun Entry(label: String, action: () -> Unit) = DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            viewModel.closeAppMenu()
            action()
        },
    )

    DropdownMenu(expanded = true, onDismissRequest = viewModel::closeAppMenu) {
        menu.shortcuts.forEach { shortcut ->
            DropdownMenuItem(
                text = { Text(shortcut.label) },
                onClick = {
                    viewModel.closeAppMenu()
                    onShortcut(shortcut)
                },
                leadingIcon = {
                    // These icons are drawn for a light background, and some are nearly black.
                    shortcut.icon?.let {
                        Image(
                            bitmap = it,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp).background(Color.White, CircleShape),
                        )
                    }
                },
            )
        }
        if (menu.shortcuts.isNotEmpty()) HorizontalDivider()
        if (menu.item != null) {
            Entry(stringResource(R.string.remove)) { viewModel.removeItem(menu.item) }
        } else if (menu.app != null && !isPrivate) {
            Entry(stringResource(R.string.add_to_home)) { viewModel.addToHome(menu.app) }
            if (viewModel.isInDrawerFolder(menu.app)) {
                Entry(stringResource(R.string.remove_from_folder)) { viewModel.removeFromDrawerFolder(menu.app) }
            } else {
                Entry(stringResource(R.string.add_to_folder)) { viewModel.addingToFolder = menu.app }
            }
        }
        if (menu.app != null) {
            if (isPrivate) {
                // Locking the Private Space hides it. A list of hidden apps would give it away.
            } else if (viewModel.isHidden(menu.app)) {
                Entry(stringResource(R.string.unhide_app)) { viewModel.setHidden(menu.app, false) }
            } else {
                val message = stringResource(R.string.app_hidden, menu.app.label)
                Entry(stringResource(R.string.hide_app)) {
                    viewModel.setHidden(menu.app, true)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
            Entry(stringResource(R.string.app_info)) { onAppInfo(menu.app) }
            if (menu.canUninstall) {
                Entry(stringResource(R.string.uninstall)) { onUninstall(menu.app) }
            }
        }
    }
}

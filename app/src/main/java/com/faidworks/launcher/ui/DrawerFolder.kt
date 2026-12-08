package com.faidworks.launcher.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.AppRepository
import com.faidworks.launcher.drawer.ShownFolder
import com.faidworks.launcher.drawer.shownWith
import com.faidworks.launcher.notifications.NotificationDotService

/** A folder in the drawer. A long press offers to delete it. */
@Composable
fun DrawerFolderCell(
    shown: ShownFolder,
    repository: AppRepository,
    iconSize: Dp,
    showLabel: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val dotColor = MaterialTheme.colorScheme.primary
    val dotDescription = stringResource(R.string.has_notifications)
    val delete = stringResource(R.string.delete_folder)
    Box {
        IconCell(
            label = shown.folder.name.ifBlank { stringResource(R.string.folder) },
            onClick = onOpen,
            onLongClick = { menuOpen = true },
            actionLabel = delete,
            onAction = onDelete,
            modifier = modifier,
            showLabel = showLabel,
        ) {
            Box(
                Modifier.wrapContentSize(unbounded = true).notificationDot(dotColor, dotDescription) {
                    shown.apps.any(NotificationDotService::hasDot)
                },
            ) {
                FolderIcon(
                    shown.apps, repository, iconSize,
                    background = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(delete) },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

/** An open folder over the drawer. */
@Composable
fun DrawerFolderPopup(viewModel: LauncherViewModel, shown: ShownFolder, onLaunch: (AppEntry) -> Unit) {
    val iconSize = viewModel.settings.iconSize
    val dotColor = MaterialTheme.colorScheme.primary
    val dotDescription = stringResource(R.string.has_notifications)
    val remove = stringResource(R.string.remove_from_folder)
    FolderWindow(
        id = shown.folder.id,
        name = shown.folder.name,
        onRename = { viewModel.renameDrawerFolder(shown.folder.id, it) },
        onClose = viewModel::closeDrawerFolder,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(iconSize + 28.dp),
            modifier = Modifier.heightIn(max = 420.dp),
        ) {
            items(shown.apps, key = { it.key }) { app ->
                IconCell(
                    label = app.label,
                    onClick = { onLaunch(app) },
                    onLongClick = { viewModel.drag.pickUp(Dragged(app, source = null)) },
                    actionLabel = remove,
                    onAction = { viewModel.removeFromDrawerFolder(app) },
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    AppIcon(
                        app, viewModel.repository, iconSize,
                        Modifier.notificationDot(dotColor, dotDescription) { NotificationDotService.hasDot(app) },
                    )
                }
            }
        }
    }
}

/** Lets the user pick a drawer folder for [app], or make a new one. */
@Composable
fun AddToFolderDialog(viewModel: LauncherViewModel, app: AppEntry) {
    var name by remember { mutableStateOf("") }
    val folders = viewModel.settings.drawerFolders.shownWith(viewModel.ordinaryApps)
    val close = { viewModel.addingToFolder = null }
    fun create() {
        if (name.isBlank()) return
        viewModel.addToNewDrawerFolder(app, name.trim())
        close()
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.add_to_folder)) },
        text = {
            Column {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(folders, key = { it.folder.id }) {
                        Text(
                            text = it.folder.name.ifBlank { stringResource(R.string.folder) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.addToDrawerFolder(app, it.folder.id)
                                    close()
                                }
                                .padding(vertical = 14.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text(stringResource(R.string.new_folder)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { create() }),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = ::create, enabled = name.isNotBlank()) { Text(stringResource(R.string.create)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
    )
}

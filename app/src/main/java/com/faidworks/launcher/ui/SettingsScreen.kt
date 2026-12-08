package com.faidworks.launcher.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.apps.IconPack
import com.faidworks.launcher.apps.IconPackChoice
import com.faidworks.launcher.gestures.Gesture
import com.faidworks.launcher.gestures.GestureAction
import com.faidworks.launcher.gestures.LockScreenService
import com.faidworks.launcher.settings.LauncherSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(viewModel: LauncherViewModel, onBackUp: () -> Unit, onRestore: () -> Unit) {
    var confirmRestore by remember { mutableStateOf(false) }
    if (confirmRestore) {
        RestoreDialog(onConfirm = onRestore, onClose = { confirmRestore = false })
    }
    val settings = viewModel.settings
    val grid = viewModel.editedGrid
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .safeDrawingPadding()
                .padding(vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.settings),
                modifier = Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.headlineSmall,
            )

            SectionTitle(stringResource(R.string.settings_search))
            SwitchSetting(stringResource(R.string.home_search), settings.homeSearch) {
                viewModel.changeSettings(settings.copy(homeSearch = it))
            }
            SwitchSetting(stringResource(R.string.drawer_search), settings.drawerSearch) {
                viewModel.changeSettings(settings.copy(drawerSearch = it))
            }

            SectionTitle(stringResource(R.string.settings_home))
            NumberSetting(stringResource(R.string.columns), grid.columns, LauncherSettings.Columns) {
                viewModel.editedGrid = grid.copy(columns = it)
            }
            NumberSetting(stringResource(R.string.rows), grid.rows, LauncherSettings.Rows) {
                viewModel.editedGrid = grid.copy(rows = it)
            }
            IconSizeSetting(settings.iconPercent, LauncherSettings.IconPercent) {
                viewModel.changeSettings(settings.copy(iconPercent = it))
            }
            SwitchSetting(stringResource(R.string.show_labels), settings.showLabels) {
                viewModel.changeSettings(settings.copy(showLabels = it))
            }

            SectionTitle(stringResource(R.string.settings_dock))
            SwitchSetting(stringResource(R.string.show_dock), settings.showDock) {
                viewModel.changeSettings(settings.copy(showDock = it))
            }
            NumberSetting(
                stringResource(R.string.dock_columns), grid.dockColumns, LauncherSettings.DockColumns,
            ) {
                viewModel.editedGrid = grid.copy(dockColumns = it)
            }
            IconSizeSetting(settings.dockIconPercent, LauncherSettings.DockIconPercent) {
                viewModel.changeSettings(settings.copy(dockIconPercent = it))
            }
            SpacingSetting(settings.dockSpacing) {
                viewModel.changeSettings(settings.copy(dockSpacing = it))
            }

            SectionTitle(stringResource(R.string.action_drawer))
            AutoNumberSetting(
                stringResource(R.string.columns), settings.drawerColumns, LauncherSettings.DrawerColumns,
            ) {
                viewModel.changeSettings(settings.copy(drawerColumns = it))
            }
            AutoNumberSetting(
                stringResource(R.string.rows_on_screen), settings.drawerRows, LauncherSettings.DrawerRows,
            ) {
                viewModel.changeSettings(settings.copy(drawerRows = it))
            }
            IconSizeSetting(settings.drawerIconPercent, LauncherSettings.DrawerIconPercent) {
                viewModel.changeSettings(settings.copy(drawerIconPercent = it))
            }
            SpacingSetting(settings.drawerSpacing) {
                viewModel.changeSettings(settings.copy(drawerSpacing = it))
            }
            SwitchSetting(stringResource(R.string.show_labels), settings.drawerLabels) {
                viewModel.changeSettings(settings.copy(drawerLabels = it))
            }
            val hiddenCount = viewModel.apps.orEmpty().count(viewModel::isHidden)
            ClickableSetting(
                stringResource(R.string.hidden_apps), hiddenCount.toString(), viewModel::openHiddenApps,
            )
            if (viewModel.workProfileOn != null) {
                SwitchSetting(stringResource(R.string.work_tab), settings.workTab) {
                    viewModel.changeSettings(settings.copy(workTab = it))
                }
            }

            SectionTitle(stringResource(R.string.icon_pack))
            IconPackSetting(viewModel)

            SectionTitle(stringResource(R.string.settings_gestures))
            Gesture.entries.forEach { gesture ->
                GestureSetting(gesture, settings.gestures[gesture] ?: GestureAction.NONE) {
                    viewModel.changeSettings(settings.copy(gestures = settings.gestures + (gesture to it)))
                    if (it == GestureAction.LOCK_SCREEN && !LockScreenService.isEnabled) {
                        viewModel.askForLockAccess = true
                    }
                }
            }

            SectionTitle(stringResource(R.string.settings_backup))
            ClickableSetting(stringResource(R.string.back_up), onClick = onBackUp)
            ClickableSetting(stringResource(R.string.restore)) { confirmRestore = true }
        }
    }
}

@Composable
fun HiddenAppsScreen(viewModel: LauncherViewModel) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        LazyColumn(Modifier.safeDrawingPadding()) {
            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Text(
                        text = stringResource(R.string.hidden_apps),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = stringResource(R.string.hidden_apps_note),
                        modifier = Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(viewModel.apps.orEmpty(), key = { it.key }) { app ->
                val hidden = viewModel.isHidden(app)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(hidden, role = Role.Checkbox) { viewModel.setHidden(app, it) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app, viewModel.repository, 40.dp)
                    Text(app.label, Modifier.weight(1f).padding(horizontal = 16.dp))
                    Checkbox(checked = hidden, onCheckedChange = null)
                }
            }
        }
    }
}

/** Explains the accessibility service before sending the user to the system settings for it. */
@Composable
fun LockAccessDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.lock_access_title)) },
        text = { Text(stringResource(R.string.lock_access_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onClose()
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
            ) { Text(stringResource(R.string.open_settings)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun RestoreDialog(onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.restore_title)) },
        text = { Text(stringResource(R.string.restore_text)) },
        confirmButton = {
            TextButton(onClick = { onClose(); onConfirm() }) {
                Text(stringResource(R.string.choose_file))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ClickableSetting(label: String, value: String = "", onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Text(label, Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GestureSetting(
    gesture: Gesture, action: GestureAction, onChange: (GestureAction) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        ClickableSetting(stringResource(gesture.label), stringResource(action.label)) { open = true }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp)) {
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                GestureAction.entries.forEach {
                    DropdownMenuItem(
                        text = { Text(stringResource(it.label)) },
                        onClick = {
                            open = false
                            onChange(it)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** A number that can also be null for automatic, which comes one step below the smallest. */
@Composable
private fun AutoNumberSetting(
    label: String,
    value: Int?,
    range: IntRange,
    step: Int = 1,
    text: String? = value?.toString(),
    onChange: (Int?) -> Unit,
) {
    val auto = range.first - step
    NumberSetting(
        label = label,
        value = value ?: auto,
        range = auto..range.last,
        step = step,
        text = text ?: stringResource(R.string.automatic),
    ) {
        onChange(it.takeIf { it != auto })
    }
}

/** A gap between icons, in percent of their size. */
@Composable
private fun SpacingSetting(value: Int?, onChange: (Int?) -> Unit) = AutoNumberSetting(
    label = stringResource(R.string.icon_spacing),
    value = value,
    range = LauncherSettings.Spacing,
    step = 10,
    text = value?.let { stringResource(R.string.percent, it) },
    onChange = onChange,
)

@Composable
private fun IconSizeSetting(value: Int, range: IntRange, onChange: (Int) -> Unit) = NumberSetting(
    label = stringResource(R.string.icon_size),
    value = value,
    range = range,
    step = 10,
    text = stringResource(R.string.percent, value),
    onChange = onChange,
)

@Composable
private fun NumberSetting(
    label: String,
    value: Int,
    range: IntRange,
    step: Int = 1,
    text: String = value.toString(),
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        StepButton("−", stringResource(R.string.decrease, label), value - step in range) {
            onChange(value - step)
        }
        Text(text, Modifier.widthIn(min = 56.dp), textAlign = TextAlign.Center)
        StepButton("+", stringResource(R.string.increase, label), value + step in range) {
            onChange(value + step)
        }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description },
        enabled = enabled,
    ) {
        Text(symbol, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun SwitchSetting(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun IconPackSetting(viewModel: LauncherViewModel) {
    val context = LocalContext.current
    val settings = viewModel.settings
    // Read each time the settings open. Installing a pack means leaving them.
    val packs by produceState<List<IconPackChoice>?>(null) {
        value = withContext(Dispatchers.IO) { IconPack.installed(context) }
    }
    val installed = packs ?: return
    if (installed.isEmpty()) {
        Text(
            text = stringResource(R.string.icon_pack_missing),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val none = IconPackChoice("", stringResource(R.string.icon_pack_none))
    // A pack that was uninstalled stays selected, in case it returns, but has no effect.
    val selected = settings.iconPack?.takeIf { name -> installed.any { it.packageName == name } }
    (listOf(none) + installed).forEach { pack ->
        val packageName = pack.packageName.ifEmpty { null }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected == packageName, role = Role.RadioButton) {
                    viewModel.changeSettings(settings.copy(iconPack = packageName))
                }
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected == packageName, onClick = null)
            Text(pack.label, Modifier.padding(start = 16.dp))
        }
    }
}

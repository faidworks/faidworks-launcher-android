package com.faidworks.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import com.faidworks.launcher.settings.LauncherSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(viewModel: LauncherViewModel) {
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

            SectionTitle(stringResource(R.string.settings_home))
            NumberSetting(stringResource(R.string.columns), grid.columns, LauncherSettings.Columns) {
                viewModel.editedGrid = grid.copy(columns = it)
            }
            NumberSetting(stringResource(R.string.rows), grid.rows, LauncherSettings.Rows) {
                viewModel.editedGrid = grid.copy(rows = it)
            }
            NumberSetting(
                stringResource(R.string.dock_columns), grid.dockColumns, LauncherSettings.DockColumns,
            ) {
                viewModel.editedGrid = grid.copy(dockColumns = it)
            }
            SwitchSetting(stringResource(R.string.show_labels), settings.showLabels) {
                viewModel.changeSettings(settings.copy(showLabels = it))
            }

            SectionTitle(stringResource(R.string.settings_icons))
            NumberSetting(
                label = stringResource(R.string.icon_size),
                value = settings.iconPercent,
                range = LauncherSettings.IconPercent,
                step = 10,
                text = stringResource(R.string.percent, settings.iconPercent),
            ) {
                viewModel.changeSettings(settings.copy(iconPercent = it))
            }

            SectionTitle(stringResource(R.string.icon_pack))
            IconPackSetting(viewModel)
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

package com.faidworks.launcher.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.faidworks.launcher.LauncherViewModel
import com.faidworks.launcher.R
import com.faidworks.launcher.SettingsPage
import com.faidworks.launcher.apps.AppRepository
import com.faidworks.launcher.apps.IconPack
import com.faidworks.launcher.apps.IconPackChoice
import com.faidworks.launcher.gestures.Gesture
import com.faidworks.launcher.gestures.GestureAction
import com.faidworks.launcher.gestures.LockScreenService
import com.faidworks.launcher.notifications.NotificationDotService
import com.faidworks.launcher.notifications.TestNotification
import com.faidworks.launcher.settings.HapticEvent
import com.faidworks.launcher.settings.LauncherSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(viewModel: LauncherViewModel, onBackUp: () -> Unit, onRestore: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        AnimatedContent(
            targetState = viewModel.settingsPage,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
        ) { page ->
            if (page == SettingsPage.HIDDEN_APPS) {
                HiddenAppsPage(viewModel)
                return@AnimatedContent
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .safeDrawingPadding()
                    .padding(PagePadding),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PageTitle(page, viewModel::onBack)
                when (page) {
                    SettingsPage.MAIN -> MainPage(viewModel)
                    SettingsPage.HOME -> HomePage(viewModel)
                    SettingsPage.DOCK -> DockPage(viewModel)
                    SettingsPage.DRAWER -> DrawerPage(viewModel)
                    SettingsPage.ICONS -> IconsPage(viewModel)
                    SettingsPage.GESTURES -> GesturesPage(viewModel)
                    SettingsPage.HAPTICS -> HapticsPage(viewModel)
                    SettingsPage.BACKUP -> BackupPage(onBackUp, onRestore)
                    SettingsPage.PRIVACY -> PrivacyPolicyPage()
                    SettingsPage.HIDDEN_APPS -> Unit
                }
            }
        }
    }
}

@Composable
private fun MainPage(viewModel: LauncherViewModel) {
    @Composable
    fun Link(page: SettingsPage, @StringRes summary: Int) =
        LinkSetting(stringResource(page.title), stringResource(summary)) { viewModel.settingsPage = page }

    SettingsCard {
        Link(SettingsPage.HOME, R.string.home_summary)
        Link(SettingsPage.DOCK, R.string.dock_summary)
        Link(SettingsPage.DRAWER, R.string.drawer_summary)
    }
    SettingsCard {
        Link(SettingsPage.ICONS, R.string.icons_summary)
        Link(SettingsPage.GESTURES, R.string.gestures_summary)
        Link(SettingsPage.HAPTICS, R.string.haptics_summary)
    }
    SettingsCard {
        Link(SettingsPage.BACKUP, R.string.backup_summary)
        Link(SettingsPage.PRIVACY, R.string.privacy_summary)
    }
}

@Composable
private fun HomePage(viewModel: LauncherViewModel) {
    val settings = viewModel.settings
    val grid = viewModel.editedGrid
    SettingsCard(stringResource(R.string.card_grid)) {
        NumberSetting(stringResource(R.string.columns), grid.columns, LauncherSettings.Columns) {
            viewModel.editedGrid = grid.copy(columns = it)
        }
        NumberSetting(stringResource(R.string.rows), grid.rows, LauncherSettings.Rows) {
            viewModel.editedGrid = grid.copy(rows = it)
        }
    }
    SettingsCard(stringResource(R.string.card_icons)) {
        IconSizeSetting(settings.iconPercent, LauncherSettings.IconPercent) {
            viewModel.changeSettings(settings.copy(iconPercent = it))
        }
        SwitchSetting(stringResource(R.string.show_labels), settings.showLabels) {
            viewModel.changeSettings(settings.copy(showLabels = it))
        }
    }
    SettingsCard {
        SwitchSetting(stringResource(R.string.show_search), settings.homeSearch) {
            viewModel.changeSettings(settings.copy(homeSearch = it))
        }
    }
}

@Composable
private fun DockPage(viewModel: LauncherViewModel) {
    val settings = viewModel.settings
    val grid = viewModel.editedGrid
    SettingsCard {
        SwitchSetting(stringResource(R.string.show_dock), settings.showDock) {
            viewModel.changeSettings(settings.copy(showDock = it))
        }
    }
    SettingsCard(stringResource(R.string.card_icons)) {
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
    }
}

@Composable
private fun DrawerPage(viewModel: LauncherViewModel) {
    val settings = viewModel.settings
    SettingsCard(stringResource(R.string.card_grid)) {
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
    }
    SettingsCard(stringResource(R.string.card_icons)) {
        IconSizeSetting(settings.drawerIconPercent, LauncherSettings.DrawerIconPercent) {
            viewModel.changeSettings(settings.copy(drawerIconPercent = it))
        }
        SpacingSetting(settings.drawerSpacing) {
            viewModel.changeSettings(settings.copy(drawerSpacing = it))
        }
        SwitchSetting(stringResource(R.string.show_labels), settings.drawerLabels) {
            viewModel.changeSettings(settings.copy(drawerLabels = it))
        }
    }
    SettingsCard(stringResource(R.string.card_apps)) {
        SwitchSetting(stringResource(R.string.show_search), settings.drawerSearch) {
            viewModel.changeSettings(settings.copy(drawerSearch = it))
        }
        SwitchSetting(
            stringResource(R.string.pull_to_search),
            settings.pullToSearch,
            note = stringResource(R.string.pull_to_search_note),
        ) {
            viewModel.changeSettings(settings.copy(pullToSearch = it))
        }
        SwitchSetting(
            stringResource(R.string.folders_first),
            settings.foldersFirst,
            note = stringResource(R.string.folders_first_note),
        ) {
            viewModel.changeSettings(settings.copy(foldersFirst = it))
        }
        if (viewModel.profiles.workOn != null) {
            SwitchSetting(stringResource(R.string.work_tab), settings.workTab) {
                viewModel.changeSettings(settings.copy(workTab = it))
            }
        }
        val hiddenCount = viewModel.ordinaryApps.count(viewModel::isHidden)
        ClickableSetting(stringResource(R.string.hidden_apps), hiddenCount.toString()) {
            viewModel.settingsPage = SettingsPage.HIDDEN_APPS
        }
        SwitchSetting(
            stringResource(R.string.search_hidden),
            settings.searchHidden,
            note = stringResource(R.string.search_hidden_note),
        ) {
            viewModel.changeSettings(settings.copy(searchHidden = it))
        }
    }
}

@Composable
private fun IconsPage(viewModel: LauncherViewModel) {
    val settings = viewModel.settings
    val context = LocalContext.current
    var explainAccess by remember { mutableStateOf(false) }
    fun openAccessSettings() {
        if (!NotificationDotService.openAccessSettings(context)) {
            Toast.makeText(context, R.string.action_failed, Toast.LENGTH_SHORT).show()
        }
    }
    if (explainAccess) {
        AccessDialog(
            R.string.dots_access_title, R.string.dots_access_text,
            onClose = { explainAccess = false }, onOpenSettings = ::openAccessSettings,
        )
    }
    SettingsCard {
        SwitchSetting(
            stringResource(R.string.dots), viewModel.dotsAllowed, note = stringResource(R.string.dots_note),
        ) {
            // Only the user can change this, in the system settings.
            if (it) explainAccess = true else openAccessSettings()
        }
        if (viewModel.dotsAllowed) TestNotificationSetting()
    }
    if (AppRepository.SUPPORTS_THEMED_ICONS) {
        SettingsCard {
            SwitchSetting(
                stringResource(R.string.themed_icons),
                settings.themedIcons,
                note = stringResource(R.string.themed_icons_note),
            ) {
                viewModel.changeSettings(settings.copy(themedIcons = it))
            }
        }
    }
    SettingsCard(stringResource(R.string.icon_pack)) { IconPackSetting(viewModel) }
}

@Composable
private fun TestNotificationSetting() {
    val context = LocalContext.current
    fun send() {
        val result = if (TestNotification.send(context)) R.string.test_sent else R.string.test_failed
        Toast.makeText(context, result, Toast.LENGTH_LONG).show()
    }
    // If the user refuses, sending fails and says why.
    val askPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { send() }
    ClickableSetting(stringResource(R.string.send_test)) {
        TestNotification.missingPermission(context)?.let(askPermission::launch) ?: send()
    }
}

@Composable
private fun HapticsPage(viewModel: LauncherViewModel) {
    val settings = viewModel.settings
    SettingsCard {
        HapticEvent.entries.forEach { event ->
            SwitchSetting(
                stringResource(event.title), event in settings.haptics, note = stringResource(event.note),
            ) {
                val changed = if (it) settings.haptics + event else settings.haptics - event
                viewModel.changeSettings(settings.copy(haptics = changed))
            }
        }
    }
    Text(
        text = stringResource(R.string.haptics_note),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun GesturesPage(viewModel: LauncherViewModel) {
    val settings = viewModel.settings
    SettingsCard {
        Gesture.entries.forEach { gesture ->
            GestureSetting(gesture, settings.gestures[gesture] ?: GestureAction.NONE) {
                viewModel.changeSettings(settings.copy(gestures = settings.gestures + (gesture to it)))
                if (it == GestureAction.LOCK_SCREEN && !LockScreenService.isEnabled) {
                    viewModel.askForLockAccess = true
                }
            }
        }
    }
}

@Composable
private fun BackupPage(onBackUp: () -> Unit, onRestore: () -> Unit) {
    var confirmRestore by remember { mutableStateOf(false) }
    if (confirmRestore) {
        RestoreDialog(onConfirm = onRestore, onClose = { confirmRestore = false })
    }
    SettingsCard {
        ClickableSetting(stringResource(R.string.back_up), onClick = onBackUp)
        ClickableSetting(stringResource(R.string.restore)) { confirmRestore = true }
    }
}

@Composable
private fun HiddenAppsPage(viewModel: LauncherViewModel) {
    val apps = viewModel.ordinaryApps
    LazyColumn(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PagePadding,
    ) {
        item {
            PageTitle(SettingsPage.HIDDEN_APPS, viewModel::onBack)
            Text(
                text = stringResource(
                    if (viewModel.settings.searchHidden) R.string.hidden_apps_note_search else R.string.hidden_apps_note,
                ),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        itemsIndexed(apps, key = { _, app -> app.key }) { index, app ->
            val hidden = viewModel.isHidden(app)
            // Together the rows look like one card, which could not load its rows one by one.
            Surface(
                shape = cardShape(first = index == 0, last = index == apps.lastIndex),
                color = cardColor(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(hidden, role = Role.Checkbox) { viewModel.setHidden(app, it) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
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
    AccessDialog(R.string.lock_access_title, R.string.lock_access_text, onClose) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
}

@Composable
private fun AccessDialog(
    @StringRes title: Int, @StringRes text: Int, onClose: () -> Unit, onOpenSettings: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(text)) },
        confirmButton = {
            TextButton(onClick = { onClose(); onOpenSettings() }) {
                Text(stringResource(R.string.open_settings))
            }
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
private fun GestureSetting(
    gesture: Gesture, action: GestureAction, onChange: (GestureAction) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        ClickableSetting(stringResource(gesture.label), stringResource(action.label)) { open = true }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp)) {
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
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected == packageName, onClick = null)
            Text(pack.label, Modifier.padding(start = 16.dp))
        }
    }
}

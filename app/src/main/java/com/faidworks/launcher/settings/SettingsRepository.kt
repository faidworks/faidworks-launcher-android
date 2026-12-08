package com.faidworks.launcher.settings

import android.content.Context
import android.util.Log
import androidx.datastore.core.IOException
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.faidworks.launcher.drawer.DrawerFolder
import com.faidworks.launcher.drawer.cleaned
import com.faidworks.launcher.drawer.parseDrawerFolders
import com.faidworks.launcher.drawer.toJson
import com.faidworks.launcher.gestures.DefaultGestures
import com.faidworks.launcher.gestures.Gesture
import com.faidworks.launcher.gestures.GestureAction
import com.faidworks.launcher.layout.GridSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException

data class LauncherSettings(
    val grid: GridSpec = GridSpec(),
    /** For the home screen and folders. */
    val iconPercent: Int = 100,
    /** A hidden dock keeps its icons. */
    val showDock: Boolean = true,
    val dockIconPercent: Int = 100,
    /** The gap between dock icons, in percent of their size. Null to fill the width. */
    val dockSpacing: Int? = null,
    val showLabels: Boolean = true,
    /** Package name of the icon pack. Null for the apps' own icons. */
    val iconPack: String? = null,
    /** Whether to show apps that support it in the colors of the wallpaper. */
    val themedIcons: Boolean = false,
    val gestures: Map<Gesture, GestureAction> = DefaultGestures,
    val haptics: Set<HapticEvent> = HapticEvent.Default,
    /** Keys of apps to leave out of the drawer. */
    val hiddenApps: Set<String> = emptySet(),
    /** Whether a search also finds hidden apps. */
    val searchHidden: Boolean = false,
    val drawerFolders: List<DrawerFolder> = emptyList(),
    /** Whether folders come before the apps in the drawer instead of after them. */
    val foldersFirst: Boolean = true,
    /** Whether work apps get their own tab in the drawer instead of being mixed in. */
    val workTab: Boolean = true,
    val homeSearch: Boolean = true,
    val drawerSearch: Boolean = true,
    /** Whether pulling down at the top of the drawer starts a search instead of closing it. */
    val pullToSearch: Boolean = false,
    val drawerLabels: Boolean = true,
    /** Null to fit as many as the icon size allows. */
    val drawerColumns: Int? = null,
    /** How many rows of the drawer fit on the screen. Null to space them by icon size. */
    val drawerRows: Int? = null,
    val drawerIconPercent: Int = 100,
    /** The gap between drawer icons, in percent of their size. Null for the normal one. */
    val drawerSpacing: Int? = null,
    /** Whether to explain an empty home screen. Off after its first use; not backed up. */
    val showHint: Boolean = true,
) {
    /** For values from outside, which may not be in range. */
    fun coerced() = copy(
        grid = GridSpec(
            columns = grid.columns.coerceIn(Columns),
            rows = grid.rows.coerceIn(Rows),
            dockColumns = grid.dockColumns.coerceIn(DockColumns),
        ),
        iconPercent = iconPercent.coerceIn(IconPercent),
        dockIconPercent = dockIconPercent.coerceIn(DockIconPercent),
        dockSpacing = dockSpacing?.coerceIn(Spacing),
        drawerColumns = drawerColumns?.coerceIn(DrawerColumns),
        drawerRows = drawerRows?.coerceIn(DrawerRows),
        drawerIconPercent = drawerIconPercent.coerceIn(DrawerIconPercent),
        drawerSpacing = drawerSpacing?.coerceIn(Spacing),
        drawerFolders = drawerFolders.cleaned(),
    )

    companion object {
        val Columns = 3..8
        val Rows = 3..9
        val DockColumns = 3..8
        val DrawerColumns = 3..8
        val DrawerRows = 3..10
        val IconPercent = 70..130
        val DockIconPercent = 50..200
        val DrawerIconPercent = 50..200

        /** At the lowest value the icons overlap. */
        val Spacing = -20..100
    }
}

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsRepository(private val context: Context) {
    private val pending = Channel<LauncherSettings>(Channel.CONFLATED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (settings in pending) {
                try {
                    write(settings)
                } catch (e: IOException) {
                    Log.w(TAG, "Cannot save settings", e)
                }
            }
        }
    }

    suspend fun load(): LauncherSettings {
        val stored = try {
            context.dataStore.data.first()
        } catch (e: IOException) {
            Log.w(TAG, "Cannot read settings", e)
            emptyPreferences()
        }
        return stored.toSettings()
    }

    /** Saves in the background. Only the newest of several waiting changes is written. */
    fun save(settings: LauncherSettings) {
        pending.trySend(settings)
    }

    private suspend fun write(settings: LauncherSettings) {
        context.dataStore.edit {
            it[COLUMNS] = settings.grid.columns
            it[ROWS] = settings.grid.rows
            it[DOCK_COLUMNS] = settings.grid.dockColumns
            it[ICON_PERCENT] = settings.iconPercent
            it[DOCK_ICON_PERCENT] = settings.dockIconPercent
            it[DRAWER_ICON_PERCENT] = settings.drawerIconPercent
            it[SHOW_LABELS] = settings.showLabels
            it[SHOW_DOCK] = settings.showDock
            it.putOrRemove(ICON_PACK, settings.iconPack)
            it[THEMED_ICONS] = settings.themedIcons
            settings.gestures.forEach { (gesture, action) -> it[gesture.key] = action.name }
            it[HAPTICS] = settings.haptics.mapTo(HashSet()) { event -> event.name }
            it[HIDDEN_APPS] = settings.hiddenApps
            it[SEARCH_HIDDEN] = settings.searchHidden
            it[DRAWER_FOLDERS] = settings.drawerFolders.toJson().toString()
            it[FOLDERS_FIRST] = settings.foldersFirst
            it[WORK_TAB] = settings.workTab
            it[HOME_SEARCH] = settings.homeSearch
            it[DRAWER_SEARCH] = settings.drawerSearch
            it[PULL_TO_SEARCH] = settings.pullToSearch
            it[DRAWER_LABELS] = settings.drawerLabels
            it[SHOW_HINT] = settings.showHint
            it.putOrRemove(DRAWER_COLUMNS, settings.drawerColumns)
            it.putOrRemove(DRAWER_ROWS, settings.drawerRows)
            it.putOrRemove(DOCK_SPACING, settings.dockSpacing)
            it.putOrRemove(DRAWER_SPACING, settings.drawerSpacing)
        }
    }

    private fun <T> MutablePreferences.putOrRemove(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun Preferences.toSettings(): LauncherSettings {
        val default = LauncherSettings()
        return LauncherSettings(
            grid = GridSpec(
                columns = this[COLUMNS] ?: default.grid.columns,
                rows = this[ROWS] ?: default.grid.rows,
                dockColumns = this[DOCK_COLUMNS] ?: default.grid.dockColumns,
            ),
            iconPercent = this[ICON_PERCENT] ?: default.iconPercent,
            // The dock and drawer used to share the size of the other icons.
            dockIconPercent = this[DOCK_ICON_PERCENT] ?: this[ICON_PERCENT] ?: default.dockIconPercent,
            drawerIconPercent = this[DRAWER_ICON_PERCENT] ?: this[ICON_PERCENT] ?: default.drawerIconPercent,
            showLabels = this[SHOW_LABELS] ?: default.showLabels,
            showDock = this[SHOW_DOCK] ?: default.showDock,
            iconPack = this[ICON_PACK],
            themedIcons = this[THEMED_ICONS] ?: default.themedIcons,
            gestures = default.gestures.mapValues { (gesture, fallback) ->
                GestureAction.named(this[gesture.key]) ?: fallback
            },
            haptics = this[HAPTICS]?.let(HapticEvent::named) ?: default.haptics,
            hiddenApps = this[HIDDEN_APPS].orEmpty(),
            searchHidden = this[SEARCH_HIDDEN] ?: default.searchHidden,
            drawerFolders = this[DRAWER_FOLDERS]?.let(::readFolders).orEmpty(),
            foldersFirst = this[FOLDERS_FIRST] ?: default.foldersFirst,
            workTab = this[WORK_TAB] ?: default.workTab,
            homeSearch = this[HOME_SEARCH] ?: default.homeSearch,
            drawerSearch = this[DRAWER_SEARCH] ?: default.drawerSearch,
            pullToSearch = this[PULL_TO_SEARCH] ?: default.pullToSearch,
            drawerLabels = this[DRAWER_LABELS] ?: default.drawerLabels,
            showHint = this[SHOW_HINT] ?: default.showHint,
            drawerColumns = this[DRAWER_COLUMNS],
            drawerRows = this[DRAWER_ROWS],
            dockSpacing = this[DOCK_SPACING],
            drawerSpacing = this[DRAWER_SPACING],
        ).coerced()
    }

    private fun readFolders(json: String): List<DrawerFolder> = try {
        parseDrawerFolders(JSONArray(json))
    } catch (e: JSONException) {
        Log.w(TAG, "Cannot read drawer folders", e)
        emptyList()
    }

    private companion object {
        const val TAG = "SettingsRepository"
        val COLUMNS = intPreferencesKey("columns")
        val ROWS = intPreferencesKey("rows")
        val DOCK_COLUMNS = intPreferencesKey("dock_columns")
        val ICON_PERCENT = intPreferencesKey("icon_percent")
        val DOCK_ICON_PERCENT = intPreferencesKey("dock_icon_percent")
        val DRAWER_ICON_PERCENT = intPreferencesKey("drawer_icon_percent")
        val SHOW_LABELS = booleanPreferencesKey("show_labels")
        val SHOW_DOCK = booleanPreferencesKey("show_dock")
        val ICON_PACK = stringPreferencesKey("icon_pack")
        val THEMED_ICONS = booleanPreferencesKey("themed_icons")
        val HAPTICS = stringSetPreferencesKey("haptics")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
        val SEARCH_HIDDEN = booleanPreferencesKey("search_hidden")
        val DRAWER_FOLDERS = stringPreferencesKey("drawer_folders")
        val FOLDERS_FIRST = booleanPreferencesKey("folders_first")
        val WORK_TAB = booleanPreferencesKey("work_tab")
        val HOME_SEARCH = booleanPreferencesKey("home_search")
        val DRAWER_SEARCH = booleanPreferencesKey("drawer_search")
        val PULL_TO_SEARCH = booleanPreferencesKey("pull_to_search")
        val DRAWER_LABELS = booleanPreferencesKey("drawer_labels")
        val DRAWER_COLUMNS = intPreferencesKey("drawer_columns")
        val DRAWER_ROWS = intPreferencesKey("drawer_rows")
        val DOCK_SPACING = intPreferencesKey("dock_spacing")
        val DRAWER_SPACING = intPreferencesKey("drawer_spacing")
        val SHOW_HINT = booleanPreferencesKey("show_hint")
        val Gesture.key get() = stringPreferencesKey("gesture_$name")
    }
}

package com.faidworks.launcher

import android.app.Application
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.IconPack
import com.faidworks.launcher.apps.PrivateSpace
import com.faidworks.launcher.apps.Profile
import com.faidworks.launcher.apps.ProfileStates
import com.faidworks.launcher.apps.allowedBy
import com.faidworks.launcher.apps.drawerTabs
import com.faidworks.launcher.apps.onTab
import com.faidworks.launcher.apps.searchApps
import com.faidworks.launcher.backup.Backup
import com.faidworks.launcher.backup.InvalidBackupException
import com.faidworks.launcher.backup.parseBackup
import com.faidworks.launcher.backup.toJson
import com.faidworks.launcher.drawer.DrawerFolder
import com.faidworks.launcher.drawer.ShownFolder
import com.faidworks.launcher.drawer.shownWith
import com.faidworks.launcher.drawer.withApp
import com.faidworks.launcher.drawer.withNewFolder
import com.faidworks.launcher.drawer.withoutApp
import com.faidworks.launcher.layout.Edge
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.Place
import com.faidworks.launcher.layout.Span
import com.faidworks.launcher.layout.add
import com.faidworks.launcher.layout.addAnywhere
import com.faidworks.launcher.layout.addWidget
import com.faidworks.launcher.layout.fitTo
import com.faidworks.launcher.layout.itemAt
import com.faidworks.launcher.layout.move
import com.faidworks.launcher.layout.moveInFolder
import com.faidworks.launcher.layout.newItem
import com.faidworks.launcher.layout.putInFolder
import com.faidworks.launcher.layout.resize
import com.faidworks.launcher.layout.tidyFolders
import com.faidworks.launcher.settings.LauncherSettings
import com.faidworks.launcher.ui.AppMenuState
import com.faidworks.launcher.ui.DragState
import com.faidworks.launcher.ui.Dragged
import com.faidworks.launcher.ui.DropTarget
import com.faidworks.launcher.widgets.defaultSpan
import com.faidworks.launcher.widgets.smallestSpan
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, DRAWER, WIDGETS, SETTINGS }

/** A page of the settings. Back leads to its [parent]. */
enum class SettingsPage(@param:StringRes val title: Int, val parent: SettingsPage?) {
    MAIN(R.string.settings, parent = null),
    HOME(R.string.settings_home, MAIN),
    DOCK(R.string.settings_dock, MAIN),
    DRAWER(R.string.action_drawer, MAIN),
    HIDDEN_APPS(R.string.hidden_apps, DRAWER),
    ICONS(R.string.card_icons, MAIN),
    GESTURES(R.string.settings_gestures, MAIN),
    HAPTICS(R.string.settings_haptics, MAIN),
    BACKUP(R.string.settings_backup, MAIN),
    PRIVACY(R.string.privacy_policy, MAIN),
}

/** A widget that has an id, but still needs the user's permission or setup. */
class PendingWidget(val id: Int, val info: AppWidgetProviderInfo, val span: Span, val page: Int)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val layoutRepository = (application as LauncherApp).layout
    val repository = (application as LauncherApp).apps
    val widgets = (application as LauncherApp).widgets

    /** Null until the first load finishes. */
    var apps by mutableStateOf<List<AppEntry>?>(null)
        private set

    /** Null until the first load finishes. */
    val appsByKey: Map<String, AppEntry>? by derivedStateOf { apps?.associateBy { it.key } }

    var query by mutableStateOf("")
    val results: List<AppEntry>? by derivedStateOf {
        val withHidden = showHidden || settings.searchHidden && query.isNotBlank()
        apps?.let { all -> searchApps(if (withHidden) all else all.filterNot(::isHidden), query) }
    }

    /** The apps that can be on the home screen or hidden. Private ones must not leave traces. */
    val ordinaryApps: List<AppEntry> by derivedStateOf {
        apps.orEmpty().filter { it.profile != Profile.PRIVATE }
    }

    var profiles by mutableStateOf(ProfileStates())
        private set

    /** Whether to stay on this screen while Android asks for the screen lock to open a profile. */
    private var awaitingUnlock = false

    /** The drawer folder that is open, with the tab it was opened on. */
    private var openDrawerFolder by mutableStateOf<Pair<Int, Profile>?>(null)

    /** The open drawer folder, if it still has apps to show. */
    val shownDrawerFolder: ShownFolder? by derivedStateOf {
        openDrawerFolder?.let { (id, tab) ->
            val onTab = results.orEmpty().onTab(tab, drawerTabs(profiles, settings.workTab))
            settings.drawerFolders.filter { it.id == id }.shownWith(onTab).firstOrNull()
        }
    }

    /** The app for which the user is picking a drawer folder. */
    var addingToFolder by mutableStateOf<AppEntry?>(null)

    /** Whether the drawer includes hidden apps. Lasts until the drawer is opened again. */
    var showHidden by mutableStateOf(false)

    private val settingsRepository = (application as LauncherApp).settings
    var settings by mutableStateOf(LauncherSettings())
        private set
    val grid: GridSpec get() = settings.grid

    /**
     * The grid size as edited in the settings. It takes effect on leaving them, so that passing
     * through a smaller size on the way does not rearrange the home screen.
     */
    var editedGrid: GridSpec
        get() = gridEdit ?: grid
        set(value) {
            gridEdit = value
        }
    private var gridEdit by mutableStateOf<GridSpec?>(null)

    /** Null until loaded. From then on this is the truth and the database follows it. */
    var layout by mutableStateOf<List<HomeItem>?>(null)
        private set

    val drag = DragState()

    private val cellSize: Size
        get() = drag.gridBounds.run { Size(width / grid.columns, height / grid.rows) }

    var screen by mutableStateOf(Screen.HOME)
        private set

    /** The page that shows while [screen] is [Screen.SETTINGS]. */
    var settingsPage by mutableStateOf(SettingsPage.MAIN)

    /** True if the user asked to search, so the drawer should show the search bar and keyboard. */
    var focusSearch by mutableStateOf(false)
        private set

    /** A home screen page to scroll to. */
    var requestedPage by mutableStateOf<Int?>(null)
        private set

    private var resizingId by mutableStateOf<Long?>(null)

    /** The widget that shows resize handles, if any. */
    val resizing: HomeItem? get() = resizingId?.let { id -> layout?.find { it.id == id } }

    var appMenu by mutableStateOf<AppMenuState?>(null)
        private set

    /** Whether the user allows access to notifications, which is what turns dots on. */
    var dotsAllowed by mutableStateOf(false)

    /** Whether to explain the access that the lock screen gesture needs. */
    var askForLockAccess by mutableStateOf(false)

    private var openFolderId by mutableStateOf<Long?>(null)
    val openFolder: HomeItem? get() = openFolderId?.let { id -> layout?.find { it.id == id } }

    /** Where to show the home screen menu, relative to the grid. Null while it is closed. */
    var menuPosition by mutableStateOf<Offset?>(null)
        private set

    private var widgetPage = 0
    var pendingWidget: PendingWidget? = null
        private set

    init {
        viewModelScope.launch {
            settings = settingsRepository.load()
            repository.themedIcons = settings.themedIcons
            reloadIconPack()
            // Normally changes nothing, unless the app died between saving settings and layout.
            val loaded = layoutRepository.load().map(::replaceSettingsIcon).fitTo(grid).tidyFolders()
            widgets.releaseAllExcept(loaded.mapNotNullTo(HashSet()) { it.widgetId })
            layout = loaded
            repository.apps.collect {
                reloadIconPack()
                showProfiles(repository.profileStates(), it)
                removeUninstalled()
            }
        }
    }

    fun openDrawer(search: Boolean) {
        query = ""
        focusSearch = search
        showHidden = false
        dismissHint()
        show(Screen.DRAWER)
    }

    /** Starts a search in the drawer that is already open. */
    fun searchDrawer() {
        focusSearch = true
    }

    /** Removes the hint on the empty home screen for good, once the user has done anything there. */
    fun dismissHint() {
        // Before the layout is there, the settings may not be loaded either.
        if (settings.showHint && layout != null) changeSettings(settings.copy(showHint = false))
    }

    private fun showProfiles(states: ProfileStates, loaded: List<AppEntry>?) {
        if (states != profiles) awaitingUnlock = false
        profiles = states
        // The list may be older than the state, and locked apps must not show even for a moment.
        apps = loaded?.allowedBy(states.privateSpace)
        val menuApp = appMenu?.app
        if (menuApp?.profile == Profile.PRIVATE && states.privateSpace != PrivateSpace.UNLOCKED) closeAppMenu()
    }

    /** Returns false if Android does not allow it. */
    suspend fun switchProfile(profile: Profile, on: Boolean): Boolean {
        awaitingUnlock = on
        val allowed = repository.switchProfile(profile, on)
        if (!allowed) awaitingUnlock = false
        // If Android asks for the screen lock first, the change arrives with the app list later.
        showProfiles(repository.profileStates(), apps)
        return allowed
    }

    /** Catches changes that were missed, such as becoming the default launcher. */
    fun onStart() {
        viewModelScope.launch {
            val states = repository.profileStates()
            if (apps != null && states != profiles) {
                showProfiles(states, apps)
                repository.reload()
            }
        }
    }

    /** Comes back to the home screen later, unless the user only left to unlock a profile. */
    fun onStop() {
        drag.end()
        if (awaitingUnlock) awaitingUnlock = false else showHome()
    }

    fun isHidden(app: AppEntry): Boolean = app.key in settings.hiddenApps

    /** Hidden apps are left out of the drawer and normally of search, but keep their home screen icons. */
    fun setHidden(app: AppEntry, hidden: Boolean) {
        val keys = settings.hiddenApps
        changeSettings(settings.copy(hiddenApps = if (hidden) keys + app.key else keys - app.key))
    }

    fun openDrawerFolder(id: Int, tab: Profile) {
        openDrawerFolder = id to tab
    }

    fun closeDrawerFolder() {
        openDrawerFolder = null
    }

    fun isInDrawerFolder(app: AppEntry): Boolean = settings.drawerFolders.any { app.key in it.apps }

    fun addToDrawerFolder(app: AppEntry, folderId: Int) = changeFolders { it.withApp(app.key, folderId) }

    fun addToNewDrawerFolder(app: AppEntry, name: String) = changeFolders { it.withNewFolder(name, app.key) }

    fun removeFromDrawerFolder(app: AppEntry) = changeFolders { it.withoutApp(app.key) }

    fun renameDrawerFolder(id: Int, name: String) = changeFolders { folders ->
        folders.map { if (it.id == id) it.copy(name = name) else it }
    }

    /** The apps of the folder go back to the drawer. */
    fun deleteDrawerFolder(id: Int) = changeFolders { folders -> folders.filter { it.id != id } }

    private fun changeFolders(change: (List<DrawerFolder>) -> List<DrawerFolder>) =
        changeSettings(settings.copy(drawerFolders = change(settings.drawerFolders)))

    /** Opens the menu for an empty spot on [page]. */
    fun openMenu(page: Int, position: Offset) {
        stopResizing()
        widgetPage = page
        menuPosition = position
    }

    fun closeMenu() {
        menuPosition = null
    }

    /** Opens the menu of an icon that was long-pressed, or the resize handles of a widget. */
    fun onHold(held: Dragged, shortcutIconPx: Int) {
        if (held.source?.isWidget == true) {
            startResizing(held.source)
            return
        }
        val position = drag.pointer
        val heldOn = screen
        viewModelScope.launch {
            val app = held.app
            val shortcuts = app?.let { repository.shortcuts(it, shortcutIconPx) }.orEmpty()
            val canUninstall = app != null && repository.canUninstall(app)
            // Loading is quick, but the user may have moved on.
            if (screen == heldOn && drag.dragged == null) {
                appMenu = AppMenuState(app, held.source, shortcuts, canUninstall, position)
            }
        }
    }

    fun closeAppMenu() {
        appMenu = null
    }

    /** Opens the widget picker, to add a widget to the page that the menu was opened on. */
    fun openWidgets() = show(Screen.WIDGETS)

    fun openSettings() {
        settingsPage = SettingsPage.MAIN
        show(Screen.SETTINGS)
    }

    fun openFolder(folder: HomeItem) {
        openFolderId = folder.id
    }

    fun onBack() {
        val parent = settingsPage.parent
        when {
            screen == Screen.SETTINGS && parent != null -> settingsPage = parent
            shownDrawerFolder != null -> closeDrawerFolder()
            else -> showHome()
        }
    }

    /** Closes whatever is in front of the plain home screen. */
    fun showHome() = show(Screen.HOME)

    private fun show(next: Screen) {
        awaitingUnlock = false
        stopResizing()
        closeMenu()
        closeAppMenu()
        closeDrawerFolder()
        addingToFolder = null
        openFolderId = null
        if (editedGrid != grid) {
            changeSettings(settings.copy(grid = editedGrid))
            layout?.let { update(it.fitTo(grid)) }
        }
        gridEdit = null
        screen = next
    }

    fun changeSettings(changed: LauncherSettings) {
        val newPack = changed.iconPack != settings.iconPack
        settings = changed
        repository.themedIcons = changed.themedIcons
        settingsRepository.save(changed)
        if (newPack) viewModelScope.launch { reloadIconPack() }
    }

    fun toggleDock() = changeSettings(settings.copy(showDock = !settings.showDock))

    /** Returns false if the file could not be written. */
    suspend fun backUpTo(file: Uri): Boolean {
        val items = layout ?: return false
        val json = Backup(settings, items).toJson()
        return withContext(Dispatchers.IO) {
            try {
                val stream = getApplication<Application>().contentResolver.openOutputStream(file, "wt")
                stream?.use { it.write(json.toByteArray()) } != null
            } catch (e: IOException) {
                Log.w(TAG, "Cannot write backup", e)
                false
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot write backup", e)
                false
            }
        }
    }

    /** Returns how many items had to be left out, or null if the file is not a valid backup. */
    suspend fun restoreFrom(file: Uri): Int? {
        val (backup, usable) = withContext(Dispatchers.IO) {
            try {
                val stream = getApplication<Application>().contentResolver.openInputStream(file)
                val bytes = stream?.use { it.readAtMost(MAX_BACKUP_BYTES) }
                    ?: throw InvalidBackupException("Missing or too large")
                val backup = parseBackup(bytes.decodeToString())
                backup to backup.items.filter(::isUsable)
            } catch (e: InvalidBackupException) {
                Log.w(TAG, "Cannot restore backup", e)
                null
            } catch (e: IOException) {
                Log.w(TAG, "Cannot read backup", e)
                null
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot read backup", e)
                null
            }
        } ?: return null
        showHome()
        changeSettings(backup.settings.copy(showHint = settings.showHint))
        update(usable.map(::replaceSettingsIcon).tidyFolders().fitTo(grid))
        return backup.items.size - usable.size
    }

    /** The settings used to have an icon of their own. Now the launcher's icon opens them. */
    private fun replaceSettingsIcon(item: HomeItem): HomeItem =
        if (item.className == OLD_SETTINGS_ICON) {
            item.copy(className = MainActivity::class.java.name)
        } else {
            item
        }

    /** A widget only works if it is still bound to this launcher, under the same id. */
    private fun isUsable(item: HomeItem): Boolean = when {
        item.isFolder -> true
        repository.isPrivate(item.userSerial) -> false
        item.widgetId != null -> widgets.info(item.widgetId)?.provider ==
            ComponentName(item.packageName, item.className)
        else -> repository.isInstalled(item.packageName, item.userSerial)
    }

    /** Also picks up that the icon pack was updated or uninstalled. */
    private suspend fun reloadIconPack() {
        val wanted = settings.iconPack
        val current = repository.iconPack
        val pack = wanted?.let {
            withContext(Dispatchers.IO) { IconPack.load(getApplication(), it, current) }
        }
        // The user may have picked another one while this was loading.
        if (wanted == settings.iconPack) repository.iconPack = pack
    }

    fun onHomePressed() {
        drag.end()
        val nothingOpen = screen == Screen.HOME && resizing == null && openFolder == null &&
            menuPosition == null && appMenu == null
        if (nothingOpen) requestedPage = 0
        showHome()
    }

    fun onPageShown() {
        requestedPage = null
    }

    // Apps of the Private Space never get here: their cells offer neither this nor dragging.

    /** Returns false if there is no free cell on that page. */
    fun addToHome(app: AppEntry, at: Place): Boolean {
        val current = layout ?: return false
        update(current.add(app, at, grid) ?: return false)
        return true
    }

    fun addToHome(app: AppEntry) {
        layout?.let { update(it.addAnywhere(app, grid)) }
    }

    fun moveItem(item: HomeItem, to: Place) {
        layout?.let { update(it.move(item.id, to, grid)) }
    }

    /** The app or folder that [dragged] would be combined with at [target], if any. */
    fun folderPartner(dragged: Dragged, target: DropTarget.Cell): HomeItem? {
        if (!target.onIcon || dragged.source?.isApp == false) return null
        return layout?.itemAt(target.place)
            ?.takeIf { !it.isWidget && it.id != dragged.source?.id }
    }

    fun putInFolder(partner: HomeItem, dragged: Dragged) {
        val items = layout ?: return
        val added = dragged.source ?: dragged.app?.let(items::newItem) ?: return
        update(items.putInFolder(partner.id, added))
    }

    fun moveInFolder(item: HomeItem, position: Int) {
        layout?.let { update(it.moveInFolder(item.id, position)) }
    }

    fun renameFolder(folder: HomeItem, name: String) {
        layout?.let { items ->
            update(items.map { if (it.id == folder.id) it.copy(folderName = name) else it })
        }
    }

    fun removeItem(item: HomeItem) {
        layout?.let { items -> update(items.filter { it.id != item.id }) }
    }

    fun widgetSpan(info: AppWidgetProviderInfo): Span = info.defaultSpan(cellSize, grid)

    fun beginAddingWidget(info: AppWidgetProviderInfo): PendingWidget {
        cancelAddingWidget()
        return PendingWidget(widgets.allocateId(), info, widgetSpan(info), widgetPage)
            .also { pendingWidget = it }
    }

    fun cancelAddingWidget() {
        pendingWidget?.let { widgets.release(it.id) }
        pendingWidget = null
    }

    fun finishAddingWidget() {
        val widget = pendingWidget ?: return
        val current = layout ?: return
        pendingWidget = null
        val provider = widget.info.provider
        val items = current.addWidget(
            widget.id, provider.packageName, provider.className, widgets.userSerial(widget.info),
            widget.span, widget.page, grid,
        )
        update(items)
        requestedPage = items.last().place.page
        showHome()
    }

    /** Shows resize handles, if the widget can be resized at all. */
    fun startResizing(item: HomeItem) {
        val info = item.widgetId?.let(widgets::info) ?: return
        if (info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE) resizingId = item.id
    }

    fun stopResizing() {
        resizingId = null
    }

    fun resize(item: HomeItem, edge: Edge, line: Int) {
        val info = item.widgetId?.let(widgets::info) ?: return
        layout?.let { update(it.resize(item.id, edge, line, info.smallestSpan(cellSize, grid), grid)) }
    }

    private suspend fun removeUninstalled() {
        val known = appsByKey.orEmpty()
        val missing = layout.orEmpty().filter { !it.isFolder && it.appKey !in known }
        if (missing.isEmpty()) return
        val gone = withContext(Dispatchers.IO) {
            missing.filterNot {
                it.widgetId?.let(widgets::info) != null ||
                    repository.isInstalled(it.packageName, it.userSerial)
            }
        }.mapTo(HashSet()) { it.id }
        // Read the layout again: it may have been edited in the meantime.
        if (gone.isNotEmpty()) layout?.let { items -> update(items.filter { it.id !in gone }) }
    }

    private fun update(changed: List<HomeItem>) {
        val items = changed.tidyFolders()
        if (items == layout) return
        val kept = items.mapNotNullTo(HashSet()) { it.widgetId }
        layout.orEmpty().mapNotNull { it.widgetId }.filter { it !in kept }.forEach(widgets::release)
        layout = items
        layoutRepository.save(items)
    }

    private companion object {
        const val TAG = "LauncherViewModel"
        const val OLD_SETTINGS_ICON = "com.faidworks.launcher.SettingsAlias"
        const val MAX_BACKUP_BYTES = 2 * 1024 * 1024
    }
}

/** Reads everything, or returns null if there is more than [limit]. */
private fun InputStream.readAtMost(limit: Int): ByteArray? {
    val buffer = ByteArray(limit + 1)
    var size = 0
    while (size < buffer.size) {
        val count = read(buffer, size, buffer.size - size)
        if (count < 0) return buffer.copyOf(size)
        size += count
    }
    return null
}

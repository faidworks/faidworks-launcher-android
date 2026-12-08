package com.faidworks.launcher

import android.app.Application
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.searchApps
import com.faidworks.launcher.layout.Edge
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.Place
import com.faidworks.launcher.layout.Span
import com.faidworks.launcher.layout.add
import com.faidworks.launcher.layout.addAnywhere
import com.faidworks.launcher.layout.addWidget
import com.faidworks.launcher.layout.move
import com.faidworks.launcher.layout.resize
import com.faidworks.launcher.ui.DragState
import com.faidworks.launcher.widgets.defaultSpan
import com.faidworks.launcher.widgets.smallestSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, DRAWER, WIDGETS }

/** A widget that has an id, but still needs the user's permission or setup. */
class PendingWidget(val id: Int, val info: AppWidgetProviderInfo, val span: Span, val page: Int)

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val layoutRepository = (application as LauncherApp).layout
    val repository = (application as LauncherApp).apps
    val widgets = (application as LauncherApp).widgets

    /** Null until the first load finishes. */
    private var apps by mutableStateOf<List<AppEntry>?>(null)

    /** Null until the first load finishes. */
    val appsByKey: Map<String, AppEntry>? by derivedStateOf { apps?.associateBy { it.key } }

    var query by mutableStateOf("")
    val results: List<AppEntry>? by derivedStateOf { apps?.let { searchApps(it, query) } }

    val grid = GridSpec()

    /** Null until loaded. From then on this is the truth and the database follows it. */
    var layout by mutableStateOf<List<HomeItem>?>(null)
        private set

    val drag = DragState()

    private val cellSize: Size
        get() = drag.gridBounds.run { Size(width / grid.columns, height / grid.rows) }

    var screen by mutableStateOf(Screen.HOME)
        private set

    /** True if the drawer was opened to search, so the keyboard should show at once. */
    var focusSearch by mutableStateOf(false)
        private set

    /** A home screen page to scroll to. */
    var requestedPage by mutableStateOf<Int?>(null)
        private set

    private var resizingId by mutableStateOf<Long?>(null)

    /** The widget that shows resize handles, if any. */
    val resizing: HomeItem? get() = resizingId?.let { id -> layout?.find { it.id == id } }

    private var widgetPage = 0
    var pendingWidget: PendingWidget? = null
        private set

    init {
        viewModelScope.launch {
            val loaded = layoutRepository.load()
            widgets.releaseAllExcept(loaded.mapNotNullTo(HashSet()) { it.widgetId })
            layout = loaded
            repository.apps.collect {
                apps = it
                removeUninstalled()
            }
        }
    }

    fun openDrawer(search: Boolean) {
        query = ""
        focusSearch = search
        show(Screen.DRAWER)
    }

    /** Opens the widget picker, to add a widget to [page]. */
    fun openWidgets(page: Int) {
        widgetPage = page
        show(Screen.WIDGETS)
    }

    /** Closes whatever is in front of the plain home screen. */
    fun showHome() = show(Screen.HOME)

    private fun show(next: Screen) {
        stopResizing()
        screen = next
    }

    fun onHomePressed() {
        drag.end()
        if (screen == Screen.HOME && resizingId == null) requestedPage = 0
        showHome()
    }

    fun onPageShown() {
        requestedPage = null
    }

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
        val missing = layout.orEmpty().filter { it.appKey !in known }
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

    private fun update(items: List<HomeItem>) {
        if (items == layout) return
        val kept = items.mapNotNullTo(HashSet()) { it.widgetId }
        layout.orEmpty().mapNotNull { it.widgetId }.filter { it !in kept }.forEach(widgets::release)
        layout = items
        layoutRepository.save(items)
    }
}

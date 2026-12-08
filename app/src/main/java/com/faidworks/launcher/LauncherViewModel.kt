package com.faidworks.launcher

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.searchApps
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.Place
import com.faidworks.launcher.layout.add
import com.faidworks.launcher.layout.addAnywhere
import com.faidworks.launcher.layout.move
import com.faidworks.launcher.ui.DragState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val layoutRepository = (application as LauncherApp).layout
    val repository = (application as LauncherApp).apps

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

    var drawerOpen by mutableStateOf(false)
        private set

    /** True if the drawer was opened to search, so the keyboard should show at once. */
    var focusSearch by mutableStateOf(false)
        private set

    /** Goes up each time the home screen should return to its first page. */
    var firstPageRequests by mutableIntStateOf(0)
        private set

    init {
        viewModelScope.launch {
            layout = layoutRepository.load()
            repository.apps.collect {
                apps = it
                removeUninstalled()
            }
        }
    }

    fun openDrawer(search: Boolean) {
        query = ""
        focusSearch = search
        drawerOpen = true
    }

    fun closeDrawer() {
        drawerOpen = false
    }

    fun onHomePressed() {
        drag.end()
        if (drawerOpen) closeDrawer() else firstPageRequests++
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
        layout?.let { update(it.move(item.id, to)) }
    }

    fun removeItem(item: HomeItem) {
        layout?.let { items -> update(items.filter { it.id != item.id }) }
    }

    private suspend fun removeUninstalled() {
        val known = appsByKey.orEmpty()
        val missing = layout.orEmpty().filter { it.appKey !in known }
        if (missing.isEmpty()) return
        val gone = withContext(Dispatchers.IO) {
            missing.filterNot { repository.isInstalled(it.packageName, it.userSerial) }
        }.mapTo(HashSet()) { it.id }
        // Read the layout again: it may have been edited in the meantime.
        if (gone.isNotEmpty()) layout?.let { items -> update(items.filter { it.id !in gone }) }
    }

    private fun update(items: List<HomeItem>) {
        if (items == layout) return
        layout = items
        layoutRepository.save(items)
    }
}

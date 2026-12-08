package com.faidworks.launcher.backup

import com.faidworks.launcher.drawer.DrawerFolder
import com.faidworks.launcher.gestures.Gesture
import com.faidworks.launcher.gestures.GestureAction
import com.faidworks.launcher.layout.Container
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.Place
import com.faidworks.launcher.settings.HapticEvent
import com.faidworks.launcher.settings.LauncherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private val settings = LauncherSettings(
        grid = GridSpec(5, 6, 3),
        iconPercent = 120,
        dockIconPercent = 60,
        drawerIconPercent = 160,
        showLabels = false,
        showDock = false,
        iconPack = "com.pack",
        themedIcons = true,
        gestures = mapOf(
            Gesture.SWIPE_UP to GestureAction.SEARCH,
            Gesture.SWIPE_DOWN to GestureAction.NONE,
            Gesture.DOUBLE_TAP to GestureAction.LOCK_SCREEN,
        ),
        haptics = setOf(HapticEvent.TAP),
        hiddenApps = setOf("a/b#0", "c/d#10"),
        searchHidden = true,
        drawerFolders = listOf(DrawerFolder(2, "Games", setOf("e/f#0", "g/h#10")), DrawerFolder(1, "", setOf("i/j#0"))),
        foldersFirst = false,
        workTab = false,
        homeSearch = false,
        drawerSearch = false,
        pullToSearch = true,
        drawerLabels = false,
        drawerColumns = 6,
        drawerRows = 7,
        dockSpacing = -10,
        drawerSpacing = 40,
    )
    private val items = listOf(
        HomeItem(1, "app", "Main", 0, Place(Container.DOCK, 0, 2, 0)),
        HomeItem(2, "w", "Widget", 10, Place(Container.HOME, 1, 0, 3), 42, 3, 2),
        HomeItem(3, "", "", 0, Place(Container.HOME, 0, 1, 1), folderName = ""),
        HomeItem(4, "x", "Main", 0, Place(Container.FOLDER, 3, 0, 0)),
        HomeItem(5, "y", "Main", 0, Place(Container.FOLDER, 3, 1, 0)),
    )

    @Test
    fun survivesRoundTrip() {
        val backup = Backup(settings, items)
        assertEquals(backup, parseBackup(backup.toJson()))
        val default = Backup(LauncherSettings(), emptyList())
        assertEquals(default, parseBackup(default.toJson()))
    }

    @Test
    fun bringsSettingsIntoRange() {
        val outside = settings.copy(
            grid = GridSpec(99, 0, 99), iconPercent = 900, drawerColumns = 0, drawerRows = 99,
            dockSpacing = -500, drawerSpacing = 500,
        )
        val json = Backup(outside, items).toJson()
        val result = parseBackup(json).settings
        assertEquals(GridSpec(8, 3, 8), result.grid)
        assertEquals(130, result.iconPercent)
        assertEquals(3, result.drawerColumns)
        assertEquals(10, result.drawerRows)
        assertEquals(-20, result.dockSpacing)
        assertEquals(100, result.drawerSpacing)
    }

    @Test
    fun usesOneIconSizeFromOlderBackups() {
        val json = Backup(settings, items).toJson().lines()
            .filterNot { "dockIconPercent" in it || "drawerIconPercent" in it }
        val result = parseBackup(json.joinToString("\n")).settings
        assertEquals(120, result.dockIconPercent)
        assertEquals(120, result.drawerIconPercent)
    }

    @Test
    fun rejectsOtherFiles() {
        val valid = Backup(settings, items).toJson()
        listOf(
            "", "hello", "[]", "{}",
            valid.dropLast(20),
            valid.replace("\"version\": 1", "\"version\": 2"),
        ).forEach { assertInvalid(it) }
    }

    @Test
    fun rejectsImpossibleItems() {
        fun with(item: HomeItem) = Backup(settings, listOf(items[0], item)).toJson()
        assertInvalid(with(items[0]))
        assertInvalid(with(items[1].copy(columnSpan = 1_000_000)))
        assertInvalid(with(items[1].copy(rowSpan = 0)))
        assertInvalid(with(items[1].copy(place = Place(Container.HOME, -1, 0, 0))))
        assertInvalid(with(items[1].copy(place = Place(Container.DOCK, 0, 0, 0))))
        assertInvalid(with(items[2].copy(place = Place(Container.FOLDER, 3, 0, 0))))
    }

    private fun assertInvalid(text: String) {
        assertThrows(InvalidBackupException::class.java) { parseBackup(text) }
    }
}

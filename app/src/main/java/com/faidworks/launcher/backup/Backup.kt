package com.faidworks.launcher.backup

import com.faidworks.launcher.drawer.parseDrawerFolders
import com.faidworks.launcher.drawer.toJson
import com.faidworks.launcher.gestures.GestureAction
import com.faidworks.launcher.layout.Container
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.HomeItem
import com.faidworks.launcher.layout.Place
import com.faidworks.launcher.settings.HapticEvent
import com.faidworks.launcher.settings.LauncherSettings
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Backup(val settings: LauncherSettings, val items: List<HomeItem>)

class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

private const val FORMAT = "faidworks-launcher-backup"
private const val VERSION = 1
private val Coordinates = 0..100
private val Spans = 1..100
private val Ids = 1L..Int.MAX_VALUE.toLong()
private const val MAX_ITEMS = 2000

fun Backup.toJson(): String {
    val gestures = JSONObject()
    settings.gestures.forEach { (gesture, action) -> gestures.put(gesture.name, action.name) }
    val settingsJson = JSONObject()
        .put("columns", settings.grid.columns)
        .put("rows", settings.grid.rows)
        .put("dockColumns", settings.grid.dockColumns)
        .put("iconPercent", settings.iconPercent)
        .put("dockIconPercent", settings.dockIconPercent)
        .put("drawerIconPercent", settings.drawerIconPercent)
        .put("showLabels", settings.showLabels)
        .put("showDock", settings.showDock)
        .putOpt("iconPack", settings.iconPack)
        .put("themedIcons", settings.themedIcons)
        .put("gestures", gestures)
        .put("searchHidden", settings.searchHidden)
        .put("foldersFirst", settings.foldersFirst)
        .put("workTab", settings.workTab)
        .put("homeSearch", settings.homeSearch)
        .put("drawerSearch", settings.drawerSearch)
        .put("pullToSearch", settings.pullToSearch)
        .put("drawerLabels", settings.drawerLabels)
        .putOpt("drawerColumns", settings.drawerColumns)
        .putOpt("drawerRows", settings.drawerRows)
        .putOpt("dockSpacing", settings.dockSpacing)
        .putOpt("drawerSpacing", settings.drawerSpacing)
        .put("haptics", JSONArray(settings.haptics.map { it.name }))
        .put("hiddenApps", JSONArray(settings.hiddenApps.sorted()))
        .put("drawerFolders", settings.drawerFolders.toJson())
    val itemsJson = JSONArray()
    items.forEach {
        itemsJson.put(
            JSONObject()
                .put("id", it.id)
                .put("package", it.packageName)
                .put("class", it.className)
                .put("user", it.userSerial)
                .put("container", it.place.container.name)
                .put("page", it.place.page)
                .put("column", it.place.column)
                .put("row", it.place.row)
                .put("columnSpan", it.columnSpan)
                .put("rowSpan", it.rowSpan)
                .putOpt("widgetId", it.widgetId)
                .putOpt("folderName", it.folderName),
        )
    }
    return JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put("settings", settingsJson)
        .put("items", itemsJson)
        .toString(2)
}

/**
 * Reads a backup. The file may come from anywhere, so every value is checked. Items may still
 * overlap or lie outside the grid, which fitTo and tidyFolders sort out.
 */
fun parseBackup(text: String): Backup = try {
    val json = JSONObject(text)
    if (json.optString("format") != FORMAT) throw InvalidBackupException("Not a launcher backup")
    if (json.getInt("version") !in 1..VERSION) throw InvalidBackupException("Newer version")
    val items = json.getJSONArray("items").objects().map(::parseItem)
    check(items.size <= MAX_ITEMS, "too many items")
    check(items.distinctBy { it.id }.size == items.size, "duplicate id")
    Backup(parseSettings(json.getJSONObject("settings")), items)
} catch (e: JSONException) {
    throw InvalidBackupException("Malformed file", e)
}

private fun parseSettings(json: JSONObject): LauncherSettings {
    val default = LauncherSettings()
    val gestures = json.optJSONObject("gestures") ?: JSONObject()
    val hidden = json.optJSONArray("hiddenApps") ?: JSONArray()
    val haptics = json.optJSONArray("haptics")
    val iconPercent = json.optInt("iconPercent", default.iconPercent)
    return LauncherSettings(
        grid = GridSpec(json.getInt("columns"), json.getInt("rows"), json.getInt("dockColumns")),
        iconPercent = iconPercent,
        // Older backups have one size for all icons.
        dockIconPercent = json.optInt("dockIconPercent", iconPercent),
        drawerIconPercent = json.optInt("drawerIconPercent", iconPercent),
        showLabels = json.optBoolean("showLabels", default.showLabels),
        showDock = json.optBoolean("showDock", default.showDock),
        iconPack = json.optString("iconPack").ifEmpty { null },
        themedIcons = json.optBoolean("themedIcons", default.themedIcons),
        gestures = default.gestures.mapValues { (gesture, fallback) ->
            GestureAction.named(gestures.optString(gesture.name)) ?: fallback
        },
        haptics = haptics?.let { names -> HapticEvent.named(List(names.length()) { names.getString(it) }) }
            ?: default.haptics,
        hiddenApps = List(hidden.length()) { hidden.getString(it) }.toSet(),
        searchHidden = json.optBoolean("searchHidden", default.searchHidden),
        drawerFolders = json.optJSONArray("drawerFolders")?.let(::parseDrawerFolders).orEmpty(),
        foldersFirst = json.optBoolean("foldersFirst", default.foldersFirst),
        workTab = json.optBoolean("workTab", default.workTab),
        homeSearch = json.optBoolean("homeSearch", default.homeSearch),
        drawerSearch = json.optBoolean("drawerSearch", default.drawerSearch),
        pullToSearch = json.optBoolean("pullToSearch", default.pullToSearch),
        drawerLabels = json.optBoolean("drawerLabels", default.drawerLabels),
        drawerColumns = json.intOrNull("drawerColumns"),
        drawerRows = json.intOrNull("drawerRows"),
        dockSpacing = json.intOrNull("dockSpacing"),
        drawerSpacing = json.intOrNull("drawerSpacing"),
    ).coerced()
}

private fun JSONObject.intOrNull(key: String): Int? = if (has(key)) getInt(key) else null

private fun parseItem(json: JSONObject): HomeItem {
    val item = HomeItem(
        id = json.getLong("id"),
        packageName = json.getString("package"),
        className = json.getString("class"),
        userSerial = json.getLong("user"),
        place = Place(
            container = Container.entries.find { it.name == json.getString("container") }
                ?: throw InvalidBackupException("Unknown container"),
            page = json.getInt("page"),
            column = json.getInt("column"),
            row = json.getInt("row"),
        ),
        widgetId = if (json.has("widgetId")) json.getInt("widgetId") else null,
        columnSpan = json.getInt("columnSpan"),
        rowSpan = json.getInt("rowSpan"),
        folderName = if (json.has("folderName")) json.getString("folderName") else null,
    )
    val place = item.place
    check(item.id in Ids, "id")
    check(item.columnSpan in Spans && item.rowSpan in Spans, "span")
    check(item.isWidget || item.columnSpan == 1 && item.rowSpan == 1, "span of icon")
    check(!(item.isWidget && item.isFolder), "kind")
    when (place.container) {
        Container.HOME ->
            check(place.page in Coordinates && place.column in Coordinates && place.row in Coordinates, "place")
        Container.DOCK ->
            check(place.page == 0 && place.column in Coordinates && place.row == 0 && !item.isWidget, "dock")
        Container.FOLDER ->
            check(place.page > 0 && place.column in 0..MAX_ITEMS && place.row == 0 && item.isApp, "folder")
    }
    return item
}

private fun check(valid: Boolean, what: String) {
    if (!valid) throw InvalidBackupException("Invalid item: $what")
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

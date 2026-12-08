package com.faidworks.launcher.drawer

import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.Profile
import java.text.Collator
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * A folder in the app drawer. [apps] holds app keys. Those of uninstalled apps stay, so that an app
 * is back in its folder if it is installed again.
 */
data class DrawerFolder(val id: Int, val name: String, val apps: Set<String>)

/** A folder with those of its apps that can show right now, of which there is at least one. */
data class ShownFolder(val folder: DrawerFolder, val apps: List<AppEntry>)

// Every function below that returns folders keeps each app in at most one, and no folder empty.

fun List<DrawerFolder>.withApp(key: String, folderId: Int): List<DrawerFolder> {
    if (none { it.id == folderId }) return this
    return map { if (it.id == folderId) it.copy(apps = it.apps + key) else it.copy(apps = it.apps - key) }
        .filter { it.apps.isNotEmpty() }
}

fun List<DrawerFolder>.withNewFolder(name: String, key: String): List<DrawerFolder> =
    withoutApp(key) + DrawerFolder((maxOfOrNull { it.id } ?: 0) + 1, name, setOf(key))

fun List<DrawerFolder>.withoutApp(key: String): List<DrawerFolder> =
    map { it.copy(apps = it.apps - key) }.filter { it.apps.isNotEmpty() }

/** For folders from outside, which may break the rules. */
fun List<DrawerFolder>.cleaned(): List<DrawerFolder> {
    val seen = HashSet<String>()
    return distinctBy { it.id }
        .map { folder -> folder.copy(apps = folder.apps.filterTo(LinkedHashSet(), seen::add)) }
        .filter { it.apps.isNotEmpty() }
}

/**
 * The folders that have any of [apps], by name. Private apps are never in one: the folders are
 * stored and backed up, which would give those apps away.
 */
fun List<DrawerFolder>.shownWith(apps: List<AppEntry>): List<ShownFolder> {
    val collator = Collator.getInstance()
    return map { folder ->
        ShownFolder(folder, apps.filter { it.profile != Profile.PRIVATE && it.key in folder.apps })
    }
        .filter { it.apps.isNotEmpty() }
        .sortedWith { a, b -> collator.compare(a.folder.name, b.folder.name) }
}

fun List<DrawerFolder>.toJson(): JSONArray = JSONArray().also { array ->
    forEach {
        array.put(
            JSONObject().put("id", it.id).put("name", it.name).put("apps", JSONArray(it.apps.toList())),
        )
    }
}

@Throws(JSONException::class)
fun parseDrawerFolders(json: JSONArray): List<DrawerFolder> = List(json.length()) { i ->
    val folder = json.getJSONObject(i)
    val apps = folder.getJSONArray("apps")
    DrawerFolder(
        id = folder.getInt("id"),
        name = folder.getString("name"),
        apps = List(apps.length()) { apps.getString(it) }.toSet(),
    )
}

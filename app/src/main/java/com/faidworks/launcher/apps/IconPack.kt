package com.faidworks.launcher.apps

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.Xml
import androidx.core.content.res.ResourcesCompat
import java.io.IOException
import java.text.Collator
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

data class IconPackChoice(val packageName: String, val label: String)

/**
 * An installed icon pack in the format that most launchers share: a file called appfilter.xml maps
 * app activities to drawables. Apps it does not list keep their own icon.
 */
class IconPack private constructor(
    val packageName: String,
    private val updatedAt: Long,
    private val resources: Resources,
    private val drawables: Map<String, String>,
) {
    /** Differs between versions of the same pack. */
    val id: String get() = "$packageName@$updatedAt"

    // Icon packs refer to their drawables by name, so there is no other way to look them up.
    @SuppressLint("DiscouragedApi")
    fun icon(packageName: String, className: String): Drawable? {
        val name = drawables["$packageName/$className"] ?: return null
        val drawableId = resources.getIdentifier(name, "drawable", this.packageName)
        if (drawableId == 0) return null
        return try {
            ResourcesCompat.getDrawable(resources, drawableId, null)
        } catch (e: Resources.NotFoundException) {
            Log.w(TAG, "Broken drawable $name in ${this.packageName}", e)
            null
        }
    }

    companion object {
        private const val TAG = "IconPack"
        private val themeActions = listOf(
            "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme",
        )

        fun installed(context: Context): List<IconPackChoice> {
            val packageManager = context.packageManager
            val collator = Collator.getInstance()
            return themeActions
                .flatMap { packageManager.queryIntentActivities(Intent(it), 0) }
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .map { IconPackChoice(it.packageName, it.loadLabel(packageManager).toString()) }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
        }

        /** Returns [current] if it is still up to date, or null if there is no such pack. */
        fun load(context: Context, packageName: String, current: IconPack?): IconPack? = try {
            val packageManager = context.packageManager
            val updatedAt = packageManager.getPackageInfo(packageName, 0).lastUpdateTime
            if (current?.packageName == packageName && current.updatedAt == updatedAt) {
                current
            } else {
                val resources = packageManager.getResourcesForApplication(packageName)
                IconPack(packageName, updatedAt, resources, readAppFilter(resources, packageName))
            }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

        @SuppressLint("DiscouragedApi")
        private fun readAppFilter(resources: Resources, packageName: String): Map<String, String> {
            val xmlId = resources.getIdentifier("appfilter", "xml", packageName)
            if (xmlId != 0) return resources.getXml(xmlId).use(::parseAppFilter)
            return try {
                resources.assets.open("appfilter.xml").use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(stream, null)
                    parseAppFilter(parser)
                }
            } catch (e: IOException) {
                Log.w(TAG, "No appfilter.xml in $packageName", e)
                emptyMap()
            }
        }
    }
}

private val componentPattern = Regex("""ComponentInfo\{\s*([^/\s]+)/([^}\s]+)\s*\}""")

/** Maps "package/class" to drawable names. Keeps what was read so far if the file is malformed. */
internal fun parseAppFilter(parser: XmlPullParser): Map<String, String> {
    val drawables = HashMap<String, String>()
    try {
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "item") continue
            val drawable = parser.getAttributeValue(null, "drawable") ?: continue
            val component = parser.getAttributeValue(null, "component") ?: continue
            val (packageName, className) =
                componentPattern.matchEntire(component.trim())?.destructured ?: continue
            val fullName = if (className.startsWith(".")) packageName + className else className
            drawables.putIfAbsent("$packageName/$fullName", drawable)
        }
    } catch (_: XmlPullParserException) {
        // Hand-written files with mistakes are common among icon packs.
    } catch (_: IOException) {
    }
    return drawables
}

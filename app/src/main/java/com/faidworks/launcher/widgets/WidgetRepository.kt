package com.faidworks.launcher.widgets

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.faidworks.launcher.apps.Profile
import com.faidworks.launcher.apps.kindOf
import com.faidworks.launcher.layout.GridSpec
import com.faidworks.launcher.layout.Span
import java.text.Collator
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class WidgetChoice(val info: AppWidgetProviderInfo, val label: String)

/** The widgets of one app in one profile. */
data class WidgetGroup(val key: String, val appLabel: String, val widgets: List<WidgetChoice>)

/** Wraps the system's widget service. Widget ids belong to the host and must be given back. */
class WidgetRepository(private val context: Context) {
    private val manager = AppWidgetManager.getInstance(context)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    /** Goes up when [info] may return something new for an existing widget. */
    var providersVersion by mutableIntStateOf(0)
        private set

    private val host = object : AppWidgetHost(context, HOST_ID) {
        override fun onProvidersChanged() {
            providersVersion++
        }

        override fun onProviderChanged(appWidgetId: Int, appWidget: AppWidgetProviderInfo) {
            super.onProviderChanged(appWidgetId, appWidget)
            providersVersion++
        }
    }

    fun startListening() {
        try {
            host.startListening()
        } catch (e: RuntimeException) {
            // Too much pending widget data for one transaction. Stale widgets beat a crash loop.
            Log.w(TAG, "Cannot listen for widget updates", e)
        }
    }

    fun stopListening() = host.stopListening()

    /** Null if the widget's app is gone or currently unavailable. */
    fun info(widgetId: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(widgetId)

    fun createView(context: Context, widgetId: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
        host.createView(context, widgetId, info)

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun release(widgetId: Int) = host.deleteAppWidgetId(widgetId)

    /** Gives back ids that were allocated but never made it to the home screen. */
    fun releaseAllExcept(used: Set<Int>) {
        host.appWidgetIds.filter { it !in used }.forEach(::release)
    }

    /** Returns false if the user has to allow it first, through [bindIntent]. */
    fun bind(widgetId: Int, info: AppWidgetProviderInfo): Boolean =
        manager.bindAppWidgetIdIfAllowed(widgetId, info.profile, info.provider, null)

    fun bindIntent(widgetId: Int, info: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)

    fun needsSetup(info: AppWidgetProviderInfo): Boolean {
        if (info.configure == null) return false
        val optional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            info.has(AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) &&
            info.has(AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE)
        return !optional
    }

    /** Opens the widget's own setup screen. The result arrives in Activity.onActivityResult. */
    fun startSetup(activity: Activity, widgetId: Int, requestCode: Int): Boolean = try {
        host.startAppWidgetConfigureActivityForResult(
            activity, widgetId, 0, requestCode, backgroundStartOptions(),
        )
        true
    } catch (e: RuntimeException) {
        // ActivityNotFoundException or SecurityException, from a faulty widget.
        Log.w(TAG, "Cannot set up widget $widgetId", e)
        false
    }

    fun userSerial(info: AppWidgetProviderInfo): Long =
        userManager.getSerialNumberForUser(info.profile)

    suspend fun loadChoices(): List<WidgetGroup> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val collator = Collator.getInstance()
        launcherApps.profiles
            // On the home screen, these would also show while the Private Space is locked.
            .filter { launcherApps.kindOf(it) != Profile.PRIVATE }
            .flatMap { manager.getInstalledProvidersForProfile(it) }
            .filter { info ->
                info.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                    !info.has(AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER)
            }
            .groupBy { it.provider.packageName to it.profile }
            .map { (app, infos) ->
                val (packageName, user) = app
                val label = try {
                    launcherApps.getApplicationInfo(packageName, 0, user)
                        ?.loadLabel(packageManager)?.toString()
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
                WidgetGroup(
                    key = "$packageName#${userManager.getSerialNumberForUser(user)}",
                    appLabel = label ?: packageName,
                    widgets = infos
                        .map { WidgetChoice(it, it.loadLabel(packageManager).orEmpty()) }
                        .sortedWith { a, b -> collator.compare(a.label, b.label) },
                )
            }
            .sortedWith { a, b -> collator.compare(a.appLabel, b.appLabel) }
    }

    /** The widget's preview picture, or else its app icon. Scaled down to at most [maxPx]. */
    suspend fun loadPreview(info: AppWidgetProviderInfo, maxPx: Int): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val drawable = info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0)
                ?: return@withContext null
            val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxPx
            val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxPx
            val scale = minOf(1f, maxPx.toFloat() / maxOf(width, height))
            drawable.toBitmap(
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
            ).asImageBitmap()
        }

    private companion object {
        const val TAG = "WidgetRepository"
        const val HOST_ID = 1
    }
}

private fun AppWidgetProviderInfo.has(feature: Int) = widgetFeatures and feature != 0

/** The size the widget asks for. [cell] is in pixels, like the sizes in the provider info. */
fun AppWidgetProviderInfo.defaultSpan(cell: Size, grid: GridSpec): Span {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && targetCellWidth > 0 && targetCellHeight > 0) {
        return Span(
            targetCellWidth.coerceAtMost(grid.columns),
            targetCellHeight.coerceAtMost(grid.rows),
        )
    }
    return Span(
        cellsFor(minWidth, cell.width, grid.columns),
        cellsFor(minHeight, cell.height, grid.rows),
    )
}

/** The smallest size the widget can be given. */
fun AppWidgetProviderInfo.smallestSpan(cell: Size, grid: GridSpec) = Span(
    cellsFor(if (minResizeWidth > 0) minOf(minResizeWidth, minWidth) else minWidth, cell.width, grid.columns),
    cellsFor(if (minResizeHeight > 0) minOf(minResizeHeight, minHeight) else minHeight, cell.height, grid.rows),
)

internal fun cellsFor(size: Int, cell: Float, max: Int): Int =
    if (cell <= 0f) 1 else ceil(size / cell).toInt().coerceIn(1, max)

/** From Android 14 on, the sender must explicitly let a pending intent open a screen. */
internal fun backgroundStartOptions(): Bundle? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
    return ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
        )
        .toBundle()
}

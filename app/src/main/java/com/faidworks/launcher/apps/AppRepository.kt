package com.faidworks.launcher.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import java.text.Collator
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Reads and launches apps across the personal and work profiles. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    /** Replaces the icons of the apps it covers. Null for the apps' own icons. */
    var iconPack by mutableStateOf<IconPack?>(null)

    private val iconVersions = ConcurrentHashMap<String, Int>()
    private val icons = object : LruCache<String, ImageBitmap>(ICON_CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap) =
            (value.width * value.height * 4 / 1024).coerceAtLeast(1)
    }

    /** Emits the sorted app list now and again whenever apps, profiles or the locale change. */
    val apps: Flow<List<AppEntry>> = changes()
        .conflate()
        .map { loadApps() }
        .flowOn(Dispatchers.IO)

    private fun changes(): Flow<Unit> = callbackFlow {
        fun packagesChanged(vararg packages: String) {
            packages.forEach { iconVersions.merge(it, 1, Int::plus) }
            trySend(Unit)
        }

        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) =
                packagesChanged(packageName)

            override fun onPackageRemoved(packageName: String, user: UserHandle) =
                packagesChanged(packageName)

            override fun onPackageChanged(packageName: String, user: UserHandle) =
                packagesChanged(packageName)

            override fun onPackagesAvailable(
                packageNames: Array<out String>, user: UserHandle, replacing: Boolean,
            ) = packagesChanged(*packageNames)

            override fun onPackagesUnavailable(
                packageNames: Array<out String>, user: UserHandle, replacing: Boolean,
            ) = packagesChanged(*packageNames)

            override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) =
                packagesChanged(*packageNames)

            override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) =
                packagesChanged(*packageNames)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_LOCALE_CHANGED)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
        }

        // Register before the first load so that no change is missed in between.
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        ContextCompat.registerReceiver(
            context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        trySend(Unit)

        awaitClose {
            launcherApps.unregisterCallback(callback)
            context.unregisterReceiver(receiver)
        }
    }

    private fun loadApps(): List<AppEntry> {
        val collator = Collator.getInstance()
        return launcherApps.profiles
            .flatMap { user ->
                val serial = userManager.getSerialNumberForUser(user)
                val activities = try {
                    launcherApps.getActivityList(null, user)
                } catch (e: SecurityException) {
                    // The profile can be removed between listing and querying it.
                    Log.w(TAG, "Cannot read apps of profile $serial", e)
                    emptyList()
                }
                activities.map { info ->
                    AppEntry(
                        packageName = info.componentName.packageName,
                        className = info.componentName.className,
                        userSerial = serial,
                        label = info.label.toString(),
                        iconVersion = iconVersions[info.componentName.packageName] ?: 0,
                    )
                }
            }
            .filter { it.packageName != context.packageName }
            .sortedWith { a, b ->
                collator.compare(a.label, b.label).takeIf { it != 0 } ?: a.key.compareTo(b.key)
            }
    }

    fun cachedIcon(app: AppEntry, sizePx: Int): ImageBitmap? =
        icons.get(iconKey(app, sizePx, iconPack))

    /** Loads the icon, with a work badge where needed. Null if the app has just gone away. */
    suspend fun loadIcon(app: AppEntry, sizePx: Int): ImageBitmap? {
        val pack = iconPack
        val key = iconKey(app, sizePx, pack)
        return icons.get(key) ?: withContext(Dispatchers.IO) {
            try {
                val user = userManager.getUserForSerialNumber(app.userSerial)
                    ?: return@withContext null
                val drawable = pack?.icon(app.packageName, app.className)
                    ?.let { context.packageManager.getUserBadgedIcon(it, user) }
                    ?: launcherApps.resolveActivity(Intent().setComponent(app.component), user)
                        ?.getBadgedIcon(0)
                drawable?.toBitmap(sizePx, sizePx)?.asImageBitmap()?.also { icons.put(key, it) }
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot load icon for ${app.key}", e)
                null
            }
        }
    }

    /** Returns false if the app could not be started. */
    fun launch(app: AppEntry): Boolean {
        val user = userManager.getUserForSerialNumber(app.userSerial) ?: return false
        return try {
            launcherApps.startMainActivity(app.component, user, null, null)
            true
        } catch (e: RuntimeException) {
            // ActivityNotFoundException, or SecurityException for a non-exported activity.
            Log.w(TAG, "Cannot launch ${app.key}", e)
            false
        }
    }

    /**
     * False only if the package or its profile is really gone. Apps that are just disabled,
     * suspended or on unmounted storage still count as installed.
     */
    fun isInstalled(packageName: String, userSerial: Long): Boolean {
        val user = userManager.getUserForSerialNumber(userSerial) ?: return false
        return try {
            val info = launcherApps.getApplicationInfo(
                packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES, user,
            )
            info != null && info.flags and ApplicationInfo.FLAG_INSTALLED != 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot check $packageName in profile $userSerial", e)
            true
        }
    }

    private val AppEntry.component get() = ComponentName(packageName, className)

    private fun iconKey(app: AppEntry, sizePx: Int, pack: IconPack?) =
        "${app.key}@${app.iconVersion}@$sizePx@${pack?.id}"

    private companion object {
        const val TAG = "AppRepository"
        const val ICON_CACHE_KB = 32 * 1024
    }
}

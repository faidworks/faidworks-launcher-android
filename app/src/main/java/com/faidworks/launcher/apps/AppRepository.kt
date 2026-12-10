package com.faidworks.launcher.apps

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherUserInfo
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.res.Configuration
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import android.util.LruCache
import androidx.annotation.ChecksSdkIntAtLeast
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext

/** An action that an app offers from its icon, such as opening a new tab. */
class AppShortcut(val info: ShortcutInfo, val label: String, val icon: ImageBitmap?)

/** Reads and launches apps across all profiles. */
class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    /** Replaces the icons of the apps it covers. Null for the apps' own icons. */
    var iconPack by mutableStateOf<IconPack?>(null)

    /** Whether to show apps that support it in the colors of the wallpaper. */
    var themedIcons by mutableStateOf(false)

    private val iconVersions = ConcurrentHashMap<String, Int>()
    private val icons = object : LruCache<String, ImageBitmap>(iconCacheKb(context)) {
        override fun sizeOf(key: String, value: ImageBitmap) =
            (value.width * value.height * 4 / 1024).coerceAtLeast(1)
    }

    init {
        // Gives back the icons when the launcher is out of sight, as Google Play counts the memory
        // of apps in the background. Those on the home screen stay, as their cells hold them.
        context.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    icons.evictAll()
                } else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                    icons.trimToSize(icons.maxSize() / 2)
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) {}

            @Deprecated("Replaced by onTrimMemory")
            override fun onLowMemory() {
                icons.evictAll()
            }
        })
    }

    private val reloads = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits the sorted app list now and again whenever apps, profiles or the locale change. */
    val apps: Flow<List<AppEntry>> = merge(changes(), reloads)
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
            // For the Private Space. Older versions of Android never send these.
            addAction(Intent.ACTION_PROFILE_ADDED)
            addAction(Intent.ACTION_PROFILE_REMOVED)
            addAction(Intent.ACTION_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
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
                val profile = launcherApps.kindOf(user)
                if (profile == Profile.PRIVATE && userManager.isQuietModeEnabled(user)) return@flatMap emptyList()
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
                        profile = profile,
                    )
                }
            }
            // The launcher's own icon opens its settings, so copies in other profiles are no use.
            .filterNot { it.packageName == context.packageName && it.profile != Profile.PERSONAL }
            .sortedWith { a, b ->
                collator.compare(a.label, b.label).takeIf { it != 0 } ?: a.key.compareTo(b.key)
            }
    }

    private fun find(profile: Profile): UserHandle? =
        launcherApps.profiles.firstOrNull { launcherApps.kindOf(it) == profile }

    suspend fun profileStates(): ProfileStates = withContext(Dispatchers.IO) {
        ProfileStates(
            workOn = find(Profile.WORK)?.let { !userManager.isQuietModeEnabled(it) },
            privateSpace = find(Profile.PRIVATE)?.let {
                when {
                    !userManager.isQuietModeEnabled(it) -> PrivateSpace.UNLOCKED
                    hidesWhenLocked(it) -> PrivateSpace.HIDDEN
                    else -> PrivateSpace.LOCKED
                }
            },
        )
    }

    private fun hidesWhenLocked(privateUser: UserHandle): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
            launcherApps.getLauncherUserInfo(privateUser)?.userConfig
                ?.getBoolean(LauncherUserInfo.PRIVATE_SPACE_ENTRYPOINT_HIDDEN) == true

    /**
     * Turns the work profile on or off, or unlocks or locks the Private Space. Android may first
     * ask for the screen lock. Returns false if this is not allowed, as only the default launcher
     * may do it.
     */
    suspend fun switchProfile(profile: Profile, on: Boolean): Boolean = withContext(Dispatchers.IO) {
        val user = find(profile) ?: return@withContext false
        attempt("switch profile") { userManager.requestQuietModeEnabled(!on, user) }
    }

    /** Null if there is no such page. */
    fun privateSpaceSettings(): IntentSender? =
        if (HAS_PRIVATE_SPACE_SETTINGS) launcherApps.privateSpaceSettingsIntent else null

    fun isPrivate(userSerial: Long): Boolean =
        userManager.getUserForSerialNumber(userSerial)?.let(launcherApps::kindOf) == Profile.PRIVATE

    /** Loads the app list again, for changes that Android does not announce. */
    fun reload() {
        reloads.tryEmit(Unit)
    }

    /** Loads icons ahead of time, so that they are ready when the user scrolls to them. */
    suspend fun preloadIcons(apps: List<AppEntry>, sizePx: Int) {
        apps.forEach { loadIcon(it, sizePx) }
    }

    fun cachedIcon(app: AppEntry, sizePx: Int): ImageBitmap? =
        icons.get(iconKey(app, sizePx, iconPack, themeColors()))

    /** Loads the icon, with a work badge where needed. Null if the app has just gone away. */
    suspend fun loadIcon(app: AppEntry, sizePx: Int): ImageBitmap? {
        val pack = iconPack
        val colors = themeColors()
        val key = iconKey(app, sizePx, pack, colors)
        return icons.get(key) ?: withContext(Dispatchers.IO) {
            try {
                val user = userManager.getUserForSerialNumber(app.userSerial)
                    ?: return@withContext null
                val drawable = pack?.icon(app.packageName, app.className)
                    ?.let { context.packageManager.getUserBadgedIcon(it, user) }
                    ?: launcherApps.resolveActivity(Intent().setComponent(app.component), user)?.let { info ->
                        colors?.let { themed(info.getIcon(0), it) }
                            ?.let { context.packageManager.getUserBadgedIcon(it, user) }
                            ?: info.getBadgedIcon(0)
                    }
                drawable?.toBitmap(sizePx, sizePx)?.asImageBitmap()?.also {
                    // Uploads it to the GPU now instead of in the frame that first shows it.
                    it.prepareToDraw()
                    icons.put(key, it)
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot load icon for ${app.key}", e)
                null
            }
        }
    }

    private fun themeColors(): IconColors? =
        if (themedIcons && SUPPORTS_THEMED_ICONS) {
            // Those that Android uses in its dark theme, as this launcher is always dark.
            IconColors(
                background = context.getColor(android.R.color.system_accent2_800),
                foreground = context.getColor(android.R.color.system_accent1_200),
            )
        } else {
            null
        }

    /** Null if the app has no single-color version of its icon. */
    private fun themed(icon: Drawable?, colors: IconColors): Drawable? {
        if (!SUPPORTS_THEMED_ICONS) return null
        val shape = (icon as? AdaptiveIconDrawable)?.monochrome ?: return null
        val tinted = shape.mutate().apply { setTint(colors.foreground) }
        return AdaptiveIconDrawable(ColorDrawable(colors.background), tinted)
    }

    /** Returns false if the app could not be started. */
    fun launch(app: AppEntry): Boolean {
        val user = userManager.getUserForSerialNumber(app.userSerial) ?: return false
        return attempt("launch ${app.key}") {
            launcherApps.startMainActivity(app.component, user, null, null)
        }
    }

    /** The app's own shortcuts, in its order. Android only gives them to the default launcher. */
    suspend fun shortcuts(app: AppEntry, iconPx: Int): List<AppShortcut> =
        withContext(Dispatchers.IO) {
            val user = userManager.getUserForSerialNumber(app.userSerial)
                ?: return@withContext emptyList()
            val query = LauncherApps.ShortcutQuery()
                .setActivity(app.component)
                .setPackage(app.packageName)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC,
                )
            try {
                if (!launcherApps.hasShortcutHostPermission()) return@withContext emptyList()
                launcherApps.getShortcuts(query, user).orEmpty()
                    .filter { it.isEnabled }
                    .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
                    .take(MAX_SHORTCUTS)
                    .map {
                        val icon = launcherApps.getShortcutIconDrawable(it, 0)
                        AppShortcut(
                            info = it,
                            label = (it.shortLabel ?: it.longLabel ?: "").toString(),
                            icon = icon?.toBitmap(iconPx, iconPx)?.asImageBitmap(),
                        )
                    }
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot read shortcuts of ${app.key}", e)
                emptyList()
            } catch (e: IllegalStateException) {
                // The profile is locked.
                Log.w(TAG, "Cannot read shortcuts of ${app.key}", e)
                emptyList()
            }
        }

    /** Returns false if the shortcut could not be started. */
    fun launch(shortcut: AppShortcut): Boolean = attempt("launch shortcut ${shortcut.info.id}") {
        launcherApps.startShortcut(shortcut.info, null, null)
    }

    /** Returns false if the system has no such page. */
    fun openAppInfo(app: AppEntry): Boolean {
        val user = userManager.getUserForSerialNumber(app.userSerial) ?: return false
        return attempt("open info of ${app.key}") {
            launcherApps.startAppDetailsActivity(app.component, user, null, null)
        }
    }

    /** Apps that came with the device cannot be uninstalled. */
    fun canUninstall(app: AppEntry): Boolean {
        val user = userManager.getUserForSerialNumber(app.userSerial) ?: return false
        return try {
            val info = launcherApps.getApplicationInfo(app.packageName, 0, user)
            info != null && info.flags and ApplicationInfo.FLAG_SYSTEM == 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Opens the system's prompt, where the user confirms or cancels. */
    fun uninstallIntent(app: AppEntry): Intent =
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
            .putExtra(Intent.EXTRA_USER, userManager.getUserForSerialNumber(app.userSerial))

    private fun attempt(what: String, action: () -> Unit): Boolean = try {
        action()
        true
    } catch (e: RuntimeException) {
        // ActivityNotFoundException, SecurityException, or IllegalStateException if locked.
        Log.w(TAG, "Cannot $what", e)
        false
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

    private fun iconKey(app: AppEntry, sizePx: Int, pack: IconPack?, colors: IconColors?) =
        "${app.key}@${app.iconVersion}@$sizePx@${pack?.id}@$colors"

    private data class IconColors(val background: Int, val foreground: Int)

    companion object {
        @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
        val SUPPORTS_THEMED_ICONS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.BAKLAVA)
        val HAS_PRIVATE_SPACE_SETTINGS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

        private const val TAG = "AppRepository"
        private const val MAX_SHORTCUTS = 5

        /** An eighth of the heap that Android gives an app on this phone, at most 64 MB. */
        private fun iconCacheKb(context: Context): Int {
            val heapMb = context.getSystemService(ActivityManager::class.java).memoryClass
            return (heapMb * 1024 / 8).coerceAtMost(64 * 1024)
        }
    }
}

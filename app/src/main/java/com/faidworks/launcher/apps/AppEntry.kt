package com.faidworks.launcher.apps

/** Identifies a launchable activity in a profile, across app list reloads. */
fun appKey(packageName: String, className: String, userSerial: Long) =
    "$packageName/$className#$userSerial"

/** Identifies a package in a profile. */
fun packageKey(packageName: String, userSerial: Long) = "$packageName#$userSerial"

/** One launchable activity in one user profile. */
data class AppEntry(
    val packageName: String,
    val className: String,
    /** Stable profile id; unlike UserHandle it can be persisted. */
    val userSerial: Long,
    val label: String,
    /** Changes when the package is updated, so stale icons are not reused. */
    val iconVersion: Int = 0,
    val profile: Profile = Profile.PERSONAL,
) {
    val key: String get() = appKey(packageName, className, userSerial)
    val packageKey: String = packageKey(packageName, userSerial)
    internal val searchLabel: String = normalizeForSearch(label)
}

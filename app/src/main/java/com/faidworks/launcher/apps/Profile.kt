package com.faidworks.launcher.apps

import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/** What kind of user profile an app is in. Copies made by Android's app cloning are personal. */
enum class Profile { PERSONAL, WORK, PRIVATE }

/** The state of Android's Private Space. Its apps only run, and only show, while it is unlocked. */
enum class PrivateSpace {
    UNLOCKED,
    LOCKED,

    /** Locked, and the user chose in Android's settings not to show that it exists. */
    HIDDEN,
}

/** Null stands for a profile that the device does not have. */
data class ProfileStates(val workOn: Boolean? = null, val privateSpace: PrivateSpace? = null)

/** The apps that may show anywhere at all. */
fun List<AppEntry>.allowedBy(privateSpace: PrivateSpace?): List<AppEntry> =
    if (privateSpace == PrivateSpace.UNLOCKED) this else filter { it.profile != Profile.PRIVATE }

/** The tabs of the drawer. With only one, there is no need to show it. */
fun drawerTabs(states: ProfileStates, separateWork: Boolean): List<Profile> = listOfNotNull(
    Profile.PERSONAL,
    Profile.WORK.takeIf { separateWork && states.workOn != null },
    Profile.PRIVATE.takeIf { states.privateSpace != null && states.privateSpace != PrivateSpace.HIDDEN },
)

/** The apps on [tab]. Those without a tab of their own are on the personal one. */
fun List<AppEntry>.onTab(tab: Profile, tabs: List<Profile>): List<AppEntry> = filter {
    it.profile == tab || (tab == Profile.PERSONAL && it.profile !in tabs)
}

internal fun LauncherApps.kindOf(user: UserHandle): Profile {
    if (user == Process.myUserHandle()) return Profile.PERSONAL
    // Before Android 15 there is no way to tell, but other kinds of profile were rare.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return Profile.WORK
    return when (getLauncherUserInfo(user)?.userType) {
        UserManager.USER_TYPE_PROFILE_MANAGED -> Profile.WORK
        UserManager.USER_TYPE_PROFILE_PRIVATE -> Profile.PRIVATE
        else -> Profile.PERSONAL
    }
}

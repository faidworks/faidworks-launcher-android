package com.faidworks.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileTest {
    private val personal = AppEntry("a", "Main", 0, "A")
    private val work = AppEntry("a", "Main", 10, "A", profile = Profile.WORK)
    private val secret = AppEntry("a", "Main", 11, "A", profile = Profile.PRIVATE)
    private val all = listOf(personal, work, secret)

    @Test
    fun privateAppsOnlyShowWhileUnlocked() {
        assertEquals(all, all.allowedBy(PrivateSpace.UNLOCKED))
        listOf(PrivateSpace.LOCKED, PrivateSpace.HIDDEN, null).forEach {
            assertEquals(listOf(personal, work), all.allowedBy(it))
        }
    }

    @Test
    fun tabsFollowTheProfiles() {
        assertEquals(listOf(Profile.PERSONAL), drawerTabs(ProfileStates(), separateWork = true))
        assertEquals(
            listOf(Profile.PERSONAL, Profile.WORK, Profile.PRIVATE),
            drawerTabs(ProfileStates(false, PrivateSpace.LOCKED), separateWork = true),
        )
        assertEquals(
            listOf(Profile.PERSONAL, Profile.PRIVATE),
            drawerTabs(ProfileStates(true, PrivateSpace.UNLOCKED), separateWork = false),
        )
        assertEquals(
            listOf(Profile.PERSONAL, Profile.WORK),
            drawerTabs(ProfileStates(true, PrivateSpace.HIDDEN), separateWork = true),
        )
    }

    @Test
    fun workAppsWithoutTheirTabAreOnThePersonalOne() {
        val tabs = listOf(Profile.PERSONAL, Profile.PRIVATE)
        assertEquals(listOf(personal, work), all.onTab(Profile.PERSONAL, tabs))
        assertEquals(listOf(secret), all.onTab(Profile.PRIVATE, tabs))
        assertEquals(listOf(personal), all.onTab(Profile.PERSONAL, Profile.entries))
    }
}

package com.faidworks.launcher.drawer

import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.Profile
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerFolderTest {
    private val folders = listOf(
        DrawerFolder(1, "Tools", setOf("a", "b")),
        DrawerFolder(2, "Games", setOf("c")),
    )

    @Test
    fun appIsOnlyInOneFolder() {
        val moved = folders.withApp("a", 2)
        assertEquals(listOf(setOf("b"), setOf("a", "c")), moved.map { it.apps })
        assertEquals(folders, folders.withApp("a", 1))
        assertEquals(folders, folders.withApp("a", 99))
    }

    @Test
    fun newFolderGetsItsOwnId() {
        val result = folders.withNewFolder("New", "a")
        assertEquals(DrawerFolder(3, "New", setOf("a")), result.last())
        assertEquals(setOf("b"), result.first().apps)
        assertEquals(listOf(DrawerFolder(1, "New", setOf("a"))), emptyList<DrawerFolder>().withNewFolder("New", "a"))
        assertEquals(3, folders.withNewFolder("New", "c").map { it.id }.max())
    }

    @Test
    fun emptyFolderGoesAway() {
        assertEquals(listOf(1), folders.withoutApp("c").map { it.id })
        assertEquals(listOf(1), folders.withApp("c", 1).map { it.id })
    }

    @Test
    fun cleanedFoldersFollowTheRules() {
        val broken = folders + DrawerFolder(1, "Same id", setOf("x")) + DrawerFolder(4, "Shared", setOf("a")) +
            DrawerFolder(5, "Empty", emptySet())
        assertEquals(folders, broken.cleaned())
    }

    @Test
    fun showsFoldersByNameWithoutPrivateOrMissingApps() {
        val camera = AppEntry("camera", "Main", 0, "Camera")
        val chess = AppEntry("chess", "Main", 0, "Chess")
        val secret = AppEntry("secret", "Main", 11, "Secret", profile = Profile.PRIVATE)
        val shown = listOf(
            DrawerFolder(1, "tools", setOf(camera.key, "gone", secret.key)),
            DrawerFolder(2, "Games", setOf(chess.key)),
            DrawerFolder(3, "Gone", setOf("gone2")),
            DrawerFolder(4, "Private", setOf(secret.key)),
        ).shownWith(listOf(camera, chess, secret))
        assertEquals(listOf("Games", "tools"), shown.map { it.folder.name })
        assertEquals(listOf(camera), shown.last().apps)
    }
}

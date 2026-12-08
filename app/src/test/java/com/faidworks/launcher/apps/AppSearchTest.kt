package com.faidworks.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSearchTest {
    private fun apps(vararg labels: String) =
        labels.map { AppEntry("pkg.$it", "Main", userSerial = 0, label = it) }

    private fun search(query: String, vararg labels: String) =
        searchApps(apps(*labels), query).map { it.label }

    @Test
    fun blankQueryReturnsEverythingInOrder() {
        assertEquals(listOf("Clock", "Maps"), search("  ", "Clock", "Maps"))
    }

    @Test
    fun ranksLabelPrefixThenWordPrefixThenSubstring() {
        assertEquals(
            listOf("Maps", "Google Maps", "Bitmaps"),
            search("map", "Bitmaps", "Google Maps", "Maps"),
        )
    }

    @Test
    fun tiesKeepInputOrder() {
        assertEquals(listOf("Calculator", "Calendar"), search("cal", "Calculator", "Calendar"))
    }

    @Test
    fun ignoresCaseAccentsAndOuterSpaces() {
        assertEquals(listOf("Pokémon GO"), search(" POKEMON ", "Pokémon GO", "Photos"))
        assertEquals(listOf("Cafe"), search("café", "Cafe"))
    }

    @Test
    fun matchesAcrossWords() {
        assertEquals(listOf("Google Maps"), search("google m", "Google Maps", "Mail"))
    }

    @Test
    fun noMatchReturnsEmpty() {
        assertEquals(emptyList<String>(), search("xyz", "Clock"))
    }

    @Test
    fun sameAppInTwoProfilesHasDistinctKeys() {
        val personal = AppEntry("pkg", "Main", userSerial = 0, label = "Mail")
        assertEquals(2, setOf(personal.key, personal.copy(userSerial = 10).key).size)
    }
}

package com.faidworks.launcher.apps

import java.text.Normalizer
import java.util.Locale

private val combiningMarks = Regex("\\p{Mn}+")
private val wordSeparators = Regex("[^\\p{L}\\p{N}]+")

internal fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .lowercase(Locale.ROOT)
        .trim()

/**
 * Filters [apps] by label, best match first: label prefix, then word prefix, then substring.
 * Ties keep the input order. A blank query returns every app.
 */
fun searchApps(apps: List<AppEntry>, query: String): List<AppEntry> {
    val needle = normalizeForSearch(query)
    if (needle.isEmpty()) return apps
    return apps
        .mapNotNull { app -> matchRank(app.searchLabel, needle)?.let { it to app } }
        .sortedBy { it.first }
        .map { it.second }
}

private fun matchRank(label: String, needle: String): Int? = when {
    label.startsWith(needle) -> 0
    label.split(wordSeparators).any { it.startsWith(needle) } -> 1
    label.contains(needle) -> 2
    else -> null
}

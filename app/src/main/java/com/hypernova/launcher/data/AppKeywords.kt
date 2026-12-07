package com.hypernova.launcher.data

// An app's search keywords (#116): words of the user's own, typed into the
// Edit sheet separated by commas, that find the app in search and in the
// drawer's search ("bank" finds the bank's app). Stored on the drawer
// entry's AppOverride as one string.
object AppKeywords {

    // The keywords in a stored or typed string: trimmed, blanks dropped, and
    // each once whatever its case.
    fun parse(text: String?): List<String> =
        text.orEmpty().split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

    // What Save stores for the typed text: the keywords joined by ", ", or
    // null when there are none.
    fun normalize(text: String?): String? = parse(text).takeIf { it.isNotEmpty() }?.joinToString(", ")
}

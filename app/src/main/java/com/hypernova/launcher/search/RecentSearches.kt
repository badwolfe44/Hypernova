package com.hypernova.launcher.search

import com.hypernova.launcher.data.LauncherPrefs

// Whether the search window keeps and shows Recent searches. Search history
// off keeps nothing new and hides what is already kept (it stays stored, and
// comes back when the switch is turned on again). Private keyboard mode keeps
// nothing new either: nothing typed is kept then.
object RecentSearches {
    fun keeps(prefs: LauncherPrefs): Boolean = prefs.searchHistory && !prefs.searchPrivateKeyboard

    fun shown(prefs: LauncherPrefs, queries: List<String>): List<String> =
        if (prefs.searchHistory) queries else emptyList()
}

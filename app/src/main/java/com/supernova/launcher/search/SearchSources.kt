package com.supernova.launcher.search

import com.supernova.launcher.data.LauncherPrefs

// Which search sources run, by SearchProvider.id, as the Search settings'
// switches say. A source left out of the list (apps, web) always runs.
// Typed addresses off means no Open row; with no Link among the results,
// Enter treats the address as plain text (SearchResult.firstOpenable).
object SearchSources {
    fun enabled(id: String, prefs: LauncherPrefs, hasCards: Boolean): Boolean = when (id) {
        MathSearchProvider.ID -> prefs.searchCalculator
        LinkSearchProvider.ID -> prefs.searchAddresses
        ShortcutSearchProvider.ID -> prefs.searchShortcuts
        FolderSearchProvider.ID -> prefs.searchFolders
        CardSearchProvider.ID -> prefs.searchCards && hasCards
        ContactSearchProvider.ID -> prefs.searchContacts
        CalendarSearchProvider.ID -> prefs.searchCalendar
        else -> true
    }
}

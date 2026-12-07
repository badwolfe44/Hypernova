package com.hypernova.launcher.search

// Search's way to the hidden apps while Require unlock to show hidden apps
// (#117) keeps them out: one Unlock to show hidden apps row, which asks for
// the phone's screen lock and then searches again with them. locked says
// whether they are kept out now (HiddenAppsLock.searchAsks). The row comes
// with any query, never only when a hidden app matches, so it tells
// nobody which apps are hidden.
class HiddenAppsSearchProvider(
    private val locked: () -> Boolean,
    private val label: () -> String,
    private val icon: () -> android.graphics.drawable.Drawable?
) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        if (query.isBlank() || !locked()) return emptyList()
        return listOf(
            SearchResult.Folder(itemId = null, groupId = null, label = label(), icon = icon(), hiddenApps = true)
        )
    }

    companion object {
        const val ID = "hidden_apps"
    }
}

package com.hypernova.launcher.search

// Matches launcher folders (workspace folder items and drawer folder-groups)
// by name (D3), with the AppMatcher rules app search uses: a query may start
// at any word ("gam" finds My Games) and ignores accents ("cafe" finds Café).
// Better tiers come first, the host's order within a tier; a typo match shows
// only when nothing matches better. The host supplies cheap (label, id) hits
// and resolves icons only for the few results that actually match.
class FolderSearchProvider(
    private val hits: () -> List<Hit>,
    private val icon: (Hit) -> android.graphics.drawable.Drawable?
) : SearchProvider {

    data class Hit(val itemId: String?, val groupId: String?, val label: String)

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        if (query.isBlank()) return emptyList()
        val found = hits()
            .filter { it.label.isNotBlank() }
            .mapNotNull { hit -> AppMatcher.match(hit.label, query)?.let { hit to it.tier } }
        val exact = found.filter { it.second < AppMatcher.TIER_TYPO }
        return exact.ifEmpty { found }
            .sortedBy { it.second }
            .take(MAX_RESULTS)
            .map { (hit, _) -> SearchResult.Folder(hit.itemId, hit.groupId, hit.label, icon(hit)) }
    }

    companion object {
        const val ID = "folders"
        private const val MAX_RESULTS = 4
    }
}

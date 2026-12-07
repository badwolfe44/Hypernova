package com.hypernova.launcher.search

// One search source feeding the global search surface. Implementations must
// be callable off the main thread; in-memory providers (apps, calculator)
// should return synchronously and fast, binder/content-provider sources are
// invoked from a cancellable coroutine by the orchestrator.
interface SearchProvider {
    val id: String
    fun search(query: String): List<SearchResult>
}

// Result variants for the global search surface. Drawables ride along where
// the producing provider already resolved them off the main thread (shortcut
// and contact icons), so binds stay allocation-free.
sealed class SearchResult {
    // value: the plain answer that a long press types back into the field.
    data class Calculation(
        val expression: String,
        val display: String,
        val value: String = display
    ) : SearchResult()
    // A web or IP address typed in full (LinkParser); a tap opens it in the browser.
    data class Link(val url: String) : SearchResult()
    // Something to do with the typed text itself (#118): call or message a
    // number, write to an address, set a timer or an alarm. One row per kind.
    // text: what was typed, which a pin (#119) keeps to read it again.
    data class Action(
        val kind: TypedActions.Kind,
        val match: TypedActions.Match,
        val text: String = ""
    ) : SearchResult()
    // highlight: the label ranges the query matched (AppMatcher), which
    // the search window emboldens. byPackage: found by its package name
    // alone, so the window shows that name under the label, to say why.
    data class App(
        val app: com.hypernova.launcher.data.LaunchableApp,
        val highlight: List<IntRange> = emptyList(),
        val byPackage: Boolean = false
    ) : SearchResult()
    data class Shortcut(
        val packageName: String,
        val shortcutId: String,
        val label: String,
        val userSerial: Long,
        val icon: android.graphics.drawable.Drawable?,
        // The app it opens in, shown under the label in the results list.
        val appName: String? = null
    ) : SearchResult()
    data class Contact(
        val contactId: Long,
        val lookupKey: String,
        val name: String,
        val photo: android.graphics.drawable.Drawable?,
        // The default phone number (#72), resolved only when contact cards
        // are on (D4): what Call and Message use.
        val phoneNumber: String? = null,
        // All its numbers, the default first, for the long-press chooser.
        val phoneNumbers: List<ContactNumbers.Phone> = emptyList()
    ) : SearchResult()
    // An upcoming calendar event whose title matched (CalendarSearchProvider);
    // a tap opens it in the calendar.
    data class Event(val eventId: Long, val title: String, val beginMs: Long, val allDay: Boolean) : SearchResult()
    // A launcher folder (workspace item or drawer folder-group); exactly one
    // of itemId / groupId is set. The icon is resolved at match time.
    // privateSpace: neither is set, and the row opens the private space's
    // card (PrivateSpaceSearchProvider). hiddenApps: neither is set, and the
    // row asks for the screen lock, then searches again with the hidden
    // apps (HiddenAppsSearchProvider, #117).
    data class Folder(
        val itemId: String?,
        val groupId: String?,
        val label: String,
        val icon: android.graphics.drawable.Drawable?,
        val privateSpace: Boolean = false,
        val hiddenApps: Boolean = false
    ) : SearchResult()

    // A custom card matched by name; rendered as the full card.
    data class Card(val card: com.hypernova.launcher.feed.FeedCard) : SearchResult()

    data class Web(val query: String, val provider: WebEngine) : SearchResult()
    data class ProviderChips(val query: String) : SearchResult()

    companion object {
        // What Enter opens: the first row the results list shows that one tap
        // opens, in the list's own order. A typed address's Open row sorts
        // first, so Enter opens it. A calculation only copies, and a card's
        // actions are its own. Unlock to show hidden apps opens nothing.
        fun firstOpenable(results: List<SearchResult>): SearchResult? =
            results.firstOrNull { it is Link }
                ?: results.firstOrNull { it is App }
                ?: results.firstOrNull { it is Folder && !it.hiddenApps }
                ?: results.firstOrNull { it is Shortcut }
                ?: results.firstOrNull { it is Contact }
    }
}

class LinkSearchProvider : SearchProvider {
    override val id: String = ID

    override fun search(query: String): List<SearchResult> =
        LinkParser.parse(query)?.let { listOf(SearchResult.Link(it)) } ?: emptyList()

    companion object {
        const val ID = "link"
    }
}

// The rows for a typed phone number, email address, timer or alarm (#118).
class ActionSearchProvider : SearchProvider {
    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val match = TypedActions.parse(query) ?: return emptyList()
        return TypedActions.kinds(match).map { SearchResult.Action(it, match, query.trim()) }
    }

    companion object {
        const val ID = "actions"
    }
}

class MathSearchProvider : SearchProvider {
    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val result = Calculator.evaluate(query) ?: return emptyList()
        return listOf(SearchResult.Calculation(query, result.display, result.value))
    }

    companion object {
        const val ID = "math"
    }
}

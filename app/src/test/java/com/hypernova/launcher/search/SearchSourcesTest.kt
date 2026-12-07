package com.hypernova.launcher.search

import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.data.LauncherPrefs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchSourcesTest {

    @Test
    fun typedAddressesAreOnByDefault() {
        assertTrue(SearchSources.enabled(LinkSearchProvider.ID, LauncherPrefs(), hasCards = false))
    }

    // Settings saved before the switch existed have no search_addresses key.
    @Test
    fun aStoreWithoutTheKeyKeepsAddressesOn() {
        val stored = androidx.datastore.preferences.core.mutablePreferencesOf(
            com.hypernova.launcher.data.Pref.searchCalculator.key to false
        )
        val read = com.hypernova.launcher.data.LauncherPreferences.decode(stored)
        assertFalse(read.searchCalculator)
        assertTrue(read.searchAddresses)
    }

    @Test
    fun typedAddressesFollowTheirSwitch() {
        assertFalse(SearchSources.enabled(LinkSearchProvider.ID, LauncherPrefs(searchAddresses = false), false))
        assertTrue(SearchSources.enabled(LinkSearchProvider.ID, LauncherPrefs(searchAddresses = true), false))
    }

    @Test
    fun theOtherSourcesKeepTheirOwnSwitches() {
        val off = LauncherPrefs(
            searchCalculator = false, searchShortcuts = false, searchFolders = false,
            searchCards = false, searchContacts = false, searchCalendar = false
        )
        listOf(
            MathSearchProvider.ID, ShortcutSearchProvider.ID, FolderSearchProvider.ID,
            CardSearchProvider.ID, ContactSearchProvider.ID, CalendarSearchProvider.ID
        ).forEach { assertFalse(it, SearchSources.enabled(it, off, hasCards = true)) }
        // Cards only with some cards to find.
        assertFalse(SearchSources.enabled(CardSearchProvider.ID, LauncherPrefs(searchCards = true), false))
        assertTrue(SearchSources.enabled(CardSearchProvider.ID, LauncherPrefs(searchCards = true), true))
        // The switch for addresses turns off nothing else.
        assertTrue(SearchSources.enabled(MathSearchProvider.ID, LauncherPrefs(searchAddresses = false), false))
        assertTrue(SearchSources.enabled("web", LauncherPrefs(searchAddresses = false), false))
    }

    // With the switch off a typed address gives no Open row, so Enter has no
    // link to open and does what it does for any other text.
    @Test
    fun withTheSwitchOffAnAddressIsPlainText() = runTest {
        val app = SearchResult.App(LaunchableApp("p", "c", "example.org"))
        val apps = object : SearchProvider {
            override val id = "apps"
            override fun search(query: String) = listOf(app)
        }
        fun resultsFor(prefs: LauncherPrefs): List<SearchResult> {
            val dispatcher = StandardTestDispatcher(testScheduler)
            var delivered = emptyList<SearchResult>()
            SearchOrchestrator(
                immediateProviders = listOf(LinkSearchProvider(), apps),
                asyncProviders = emptyList(),
                scope = this,
                backgroundDispatcher = dispatcher,
                mainDispatcher = dispatcher,
                isEnabled = { SearchSources.enabled(it, prefs, hasCards = false) }
            ).search("example.org") { delivered = it }
            return delivered
        }

        val on = resultsFor(LauncherPrefs())
        assertEquals(SearchResult.Link("https://example.org"), SearchResult.firstOpenable(on))

        val off = resultsFor(LauncherPrefs(searchAddresses = false))
        assertTrue(off.none { it is SearchResult.Link })
        assertEquals(app, SearchResult.firstOpenable(off))
        assertNull(SearchResult.firstOpenable(off.filterNot { it is SearchResult.App }))
    }
}

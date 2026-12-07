package com.hypernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Search's Unlock to show hidden apps row (#117).
class HiddenAppsSearchProviderTest {

    private fun provider(locked: Boolean) =
        HiddenAppsSearchProvider(locked = { locked }, label = { "Unlock to show hidden apps" }, icon = { null })

    @Test
    fun theRowAsksWhileTheHiddenAppsAreLocked() {
        val row = provider(locked = true).search("ma").single() as SearchResult.Folder
        assertTrue(row.hiddenApps)
        assertEquals("Unlock to show hidden apps", row.label)
    }

    @Test
    fun noRowOnceUnlockedOrForABlankQuery() {
        assertTrue(provider(locked = false).search("maps").isEmpty())
        assertTrue(provider(locked = true).search("  ").isEmpty())
    }

    @Test
    fun enterNeverOpensTheUnlockRow() {
        val unlock = provider(locked = true).search("x").single()
        val shortcut = SearchResult.Shortcut("p", "s", "Shortcut", 0L, null)
        assertNull(SearchResult.firstOpenable(listOf(unlock)))
        assertEquals(shortcut, SearchResult.firstOpenable(listOf(unlock, shortcut)))
    }
}

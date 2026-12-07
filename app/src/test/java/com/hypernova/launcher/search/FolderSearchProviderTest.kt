package com.hypernova.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Folder search uses the app search's matcher: word starts, accents folded,
// best tier first.
class FolderSearchProviderTest {

    private fun labels(names: List<String>, query: String): List<String> =
        FolderSearchProvider(
            hits = { names.map { FolderSearchProvider.Hit(itemId = it, groupId = null, label = it) } },
            icon = { null }
        ).search(query).map { (it as SearchResult.Folder).label }

    @Test
    fun aQueryMayStartAtAnyWord() {
        assertEquals(listOf("My Games"), labels(listOf("My Games", "Work"), "gam"))
        assertEquals(listOf("Social media"), labels(listOf("Social media", "Tools"), "MED"))
    }

    @Test
    fun accentsAreIgnoredBothWays() {
        assertEquals(listOf("Café"), labels(listOf("Café", "Tools"), "cafe"))
        assertEquals(listOf("Cafeteria"), labels(listOf("Cafeteria", "Tools"), "café"))
        assertEquals(listOf("Jeux vidéo"), labels(listOf("Jeux vidéo"), "video"))
    }

    @Test
    fun aPrefixRanksBeforeAWordStartAndAWordStartBeforeASubstring() {
        val names = listOf("Megagames", "My Games", "Games")
        assertEquals(listOf("Games", "My Games", "Megagames"), labels(names, "gam"))
    }

    @Test
    fun aTypoShowsOnlyWhenNothingMatchesBetter() {
        assertEquals(listOf("Games"), labels(listOf("Games", "Tools"), "gsmes"))
        assertEquals(listOf("Gsmes"), labels(listOf("Games", "Gsmes"), "gsmes"))
    }

    @Test
    fun blankQueriesAndNamesFindNothing() {
        assertTrue(labels(listOf("Games"), "  ").isEmpty())
        assertTrue(labels(listOf(" ", ""), "a").isEmpty())
        assertTrue(labels(listOf("Games"), "xyz").isEmpty())
    }

    @Test
    fun atMostFourResults() {
        val names = (1..6).map { "Games $it" }
        assertEquals(names.take(4), labels(names, "gam"))
    }
}

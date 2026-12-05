package com.supernova.launcher.search

import com.supernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentSearchesTest {
    private val queries = listOf("maps", "camera")

    @Test
    fun keptWithHistoryOnAndAPlainKeyboard() {
        assertTrue(RecentSearches.keeps(LauncherPrefs(searchHistory = true, searchPrivateKeyboard = false)))
    }

    @Test
    fun nothingKeptWithHistoryOff() {
        assertFalse(RecentSearches.keeps(LauncherPrefs(searchHistory = false, searchPrivateKeyboard = false)))
        assertFalse(RecentSearches.keeps(LauncherPrefs(searchHistory = false, searchPrivateKeyboard = true)))
    }

    @Test
    fun nothingKeptWithThePrivateKeyboard() {
        assertFalse(RecentSearches.keeps(LauncherPrefs(searchHistory = true, searchPrivateKeyboard = true)))
    }

    @Test
    fun shownWithHistoryOn() {
        assertEquals(queries, RecentSearches.shown(LauncherPrefs(searchHistory = true), queries))
        // The private keyboard stops new ones, not the ones already kept.
        assertEquals(
            queries,
            RecentSearches.shown(LauncherPrefs(searchHistory = true, searchPrivateKeyboard = true), queries)
        )
    }

    @Test
    fun hiddenWithHistoryOff() {
        assertEquals(emptyList<String>(), RecentSearches.shown(LauncherPrefs(searchHistory = false), queries))
    }
}

package com.hypernova.launcher.onboarding

import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchSourcesChoiceTest {

    // Each tile writes exactly the two settings it stands for.
    @Test
    fun eachChoiceWritesBothSettings() {
        val apps = OnboardingChoices.SearchSources.APPS.writes()
        assertEquals(listOf(Pref.searchShortcuts, Pref.searchContacts), apps.map { it.spec })
        assertEquals(listOf(false, false), apps.map { it.value })
        assertEquals(listOf(true, false), OnboardingChoices.SearchSources.SHORTCUTS.writes().map { it.value })
        assertEquals(listOf(true, true), OnboardingChoices.SearchSources.CONTACTS.writes().map { it.value })
    }

    // The tile chosen is the one the settings already say, so a skipped step
    // or a re-run changes nothing.
    @Test
    fun theChosenTileFollowsTheSettings() {
        assertEquals(
            OnboardingChoices.SearchSources.SHORTCUTS,
            OnboardingChoices.SearchSources.of(LauncherPrefs(searchShortcuts = true, searchContacts = false))
        )
        assertEquals(
            OnboardingChoices.SearchSources.APPS,
            OnboardingChoices.SearchSources.of(LauncherPrefs(searchShortcuts = false, searchContacts = false))
        )
        assertEquals(
            OnboardingChoices.SearchSources.CONTACTS,
            OnboardingChoices.SearchSources.of(LauncherPrefs(searchShortcuts = true, searchContacts = true))
        )
    }

    // Contacts without shortcuts (possible in Settings) is none of the three.
    @Test
    fun aPairWithNoTileChoosesNone() {
        assertNull(OnboardingChoices.SearchSources.of(LauncherPrefs(searchShortcuts = false, searchContacts = true)))
    }

    // What a new install has is a tile of its own: shortcuts on, contacts off.
    @Test
    fun theDefaultsAreTheShortcutsTile() {
        assertEquals(OnboardingChoices.SearchSources.SHORTCUTS, OnboardingChoices.SearchSources.of(LauncherPrefs()))
    }
}

package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Data and privacy's usage history controls (#105, B135): Clear usage
// history takes every usage kind and nothing else, the switch keeps hidden
// apps out while on, and private space apps are never kept.
class UsagePrivacyTest {

    @Test
    fun `a file without the switch reads as off, as before the switch`() {
        assertFalse(UsagePrivacy.keepHiddenOut(emptyMap<String, Any?>()))
        assertFalse(UsagePrivacy.keepHiddenOut(mapOf("something_else" to true)))
        assertFalse(UsagePrivacy.keepHiddenOut(mapOf(UsagePrivacy.KEY_KEEP_HIDDEN_OUT to "true")))
        assertTrue(UsagePrivacy.keepHiddenOut(mapOf(UsagePrivacy.KEY_KEEP_HIDDEN_OUT to true)))
        assertFalse(UsagePrivacy.keepHiddenOut(mapOf(UsagePrivacy.KEY_KEEP_HIDDEN_OUT to false)))
    }

    @Test
    fun `hidden apps are recorded unless the switch is on, private space apps never`() {
        assertTrue(UsagePrivacy.records(privateSpace = false, hidden = false, keepHiddenOut = false))
        assertTrue(UsagePrivacy.records(privateSpace = false, hidden = false, keepHiddenOut = true))
        assertTrue(UsagePrivacy.records(privateSpace = false, hidden = true, keepHiddenOut = false))
        assertFalse(UsagePrivacy.records(privateSpace = false, hidden = true, keepHiddenOut = true))
        assertFalse(UsagePrivacy.records(privateSpace = true, hidden = false, keepHiddenOut = false))
    }

    @Test
    fun `at start the private space's entries go, and the hidden apps' only while the switch is on`() {
        val hidden = setOf("0/com.hidden/Main")

        assertTrue(UsagePrivacy.forgets("11/com.secret/Main", 11L, hidden, keepHiddenOut = false))
        assertFalse(UsagePrivacy.forgets("110/com.other/Main", 11L, hidden, keepHiddenOut = false))
        assertFalse(UsagePrivacy.forgets("0/com.hidden/Main", 11L, hidden, keepHiddenOut = false))
        assertTrue(UsagePrivacy.forgets("0/com.hidden/Main", null, hidden, keepHiddenOut = true))
        assertFalse(UsagePrivacy.forgets("0/com.shown/Main", null, hidden, keepHiddenOut = true))
    }

    @Test
    fun `forgetting drops only the picked apps' counts and recents`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/com.a/Main=3", "0/com.hidden/Main=7", "11/com.secret/Main=2"),
            UsageKeys.recentLaunches to setOf("0/com.hidden/Main=100", "0/com.a/Main=200"),
            UsageKeys.searchRecents to "maps\nweather",
            UsageKeys.dockPageState to 2
        )

        UsageData.forget(values) { it == "0/com.hidden/Main" || it.startsWith("11/") }

        assertEquals(setOf("0/com.a/Main=3"), values[UsageKeys.launchCounts])
        assertEquals(setOf("0/com.a/Main=200"), values[UsageKeys.recentLaunches])
        assertEquals("maps\nweather", values[UsageKeys.searchRecents])
        assertEquals(2, values[UsageKeys.dockPageState])
    }

    @Test
    fun `forgetting in a store with no usage yet adds nothing`() {
        val values = mutablePreferencesOf()

        UsageData.forget(values) { true }

        assertNull(values[UsageKeys.launchCounts])
        assertNull(values[UsageKeys.recentLaunches])
    }

    @Test
    fun `clear usage history takes the three usage kinds and leaves the dock page`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/com.a/Main=3"),
            UsageKeys.recentLaunches to setOf("0/com.a/Main=200"),
            UsageKeys.searchRecents to "maps",
            UsageKeys.dockPageState to 1
        )

        UsageData.clearAll(values)

        assertNull(values[UsageKeys.launchCounts])
        assertNull(values[UsageKeys.recentLaunches])
        assertNull(values[UsageKeys.searchRecents])
        assertEquals(1, values[UsageKeys.dockPageState])
        LocalData.entries.filter { it.inUsageStore }.forEach {
            assertTrue(UsageData.amount(values, it)!!.isEmpty)
        }
    }
}

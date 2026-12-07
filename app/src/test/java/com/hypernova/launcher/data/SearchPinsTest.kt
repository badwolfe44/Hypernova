package com.hypernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Pinned search results (#119): one saved list in the usage store, carried
// in a backup's usage block beside the recent searches.
class SearchPinsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val contact = SearchPin("CONTACT", "0r1-ABC", label = "Alice", contactId = 4L)
    private val shortcut = SearchPin("SHORTCUT", "chat-7", label = "Bob", packageName = "com.chat", userSerial = 0L)
    private val sum = SearchPin("CALCULATION", "12*7")
    private val link = SearchPin("LINK", "https://example.com")

    @Test
    fun `a store without the key reads as no pins`() {
        assertEquals(emptyList<SearchPin>(), SearchPins.decode(null))
        assertEquals(emptyList<SearchPin>(), SearchPins.decode(""))
        assertTrue(SearchPins.decode(mutablePreferencesOf()[UsageKeys.searchPins]).isEmpty())
    }

    @Test
    fun `unreadable text reads as no pins`() {
        assertEquals(emptyList<SearchPin>(), SearchPins.decode("not json"))
        assertEquals(emptyList<SearchPin>(), SearchPins.decode("{\"kind\":\"LINK\"}"))
    }

    @Test
    fun `pins round-trip, and fields left out read as their defaults`() {
        val pins = listOf(contact, shortcut, sum, link)
        assertEquals(pins, SearchPins.decode(SearchPins.encode(pins)))
        val decoded = SearchPins.decode("""[{"kind":"LINK","id":"https://a.b","future":1}]""")
        assertEquals(listOf(SearchPin("LINK", "https://a.b")), decoded)
        assertEquals(0L, decoded.single().userSerial)
        assertEquals("", decoded.single().action)
    }

    @Test
    fun `an entry without an id goes and a pin twice is kept once`() {
        val raw = """[{"kind":"LINK","id":""},{"kind":"LINK","id":"x"},{"kind":"LINK","id":"x","label":"again"}]"""
        assertEquals(listOf(SearchPin("LINK", "x")), SearchPins.decode(raw))
    }

    @Test
    fun `a kind this build doesn't know is kept but has no type`() {
        val pins = SearchPins.decode("""[{"kind":"SETTING","id":"grid"}]""")
        assertEquals(1, pins.size)
        assertNull(pins.single().type)
    }

    @Test
    fun `the same result is the same pin whatever its name`() {
        assertTrue(contact.sameAs(contact.copy(label = "Alice B", contactId = 9L)))
        assertFalse(shortcut.sameAs(shortcut.copy(userSerial = 10L)))
        assertFalse(sum.sameAs(link))
    }

    @Test
    fun `pinning adds at the end, pinning again takes it off, the oldest makes room`() {
        val one = SearchPins.toggled(emptyList(), contact)
        val two = SearchPins.toggled(one, sum)
        assertEquals(listOf(contact, sum), two)
        assertEquals(listOf(sum), SearchPins.toggled(two, contact.copy(label = "renamed")))
        val full = (1..SearchPins.MAX).map { SearchPin("LINK", "l$it") }
        val more = SearchPins.toggled(full, link)
        assertEquals(SearchPins.MAX, more.size)
        assertFalse(SearchPins.contains(more, full.first()))
        assertEquals(link, more.last())
    }

    @Test
    fun `gone pins are dropped`() {
        assertEquals(listOf(sum, link), SearchPins.without(listOf(contact, sum, link), listOf(contact.copy(label = ""))))
    }

    @Test
    fun `a backup's pins follow this phone's own, once each`() {
        val merged = SearchPins.merged(listOf(sum), listOf(link, sum.copy(label = "x"), contact))
        assertEquals(listOf(sum, link, contact), merged)
        assertEquals(merged, SearchPins.merged(merged, listOf(link, sum, contact)))
    }

    @Test
    fun `a backup's main-user shortcut pins move to this phone's main user`() {
        val work = shortcut.copy(userSerial = 10L)
        val moved = SearchPins.onOwnUser(listOf(shortcut, work, contact), ownSerial = 7L)
        assertEquals(listOf(shortcut.copy(userSerial = 7L), work, contact), moved)
        assertEquals(listOf(shortcut), SearchPins.onOwnUser(listOf(shortcut), ownSerial = 0L))
    }

    @Test
    fun `a usage block from before pins decodes with none, and none writes no key`() {
        val raw = """{"launchCounts":{"0/p/c":3},"recentSearches":["maps"]}"""
        val decoded = json.decodeFromString<BackupUsage>(raw)
        assertEquals(emptyList<SearchPin>(), decoded.pinnedSearches)
        assertFalse(decoded.isEmpty)
        val written = json.encodeToString(BackupUsage(recentSearches = listOf("maps")))
        assertFalse("pinnedSearches" in json.parseToJsonElement(written).jsonObject)
    }

    @Test
    fun `pins alone make a usage block worth carrying, and round-trip`() {
        val usage = BackupUsage(pinnedSearches = listOf(contact, link))
        assertFalse(usage.isEmpty)
        assertEquals(usage, json.decodeFromString<BackupUsage>(json.encodeToString(usage)))
        assertEquals(usage, UsageBackup.restored(usage, RestoreParts.SETTINGS, ownSerial = 0L))
        assertNull(UsageBackup.restored(usage, RestoreParts.LAYOUT, ownSerial = 0L))
    }

    @Test
    fun `the store's pins are read and merged on restore, private ones left out`() {
        val values = mutablePreferencesOf(UsageKeys.searchPins to SearchPins.encode(listOf(sum)))
        assertEquals(listOf(sum), UsageBackup.read(values).pinnedSearches)
        val privateShortcut = shortcut.copy(userSerial = 12L)
        UsageBackup.merge(
            values,
            BackupUsage(pinnedSearches = listOf(link, privateShortcut, sum)),
            // Pins are no history: they come back with Search history off too.
            searches = false
        ) { UsagePrivacy.forgets(it, privateSerial = 12L, hiddenApps = emptySet(), keepHiddenOut = false) }
        assertEquals(listOf(sum, link), UsageBackup.read(values).pinnedSearches)
    }

    @Test
    fun `clearing usage history leaves the pins`() {
        val values = mutablePreferencesOf(
            UsageKeys.searchRecents to "maps",
            UsageKeys.searchPins to SearchPins.encode(listOf(link))
        )
        UsageData.clearAll(values)
        assertNull(values[UsageKeys.searchRecents])
        assertEquals(listOf(link), SearchPins.decode(values[UsageKeys.searchPins]))
    }
}

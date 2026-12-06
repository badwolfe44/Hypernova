package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Opens per app per day for the last 14 days (#131), kept in the usage
// store for the Your week card and the Recently used sections.
class LaunchHistoryTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val maps = "0/com.maps/com.maps.Main"
    private val bank = "0/com.bank/com.bank.Main"
    private val today = 20_000L

    @Test
    fun `a usage store from before the history reads as none`() {
        val values = mutablePreferencesOf(UsageKeys.launchCounts to setOf("$maps=4"))
        assertEquals(emptyMap<String, Map<Long, Int>>(), LaunchHistory.read(values, today))
        assertTrue(UsageBackup.read(values, today).launchDays.isEmpty())
    }

    @Test
    fun `each launch counts on its own day`() {
        val values = mutablePreferencesOf()
        LaunchHistory.record(values, maps, today - 1)
        LaunchHistory.record(values, maps, today)
        LaunchHistory.record(values, maps, today)
        LaunchHistory.record(values, bank, today)
        assertEquals(
            mapOf(maps to mapOf(today - 1 to 1, today to 2), bank to mapOf(today to 1)),
            LaunchHistory.read(values, today)
        )
        // One entry per app.
        assertEquals(2, values[UsageKeys.launchDays]!!.size)
    }

    @Test
    fun `days older than 14 drop out on the next launch`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchDays to setOf("$maps=${today - 13}:3,${today - 14}:5", "$bank=${today - 20}:1")
        )
        // Read on its own, the old days are left out already.
        assertEquals(mapOf(maps to mapOf(today - 13 to 3)), LaunchHistory.read(values, today))
        LaunchHistory.record(values, maps, today)
        assertEquals(setOf("$maps=${today - 13}:3,$today:1"), values[UsageKeys.launchDays])
    }

    @Test
    fun `entries that don't read are skipped`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchDays to setOf("broken", "=1:2", "$maps=x:1,$today:2,${today - 1}:y,${today - 2}:0", "$bank=")
        )
        assertEquals(mapOf(maps to mapOf(today to 2)), LaunchHistory.read(values, today))
    }

    @Test
    fun `the history goes with the launch counts and with Clear usage history`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("$maps=4"),
            UsageKeys.launchDays to setOf("$maps=$today:4")
        )
        UsageData.clear(values, LocalData.RECENT_APPS)
        assertTrue(UsageKeys.launchDays in values)
        UsageData.clear(values, LocalData.LAUNCH_COUNTS)
        assertNull(values[UsageKeys.launchDays])

        val again = mutablePreferencesOf(UsageKeys.launchDays to setOf("$maps=$today:4"))
        UsageData.clearAll(again)
        assertNull(again[UsageKeys.launchDays])
    }

    @Test
    fun `a forgotten app leaves the history, and its key is listed for leftovers`() {
        val values = mutablePreferencesOf(UsageKeys.launchDays to setOf("$maps=$today:4", "$bank=$today:1"))
        assertEquals(setOf(maps, bank), UsageData.appKeys(values))
        UsageData.forget(values) { it == bank }
        assertEquals(setOf("$maps=$today:4"), values[UsageKeys.launchDays])
    }

    @Test
    fun `the last day each app was opened on`() {
        val history = mapOf(maps to mapOf(today - 3 to 1, today - 1 to 2), bank to mapOf(today - 9 to 1))
        assertEquals(mapOf(maps to today - 1, bank to today - 9), LaunchHistory.lastDays(history))
    }

    @Test
    fun `the day each recent app was last opened on, from its exact time`() {
        val utc = java.time.ZoneOffset.UTC
        val day = 86_400_000L
        val entries = setOf(
            "$maps=${today * day + 9 * 3_600_000L}",
            "$bank=${(today - 3) * day + 23 * 3_600_000L}",
            "0/com.bad/com.bad.Main=soon",
            "=${today * day}"
        )
        assertEquals(mapOf(maps to today, bank to today - 3), LaunchHistory.recentDays(entries, utc))
        // The phone's own time zone: 23:00 UTC is the next day two hours east.
        assertEquals(today - 2, LaunchHistory.recentDays(entries, java.time.ZoneOffset.ofHours(2))[bank])
    }

    @Test
    fun `a usage block from before the history decodes with none, and none writes no key`() {
        val decoded = json.decodeFromString<BackupUsage>("""{"launchCounts":{"$maps":3}}""")
        assertEquals(emptyMap<String, Map<Long, Int>>(), decoded.launchDays)
        assertEquals(mapOf(maps to 3), decoded.launchCounts)
        val raw = json.encodeToString(BackupUsage(launchCounts = mapOf(maps to 3)))
        assertFalse("launchDays" in json.parseToJsonElement(raw).jsonObject)
    }

    @Test
    fun `the history rides in the usage block and back`() {
        val usage = BackupUsage(launchDays = mapOf(maps to mapOf(today to 2, today - 8 to 1)))
        assertFalse(usage.isEmpty)
        val raw = json.encodeToString(usage)
        assertEquals(usage, json.decodeFromString<BackupUsage>(raw))
    }

    @Test
    fun `a restore keeps the larger count of each day, in the window, and twice changes nothing more`() {
        val values = mutablePreferencesOf(UsageKeys.launchDays to setOf("$maps=$today:5,${today - 1}:1"))
        val usage = BackupUsage(
            launchDays = mapOf(
                maps to mapOf(today to 2, today - 1 to 4),
                bank to mapOf(today - 2 to 3, today - 30 to 9),
                "1/com.hidden/com.hidden.Main" to mapOf(today to 1)
            )
        )
        UsageBackup.merge(values, usage, searches = true, drop = { it.startsWith("1/") }, today = today)
        val merged = LaunchHistory.read(values, today)
        assertEquals(
            mapOf(maps to mapOf(today to 5, today - 1 to 4), bank to mapOf(today - 2 to 3)),
            merged
        )
        UsageBackup.merge(values, usage, searches = true, drop = { it.startsWith("1/") }, today = today)
        assertEquals(merged, LaunchHistory.read(values, today))
    }

    @Test
    fun `the main user's history moves to this phone's main user`() {
        val usage = BackupUsage(launchDays = mapOf(maps to mapOf(today to 2)))
        assertEquals(
            mapOf("10/com.maps/com.maps.Main" to mapOf(today to 2)),
            UsageBackup.onOwnUser(usage, ownSerial = 10L).launchDays
        )
    }
}

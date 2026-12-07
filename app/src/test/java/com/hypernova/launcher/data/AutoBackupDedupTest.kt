package com.hypernova.launcher.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The per-start automatic backup is skipped when nothing changed (B130). That
// only works if a snapshot read back from its file still equals the live one.
class AutoBackupDedupTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun payload(at: Long, prefs: LauncherPrefs = LauncherPrefs()) = BackupPayload(
        exportedAtEpochMs = at,
        model = LauncherModel(
            pageCount = 2,
            items = listOf(
                LauncherItem(id = "a", itemType = ItemType.APP, packageName = "com.a", className = "com.a.Main", page = 0, cellX = 1, cellY = 2),
                LauncherItem(id = "b", itemType = ItemType.APP, packageName = "com.b", className = "com.b.Main", page = 1)
            )
        ),
        prefs = prefs
    )

    private fun readBack(p: BackupPayload): BackupPayload =
        json.decodeFromString(json.encodeToString(p))

    @Test
    fun `a snapshot read back from its file matches the live one, whatever its time`() {
        assertTrue(sameSnapshot(payload(at = 2_000), readBack(payload(at = 1_000))))
    }

    @Test
    fun `a changed setting or layout is a new snapshot`() {
        val stored = readBack(payload(at = 1_000))
        assertFalse(sameSnapshot(payload(at = 2_000, prefs = LauncherPrefs(gridRows = 7)), stored))
        val moved = payload(at = 2_000).let { it.copy(model = it.model.copy(pageCount = 3)) }
        assertFalse(sameSnapshot(moved, stored))
    }
}

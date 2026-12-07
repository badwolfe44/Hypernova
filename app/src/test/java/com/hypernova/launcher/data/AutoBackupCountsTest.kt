package com.hypernova.launcher.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Automatic backups lists each snapshot with its item and page counts, read
// straight from the file's JSON (feature 88). The backup format is unchanged.
class AutoBackupCountsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun app(id: String, page: Int, container: ContainerType = ContainerType.WORKSPACE) = LauncherItem(
        id = id, itemType = ItemType.APP, packageName = "com.$id", className = "com.$id.Main",
        page = page, container = container
    )

    @Test
    fun `a written backup reads back its items and pages`() {
        val payload = BackupPayload(
            exportedAtEpochMs = 1_000,
            model = LauncherModel(
                pageCount = 3,
                items = listOf(app("a", 0), app("b", 2), app("c", 0, ContainerType.DOCK))
            ),
            prefs = LauncherPrefs()
        )
        assertEquals(AutoBackupCounts(items = 3, pages = 3), autoBackupCounts(json.encodeToString(payload)))
    }

    @Test
    fun `an older backup without the page count or items reads as one empty page`() {
        val raw = """{"exportedAtEpochMs":1000,"model":{"version":1},"prefs":{}}"""
        assertEquals(AutoBackupCounts(items = 0, pages = 1), autoBackupCounts(raw))
    }

    @Test
    fun `a page count out of range is clamped as a restore would`() {
        val many = """{"model":{"items":[],"pageCount":500}}"""
        assertEquals(LauncherRepository.MAX_PAGES, autoBackupCounts(many)?.pages)
        val none = """{"model":{"items":[],"pageCount":0}}"""
        assertEquals(1, autoBackupCounts(none)?.pages)
    }

    @Test
    fun `text that is not a backup has no counts`() {
        assertNull(autoBackupCounts(""))
        assertNull(autoBackupCounts("not json"))
        assertNull(autoBackupCounts("[1,2,3]"))
        assertNull(autoBackupCounts("""{"prefs":{}}"""))
    }
}

package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// Automatic backups are named layout-<ms>-<id>.json, so two taken in the
// same millisecond can't overwrite each other. Those named layout-<ms>.json
// by older builds are still listed, timed and restored.
class AutoBackupNamesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a new name carries its time and an id`() {
        val name = autoBackupName(1_700_000_000_123L, "0f8e2c1a-9b7d-4e6f-a5c3-2d1b0e9f8a7c")
        assertEquals("layout-1700000000123-0f8e2c1a-9b7d-4e6f-a5c3-2d1b0e9f8a7c.json", name)
        assertEquals(1_700_000_000_123L, autoBackupStamp(name))
    }

    @Test
    fun `an older name still reads its time`() {
        assertEquals(1_700_000_000_000L, autoBackupStamp("layout-1700000000000.json"))
    }

    @Test
    fun `other names carry no time`() {
        assertNull(autoBackupStamp("layout-1700000000000.json.new"))
        assertNull(autoBackupStamp("layout-1700000000000.json.bak"))
        assertNull(autoBackupStamp("layout-.json"))
        assertNull(autoBackupStamp("layout-12-XYZ.json"))
        assertNull(autoBackupStamp("notes.txt"))
    }

    @Test
    fun `only snapshots are listed, newest first, old and new names together`() {
        val dir = temp.newFolder("auto_backups")
        fun file(name: String) = java.io.File(dir, name).apply { writeText("{}") }
        val oldest = file("layout-1000.json")
        val middle = file(autoBackupName(2000L, "aaaa"))
        val sameMsLater = file(autoBackupName(2000L, "bbbb"))
        val newest = file("layout-3000.json")
        file("layout-4000.json.new")
        file("layout-5000.json.bak")
        file("unreadable_model.json")
        java.io.File(dir, "layout-6000.json").mkdir()

        assertEquals(listOf(newest, sameMsLater, middle, oldest), autoBackupFilesIn(dir))
    }

    @Test
    fun `a missing folder lists nothing`() {
        assertEquals(emptyList<java.io.File>(), autoBackupFilesIn(java.io.File(temp.root, "absent")))
    }
}

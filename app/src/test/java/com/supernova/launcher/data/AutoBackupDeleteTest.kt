package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// Settings > Automatic backups lets one snapshot be deleted by hand. Only a
// file in the snapshots folder goes, and the others stay.
class AutoBackupDeleteTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `deleting one snapshot leaves the others`() {
        val dir = temp.newFolder("auto_backups")
        val old = java.io.File(dir, "layout-1000.json").apply { writeText("{}") }
        val newer = java.io.File(dir, "layout-2000.json").apply { writeText("{}") }

        assertTrue(deleteAutoBackupIn(dir, old))
        assertFalse(old.exists())
        assertTrue(newer.exists())
    }

    @Test
    fun `a snapshot rotation already removed counts as gone`() {
        val dir = temp.newFolder("auto_backups")
        assertTrue(deleteAutoBackupIn(dir, java.io.File(dir, "layout-1000.json")))
    }

    @Test
    fun `a file outside the snapshots folder is left alone`() {
        val dir = temp.newFolder("auto_backups")
        val outside = temp.newFile("layout-1000.json")
        val nested = java.io.File(temp.newFolder("auto_backups", "inner"), "layout-3000.json").apply { writeText("{}") }

        assertFalse(deleteAutoBackupIn(dir, outside))
        assertTrue(outside.exists())
        assertFalse(deleteAutoBackupIn(dir, nested))
        assertTrue(nested.exists())
        assertFalse(deleteAutoBackupIn(dir, java.io.File(dir, "inner")))
    }

    @Test
    fun `the time comes from the snapshot's file name`() {
        assertEquals(1_700_000_000_000L, autoBackupStamp("layout-1700000000000.json"))
        assertNull(autoBackupStamp("notes.txt"))
    }
}

package com.hypernova.launcher.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

// After an unreadable settings store, the newest automatic backup that can
// be restored goes back in; a broken newer one doesn't stop it (B25).
class StoreRecoveryTest {

    @get:Rule
    val files = TemporaryFolder()

    @Test
    fun aBrokenNewestSnapshotFallsBackToTheLastReadableOne() = runBlocking {
        val broken = files.newFile("layout-3.json").apply { writeText("{") }
        val good = files.newFile("layout-2.json").apply { writeText("{}") }
        val older = files.newFile("layout-1.json").apply { writeText("{}") }
        val attempts = mutableListOf<String>()

        val restored = StoreRecovery.restoreLatest(listOf(broken, good, older)) { file ->
            attempts += file.name
            kotlinx.serialization.json.Json.parseToJsonElement(file.readText())
        }

        assertEquals(good, restored)
        assertEquals(listOf("layout-3.json", "layout-2.json"), attempts)
    }

    @Test
    fun noReadableSnapshotRestoresNothing() = runBlocking {
        val broken = files.newFile("layout-1.json").apply { writeText("{") }

        val restored = StoreRecovery.restoreLatest(listOf(broken)) { file ->
            kotlinx.serialization.json.Json.parseToJsonElement(file.readText())
        }

        assertNull(restored)
        assertNull(StoreRecovery.restoreLatest(emptyList()) { error("nothing to restore") })
    }
}

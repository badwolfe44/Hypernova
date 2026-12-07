package com.hypernova.launcher.ui

import com.hypernova.launcher.data.LaunchableApp
import com.hypernova.launcher.search.SearchResult
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The top search hit's shortcuts: read once per app, and a read that went
// stale (the query cleared, another top hit) never lands.
class TopHitShortcutsTest {

    private val maps = LaunchableApp("com.maps", "com.maps.Main", "Maps")
    private val mail = LaunchableApp("com.mail", "com.mail.Main", "Mail")

    private fun shortcut(app: LaunchableApp) =
        SearchResult.Shortcut(app.packageName, "s", "Shortcut", app.userSerial, icon = null)

    private class Fixture(scope: TestScope) {
        val reads = mutableListOf<String>()
        val ready = mutableListOf<List<SearchResult.Shortcut>>()
        val shortcuts = TopHitShortcuts(scope, StandardTestDispatcher(scope.testScheduler)) { app ->
            reads += app.packageName
            listOf(SearchResult.Shortcut(app.packageName, "s", "Shortcut", app.userSerial, icon = null))
        }

        fun ask(app: LaunchableApp?) = shortcuts.forApp(app) { ready += it }
    }

    @Test
    fun anAppsShortcutsAreReadOnceThenServedFromTheCache() = runTest {
        val fixture = Fixture(this)
        assertTrue(fixture.ask(maps).isEmpty())
        testScheduler.runCurrent()
        assertEquals(listOf(listOf(shortcut(maps))), fixture.ready)
        assertEquals(listOf(shortcut(maps)), fixture.ask(maps))
        assertEquals(listOf("com.maps"), fixture.reads)
    }

    @Test
    fun clearingTheQueryCancelsAReadStillRunning() = runTest {
        val fixture = Fixture(this)
        fixture.ask(maps)
        fixture.shortcuts.clear()
        testScheduler.runCurrent()
        assertTrue(fixture.ready.isEmpty())
        // Asked again, it is read afresh rather than waiting on the old read.
        assertTrue(fixture.ask(maps).isEmpty())
        testScheduler.runCurrent()
        assertEquals(listOf(listOf(shortcut(maps))), fixture.ready)
    }

    @Test
    fun anotherTopHitDropsTheLastOnesRead() = runTest {
        val fixture = Fixture(this)
        fixture.ask(maps)
        fixture.ask(mail)
        testScheduler.runCurrent()
        assertEquals(listOf(listOf(shortcut(mail))), fixture.ready)
        // Maps' read never landed, so it is asked for again.
        fixture.ask(maps)
        testScheduler.runCurrent()
        assertEquals(listOf(shortcut(maps)), fixture.ask(maps))
    }

    @Test
    fun noTopHitDropsARead() = runTest {
        val fixture = Fixture(this)
        fixture.ask(maps)
        assertTrue(fixture.ask(null).isEmpty())
        testScheduler.runCurrent()
        assertTrue(fixture.ready.isEmpty())
    }
}

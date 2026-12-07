package com.hypernova.launcher.ui

import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanTicketsTest {

    @Test
    fun aWaitEndsWhenAScanBegunAfterItEnds() = runTest {
        val scans = ScanTickets()
        val ticket = scans.current()
        val wait = async { scans.awaitAfter(ticket) }
        testScheduler.runCurrent()
        assertFalse(wait.isCompleted)
        val scan = scans.begin()
        testScheduler.runCurrent()
        assertFalse(wait.isCompleted)
        scans.end(scan)
        testScheduler.runCurrent()
        assertTrue(wait.isCompleted)
    }

    // A scan already under way when Reload asked read the apps before the
    // caches were cleared: its end doesn't count.
    @Test
    fun aScanAlreadyUnderWayDoesNotEndTheWait() = runTest {
        val scans = ScanTickets()
        val running = scans.begin()
        val ticket = scans.current()
        assertEquals(running, ticket)
        val wait = async { scans.awaitAfter(ticket) }
        scans.end(running)
        testScheduler.runCurrent()
        assertFalse(wait.isCompleted)
        scans.end(scans.begin())
        testScheduler.runCurrent()
        assertTrue(wait.isCompleted)
    }

    @Test
    fun aWaitForAnOlderTicketReturnsAtOnce() = runTest {
        val scans = ScanTickets()
        val old = scans.current()
        scans.end(scans.begin())
        scans.awaitAfter(old)
        assertEquals(1, scans.current())
    }

    // Two view models' scans overlap: the launcher's, begun after the ask,
    // ends the wait though Settings' own (cancelled with it) never ends.
    @Test
    fun anotherViewModelsScanEndsTheWait() = runTest {
        val scans = ScanTickets()
        val ticket = scans.current()
        val wait = async { scans.awaitAfter(ticket) }
        scans.begin() // Settings' scan, cancelled part way: never ended
        val launcher = scans.begin()
        testScheduler.runCurrent()
        assertFalse(wait.isCompleted)
        scans.end(launcher)
        testScheduler.runCurrent()
        assertTrue(wait.isCompleted)
    }

    // A scan ending late doesn't take the count back past a newer one's.
    @Test
    fun anOlderScanEndingLastKeepsTheNewestEnd() = runTest {
        val scans = ScanTickets()
        val first = scans.begin()
        val second = scans.begin()
        scans.end(second)
        scans.end(first)
        val wait = async { scans.awaitAfter(first) }
        testScheduler.runCurrent()
        assertTrue(wait.isCompleted)
    }
}

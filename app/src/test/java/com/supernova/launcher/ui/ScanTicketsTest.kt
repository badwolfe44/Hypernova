package com.supernova.launcher.ui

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
}

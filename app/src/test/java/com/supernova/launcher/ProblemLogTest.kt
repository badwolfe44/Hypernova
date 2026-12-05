package com.supernova.launcher

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Problems and performance (#113) reads the crash log back as it is written:
// crashes, failures carried on from, notes, and the freezes among them.
class ProblemLogTest {

    private fun caught(what: String, at: String) =
        Diagnostics.entry(what, IllegalStateException("broken"), Instant.parse(at))

    private fun note(what: String, detail: String, at: String) =
        Diagnostics.noteEntry(what, detail, Instant.parse(at))

    private fun crash(at: String) =
        "\n${SupernovaApp.CRASH_ENTRY}$at ===\nVersion: 1.0 (5)\nThread: main\n" +
            "java.lang.NullPointerException: gone\n\tat com.supernova.launcher.X.y(X.kt:1)\n"

    @Test
    fun `each kind of entry reads back with its time, name and first line`() {
        val log = caught("save to the settings store", "2026-12-01T10:00:00Z") +
            note("widget add: lost", "process 3s old\n  add id 4", "2026-12-01T11:00:00Z") +
            crash("2026-12-01T12:00:00Z")

        val entries = ProblemLog.entries(log)

        assertEquals(3, entries.size)
        assertEquals(ProblemLog.Kind.CAUGHT, entries[0].kind)
        assertEquals("save to the settings store", entries[0].what)
        assertEquals("java.lang.IllegalStateException: broken", entries[0].detail)
        assertEquals(Instant.parse("2026-12-01T10:00:00Z"), entries[0].at)
        assertEquals(ProblemLog.Kind.NOTE, entries[1].kind)
        assertEquals("widget add: lost", entries[1].what)
        assertEquals("process 3s old", entries[1].detail)
        assertEquals(ProblemLog.Kind.CRASH, entries[2].kind)
        assertEquals("", entries[2].what)
        assertEquals("java.lang.NullPointerException: gone", entries[2].detail)
        assertEquals(Instant.parse("2026-12-01T12:00:00Z"), entries[2].at)
    }

    @Test
    fun `freezes are listed apart, and each list is newest first and short`() {
        val log = buildString {
            repeat(8) { append(caught("problem $it", "2026-12-01T10:0$it:00Z")) }
            repeat(5) { append(note(MainStallWatch.STALL_NOTE, "Frozen for ${it}000 ms", "2026-12-02T10:0$it:00Z")) }
        }

        val recent = ProblemLog.recent(log)

        assertEquals(listOf("problem 7", "problem 6", "problem 5", "problem 4", "problem 3"), recent.problems.map { it.what })
        assertEquals(listOf("Frozen for 4000 ms", "Frozen for 3000 ms", "Frozen for 2000 ms"), recent.stalls.map { it.detail })
    }

    @Test
    fun `an empty or missing log has nothing, and a log trimmed mid-entry skips the stray lines`() {
        assertTrue(ProblemLog.recent("").isEmpty)
        val trimmed = "    at some.Frame(F.kt:2)\nCaused by: x\n" + caught("open app info", "2026-12-01T10:00:00Z")
        assertEquals(listOf("open app info"), ProblemLog.entries(trimmed).map { it.what })
    }

    @Test
    fun `a stamp that doesn't read leaves the time unknown, not the entry`() {
        val entry = ProblemLog.entries("\n--- yesterday caught: export\nboom\n").single()
        assertNull(entry.at)
        assertEquals("export", entry.what)
        assertEquals("boom", entry.detail)
    }

    @Test
    fun `the copied report has the heading, then each group's entries as written`() {
        val problem = caught("scheduled backup export", "2026-12-01T10:00:00Z")
        val stall = note(MainStallWatch.STALL_NOTE, "Frozen for 1200-1300 ms", "2026-12-01T11:00:00Z")
        val recent = ProblemLog.recent(problem + stall)

        val report = ProblemLog.report(listOf("Supernova 1.0", "Last start-up: 640 ms"), "Freezes", "Problems", recent)

        val lines = report.lines()
        assertEquals("Supernova 1.0", lines[0])
        assertEquals("Last start-up: 640 ms", lines[1])
        assertTrue(report.indexOf("Freezes") < report.indexOf("main thread froze"))
        assertTrue(report.indexOf("Problems") < report.indexOf("caught: scheduled backup export"))
        assertTrue(report.contains(problem.trim()))
    }

    @Test
    fun `an empty group leaves its title out of the report`() {
        val report = ProblemLog.report(listOf("Supernova 1.0"), "Freezes", "Problems", ProblemLog.recent(""))
        assertEquals("Supernova 1.0\n", report)
    }

    @Test
    fun `the start-up time is kept in memory once recorded`() {
        ProblemLog.recordStartup(640)
        assertEquals(640L, ProblemLog.lastStartupMs)
    }
}

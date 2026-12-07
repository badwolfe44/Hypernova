package com.hypernova.launcher.data

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PausedAppsTest {

    @Test
    fun aPausedWorkProfilePausesAllItsApps() {
        val paused = PausedApps(workProfiles = setOf(10L))
        assertTrue(paused.isPaused(10L, "a.b"))
        assertTrue(paused.isPaused(10L, null))
        assertFalse(paused.isPaused(0L, "a.b"))
    }

    @Test
    fun aSuspendedAppIsPausedInItsOwnProfileOnly() {
        val paused = PausedApps(suspended = setOf("0/a.b"))
        assertTrue(paused.isPaused(0L, "a.b"))
        assertFalse(paused.isPaused(10L, "a.b"))
        assertFalse(paused.isPaused(0L, "a.c"))
        assertFalse(paused.isPaused(0L, null))
    }

    @Test
    fun nothingIsPausedByDefault() {
        assertFalse(PausedApps().isPaused(0L, "a.b"))
    }

    @Test
    fun theSuspendedAreTheAppsWithTheFlag() {
        val suspended = PausedApps.suspendedKeys(
            mapOf(
                "0/a.b/a.b.Main" to ApplicationInfo.FLAG_SUSPENDED,
                "0/a.b/a.b.Other" to (ApplicationInfo.FLAG_SUSPENDED or ApplicationInfo.FLAG_SYSTEM),
                "10/a.b/a.b.Main" to 0,
                "0/c.d/c.d.Main" to ApplicationInfo.FLAG_SYSTEM
            )
        )
        assertEquals(setOf("0/a.b"), suspended)
    }
}

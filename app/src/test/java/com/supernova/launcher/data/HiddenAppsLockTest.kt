package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// App drawer's Require unlock to show hidden apps (#117): off unless the
// store says on, asks only with a screen lock and until an unlock, search
// leaves hidden apps out while locked, and an unlock ends with the
// launcher's last screen going to the background.
class HiddenAppsLockTest {

    @Test
    fun `a usage store without the switch reads as off, as before the switch`() {
        assertFalse(HiddenAppsLock.requireUnlock(mutablePreferencesOf()))
        // A store written before the switch: history, its own switches.
        assertFalse(
            HiddenAppsLock.requireUnlock(
                mutablePreferencesOf(
                    UsageKeys.launchCounts to setOf("0/com.a/Main=3"),
                    UsageKeys.searchRecents to "maps",
                    UsageKeys.keepHiddenOut to true,
                    UsageKeys.includeUsage to true
                )
            )
        )
        assertTrue(HiddenAppsLock.requireUnlock(mutablePreferencesOf(UsageKeys.hiddenAppsLock to true)))
        assertFalse(HiddenAppsLock.requireUnlock(mutablePreferencesOf(UsageKeys.hiddenAppsLock to false)))
    }

    @Test
    fun `the switch has a key of its own, outside the usage kinds`() {
        assertEquals(HiddenAppsLock.KEY_REQUIRE_UNLOCK, UsageKeys.hiddenAppsLock.name)
        assertFalse(UsageKeys.hiddenAppsLock in UsageKeys.all)
        assertTrue(UsageKeys.hiddenAppsLock.name != UsageKeys.keepHiddenOut.name)
        assertTrue(UsageKeys.hiddenAppsLock.name != UsageKeys.includeUsage.name)
    }

    @Test
    fun `clearing usage history or forgetting entries leaves the switch on`() {
        val values = mutablePreferencesOf(
            UsageKeys.launchCounts to setOf("0/com.hidden/Main=7"),
            UsageKeys.hiddenAppsLock to true
        )

        UsageData.forget(values) { true }
        UsageData.clearAll(values)

        assertTrue(HiddenAppsLock.requireUnlock(values))
    }

    @Test
    fun `it asks only with the switch on, a screen lock and no unlock yet`() {
        assertTrue(HiddenAppsLock.asks(lockOn = true, unlocked = false) { true })
        assertFalse(HiddenAppsLock.asks(lockOn = false, unlocked = false) { true })
        assertFalse(HiddenAppsLock.asks(lockOn = true, unlocked = false) { false })
        assertFalse(HiddenAppsLock.asks(lockOn = true, unlocked = true) { true })
    }

    @Test
    fun `with the switch off or unlocked, asking doesn't look up the screen lock`() {
        var looked = 0
        HiddenAppsLock.asks(lockOn = false, unlocked = false) { looked++; true }
        HiddenAppsLock.asks(lockOn = true, unlocked = true) { looked++; true }
        assertEquals(0, looked)
    }

    @Test
    fun `the screen lock is looked up once while the launcher stays in front`() {
        val session = HiddenAppsLock.Session()
        var looked = 0
        session.started()
        assertTrue(session.deviceSecure { looked++; true })
        assertTrue(session.deviceSecure { looked++; false })
        assertEquals(1, looked)

        // Off to the phone's settings and back: looked up afresh.
        session.stopped(changingConfigurations = false)
        session.started()
        assertFalse(session.deviceSecure { looked++; false })
        assertEquals(2, looked)
    }

    @Test
    fun `search offers its unlock row only while hidden apps are locked out of it`() {
        assertTrue(HiddenAppsLock.searchAsks(true, anyHidden = true, lockOn = true, unlocked = false) { true })
        // Search hidden apps off, or nothing hidden: nothing to unlock.
        assertFalse(HiddenAppsLock.searchAsks(false, anyHidden = true, lockOn = true, unlocked = false) { true })
        assertFalse(HiddenAppsLock.searchAsks(true, anyHidden = false, lockOn = true, unlocked = false) { true })
        // Switch off, already unlocked, or no screen lock: they show already.
        assertFalse(HiddenAppsLock.searchAsks(true, anyHidden = true, lockOn = false, unlocked = false) { true })
        assertFalse(HiddenAppsLock.searchAsks(true, anyHidden = true, lockOn = true, unlocked = true) { true })
        assertFalse(HiddenAppsLock.searchAsks(true, anyHidden = true, lockOn = true, unlocked = false) { false })
        // Not read yet: counted as on.
        assertTrue(HiddenAppsLock.searchAsks(true, anyHidden = true, lockOn = null, unlocked = false) { true })
    }

    @Test
    fun `search finds hidden apps unless they are locked, and a switch not read yet counts as on`() {
        assertTrue(HiddenAppsLock.searchFindsHidden(false, unlocked = false) { true })
        assertFalse(HiddenAppsLock.searchFindsHidden(true, unlocked = false) { true })
        assertTrue(HiddenAppsLock.searchFindsHidden(true, unlocked = true) { true })
        assertTrue(HiddenAppsLock.searchFindsHidden(true, unlocked = false) { false })
        assertFalse(HiddenAppsLock.searchFindsHidden(null, unlocked = false) { true })
    }

    @Test
    fun `the screen lock is only looked up when it could matter`() {
        var looked = 0
        HiddenAppsLock.searchFindsHidden(false, unlocked = false) { looked++; true }
        HiddenAppsLock.searchFindsHidden(true, unlocked = true) { looked++; true }
        assertEquals(0, looked)
    }

    @Test
    fun `an unlock lasts until the last screen goes to the background`() {
        val session = HiddenAppsLock.Session()
        session.started() // home
        session.unlock()
        assertTrue(session.unlocked)

        // Settings opens over home, home stops: still in the foreground.
        session.started()
        assertFalse(session.stopped(changingConfigurations = false))
        assertTrue(session.unlocked)

        // Settings turned: stopped only to be made again.
        assertFalse(session.stopped(changingConfigurations = true))
        session.started()
        assertTrue(session.unlocked)

        // Home pressed out of the launcher: the last screen stops.
        assertTrue(session.stopped(changingConfigurations = false))
        assertFalse(session.unlocked)
    }

    @Test
    fun `a stop without an unlock ends nothing, and stray stops don't go below none`() {
        val session = HiddenAppsLock.Session()
        assertFalse(session.stopped(changingConfigurations = false))
        session.started()
        session.unlock()
        assertTrue(session.stopped(changingConfigurations = false))
        assertFalse(session.unlocked)
        // The confirm screen's answer comes once the launcher is back.
        session.started()
        session.unlock()
        assertTrue(session.unlocked)
    }
}

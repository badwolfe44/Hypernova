package com.supernova.launcher.data

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemAppsTest {

    @Test
    fun anInstalledAppIsNotASystemApp() {
        assertFalse(SystemApps.isSystem(0))
    }

    @Test
    fun anUpdatedSystemAppIsStillOne() {
        // Only its updates can go, from App info: Uninstall has nothing to do.
        assertTrue(SystemApps.isSystem(ApplicationInfo.FLAG_SYSTEM))
        assertTrue(SystemApps.isSystem(ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
    }
}

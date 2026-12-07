package com.hypernova.launcher.ui

import android.content.pm.ActivityInfo
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeOrientationTest {

    private fun request(orientation: HomeOrientation, upsideDown: Boolean, wide: Boolean = false) =
        HomeOrientation.request(
            LauncherPrefs(homeOrientation = orientation.name, homeUpsideDown = upsideDown),
            wide
        )

    // Off by default: Auto-rotate asks for what it always did, and leaves
    // the turn to the system's own rotations.
    @Test
    fun autoRotateKeepsTheSystemsRotationsUntilUpsideDownIsOn() {
        assertEquals(false, LauncherPrefs().homeUpsideDown)
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            request(HomeOrientation.AUTO_ROTATE, upsideDown = false)
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_FULL_USER,
            request(HomeOrientation.AUTO_ROTATE, upsideDown = true)
        )
    }

    // The legacy rotation flag reads as Auto-rotate, so it reaches upside
    // down the same way.
    @Test
    fun theLegacyRotationFlagReachesUpsideDownToo() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_FULL_USER,
            HomeOrientation.request(LauncherPrefs(homeRotation = true, homeUpsideDown = true), wide = false)
        )
    }

    // The other choices ask for what they did, whatever the switch says.
    @Test
    fun theOtherChoicesIgnoreTheSwitch() {
        for (upsideDown in listOf(false, true)) {
            assertEquals(
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                request(HomeOrientation.DEFAULT, upsideDown)
            )
            assertEquals(
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
                request(HomeOrientation.DEFAULT, upsideDown, wide = true)
            )
            assertEquals(
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                request(HomeOrientation.PORTRAIT, upsideDown)
            )
            assertEquals(
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                request(HomeOrientation.LANDSCAPE, upsideDown)
            )
        }
    }

    // A store or backup from before the switch existed has no key: it
    // reads as off, and an on switch comes back from a write.
    @Test
    fun aStoreWithoutTheKeyReadsAsOff() {
        val store = mutablePreferencesOf(Pref.homeOrientation.key to "AUTO_ROTATE")
        val prefs = LauncherPreferences.decode(store)
        assertEquals(false, prefs.homeUpsideDown)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, HomeOrientation.request(prefs, wide = false))

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(homeUpsideDown = true))
        assertEquals(true, LauncherPreferences.decode(target).homeUpsideDown)
    }
}

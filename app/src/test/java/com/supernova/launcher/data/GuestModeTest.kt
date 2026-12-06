package com.supernova.launcher.data

import com.supernova.launcher.gesture.ActionShortcut
import com.supernova.launcher.gesture.GestureAction
import com.supernova.launcher.gesture.GestureDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Guest mode (#133): a file without its keys reads as off with no apps, it
// shows only the picked apps still installed, it can't start without a
// screen lock or an app, and the picker's changes touch only their keys.
class GuestModeTest {

    private val own = "com.supernova.launcher"
    private val maps = LaunchableApp("com.maps", "com.maps.Main", "Maps")
    private val camera = LaunchableApp("com.camera", "com.camera.Main", "camera")
    private val work = LaunchableApp("com.maps", "com.maps.Main", "Maps", userSerial = 10L, work = true)
    private val settings = LaunchableApp(own, "$own.SettingsLauncherAlias", "Supernova Settings")
    private val secret = LaunchableApp("com.secret", "com.secret.Main", "Secret", privateSpace = true)

    @Test
    fun `a file without the keys reads as off with no apps, as before guest mode`() {
        assertEquals(GuestMode.State(active = false, apps = emptySet()), GuestMode.decode(null, null))
        assertFalse(GuestMode.decode(null, setOf("0/com.maps/com.maps.Main")).active)
        assertEquals(emptySet<String>(), GuestMode.decode(true, null).apps)
        assertTrue(GuestMode.decode(true, setOf("0/com.maps/com.maps.Main")).active)
        // A blank entry is no app.
        assertEquals(setOf("0/com.maps/com.maps.Main"), GuestMode.decode(false, setOf("", "0/com.maps/com.maps.Main")).apps)
    }

    @Test
    fun `keys follow the hidden-apps list, one per activity and profile`() {
        assertEquals("0/com.maps/com.maps.Main", GuestMode.key(maps))
        assertEquals("10/com.maps/com.maps.Main", GuestMode.key(work))
    }

    @Test
    fun `it shows only picked apps still installed, in label order`() {
        val picked = setOf(GuestMode.key(maps), GuestMode.key(camera), "0/com.gone/com.gone.Main")
        assertEquals(listOf(camera, maps), GuestMode.shown(listOf(maps, work, camera), picked, own))
        assertEquals(emptyList<LaunchableApp>(), GuestMode.shown(listOf(maps, camera), emptySet(), own))
    }

    @Test
    fun `the launcher itself and the private space never show or get offered`() {
        val all = listOf(maps, settings, secret)
        val picked = all.map(GuestMode::key).toSet()
        assertEquals(listOf(maps), GuestMode.shown(all, picked, own))
        assertEquals(listOf(maps), GuestMode.pickable(all, own))
    }

    @Test
    fun `it starts only with a screen lock and an app to show`() {
        assertEquals(GuestMode.Start.OK, GuestMode.canStart(deviceSecure = true, shownCount = 2))
        assertEquals(GuestMode.Start.NO_SCREEN_LOCK, GuestMode.canStart(deviceSecure = false, shownCount = 2))
        assertEquals(GuestMode.Start.NO_SCREEN_LOCK, GuestMode.canStart(deviceSecure = false, shownCount = 0))
        assertEquals(GuestMode.Start.NO_APPS, GuestMode.canStart(deviceSecure = true, shownCount = 0))
    }

    @Test
    fun `the picker's changes leave keys it didn't show alone`() {
        val hiddenSince = "0/com.hidden/com.hidden.Main"
        val picked = setOf(GuestMode.key(maps), hiddenSince)
        val saved = GuestMode.withChanges(picked, mapOf(GuestMode.key(maps) to false, GuestMode.key(camera) to true))
        assertEquals(setOf(hiddenSince, GuestMode.key(camera)), saved)
    }

    @Test
    fun `the Start guest mode action is offered and decodes`() {
        assertTrue(GestureAction.GUEST_MODE in GestureDefaults.pickerActions)
        assertTrue(GestureAction.GUEST_MODE in ActionShortcut.choices)
        assertEquals(GestureAction.GUEST_MODE, GestureAction.fromName("GUEST_MODE"))
        val encoded = ActionShortcut.encode(GestureAction.GUEST_MODE)
        assertEquals(GestureAction.GUEST_MODE, ActionShortcut.decode(encoded)?.action)
    }
}

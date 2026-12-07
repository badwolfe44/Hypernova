package com.hypernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.gesture.Gesture
import com.hypernova.launcher.gesture.GestureAction
import com.hypernova.launcher.gesture.GestureBinding
import com.hypernova.launcher.gesture.GestureDefaults
import com.hypernova.launcher.gesture.NovaGestures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

// The Nova-style gesture preset's Undo: what was stored before the preset is
// put back exactly, keys that had never been written included.
class NovaGesturesUndoTest {

    private val preset = NovaGestures.bindings.map { (gesture, binding) ->
        gesture.name to GestureDefaults.encode(gesture, binding)
    }.toMap()
    private val presetHome = GestureDefaults.encodeBinding(NovaGestures.homeButton)

    // Snapshot, apply, restore: as setGestures and restoreGestures do it.
    private fun applyAndUndo(target: androidx.datastore.preferences.core.MutablePreferences) {
        val before = LauncherPreferences.gestureSnapshot(target)
        LauncherPreferences.writeGestures(target, preset, presetHome, NovaGestures.homeSearch)
        LauncherPreferences.restoreGestures(target, before)
    }

    @Test
    fun yourOwnGesturesAndHomeButtonComeBack() {
        val own = setOf(
            GestureDefaults.encode(Gesture.SWIPE_LEFT, GestureBinding(GestureAction.OPEN_SEARCH)),
            GestureDefaults.encode(Gesture.DOUBLE_TAP, GestureBinding(GestureAction.LOCK_SCREEN)),
            // An entry this build can't read stays as it was too.
            "SOME_FUTURE_GESTURE:SOMETHING"
        )
        val target = mutablePreferencesOf(
            Pref.gestureBindings.key to own,
            Pref.homeButtonAction.key to "OPEN_DRAWER",
            Pref.homeSearch.key to false,
            Pref.dockEnabled.key to true
        )
        val original = target.toPreferences()
        applyAndUndo(target)
        assertEquals(original, target.toPreferences())
    }

    // A fresh install has never written the gesture keys: the Undo leaves
    // them unwritten again, so they read their defaults as before.
    @Test
    fun keysNeverWrittenAreUnwrittenAgain() {
        val target = mutablePreferencesOf()
        applyAndUndo(target)
        assertNull(target[Pref.gestureBindings.key])
        assertNull(target[Pref.homeButtonAction.key])
        assertNull(target[Pref.homeSearch.key])
        assertEquals(LauncherPrefs(), LauncherPreferences.decode(target))
    }

    // The legacy home-search switch, from before the Home button had its own
    // action, comes back with the empty action that defers to it.
    @Test
    fun theLegacyHomeSearchSwitchComesBack() {
        val target = mutablePreferencesOf(
            Pref.homeButtonAction.key to "",
            Pref.homeSearch.key to true
        )
        applyAndUndo(target)
        assertEquals("", target[Pref.homeButtonAction.key])
        assertEquals(true, target[Pref.homeSearch.key])
        assertFalse(target.asMap().containsKey(Pref.gestureBindings.key))
    }
}

package com.hypernova.launcher.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaGesturesTest {

    private fun stored(map: Map<Gesture, GestureBinding>): Set<String> =
        map.map { (gesture, binding) -> GestureDefaults.encode(gesture, binding) }.toSet()

    // The preset names every gesture, so applying it also clears the ones Nova
    // leaves unbound rather than leaving the user's own behind.
    @Test
    fun coversEveryGesture() {
        assertEquals(Gesture.entries.toSet(), NovaGestures.bindings.keys)
    }

    // Hypernova's own defaults already match Nova on swipe up and down; the
    // two-finger swipes, the pinches and the Home button are what differ.
    @Test
    fun aFreshInstallDiffersOnFiveThings() {
        val changes = NovaGestures.changes(emptySet(), homeButtonAction = "OPEN_DRAWER", homeSearch = false)
        assertEquals(
            setOf(
                Gesture.TWO_FINGER_SWIPE_UP, Gesture.TWO_FINGER_SWIPE_DOWN,
                Gesture.PINCH_IN, Gesture.PINCH_OUT, null
            ),
            changes.map { it.gesture }.toSet()
        )
        val home = changes.single { it.gesture == null }
        assertEquals(GestureAction.OPEN_DRAWER, home.from.action)
        assertEquals(GestureAction.OPEN_SEARCH, home.to.action)
        assertEquals(GestureAction.OPEN_SETTINGS, changes.single { it.gesture == Gesture.TWO_FINGER_SWIPE_UP }.to.action)
        assertEquals(GestureAction.RECENTS, changes.single { it.gesture == Gesture.PINCH_OUT }.to.action)
    }

    // Once applied there is nothing left to change, so the row can say so.
    @Test
    fun appliedLeavesNothingToChange() {
        val applied = stored(NovaGestures.bindings)
        val homeAction = GestureDefaults.encodeBinding(NovaGestures.homeButton)
        assertTrue(NovaGestures.changes(applied, homeAction, NovaGestures.homeSearch).isEmpty())
    }

    // The Home button from before it had its own action: the old search switch.
    @Test
    fun theLegacyHomeSearchSwitchCountsAsSearch() {
        val applied = stored(NovaGestures.bindings)
        assertTrue(NovaGestures.changes(applied, homeButtonAction = "", homeSearch = true).isEmpty())
        val changes = NovaGestures.changes(applied, homeButtonAction = "", homeSearch = false)
        assertEquals(listOf<Gesture?>(null), changes.map { it.gesture })
    }

    // A gesture the user gave to something else is reported, and an app
    // launch counts as different even though its action name is shared.
    @Test
    fun yourOwnBindingsShowAsChanges() {
        val own = NovaGestures.bindings + mapOf(
            Gesture.SWIPE_LEFT to GestureBinding(GestureAction.OPEN_SEARCH),
            Gesture.DOUBLE_TAP to GestureBinding(GestureAction.LAUNCH_APP, payload = "com.a/com.a.Main@0", label = "A")
        )
        val changes = NovaGestures.changes(stored(own), GestureDefaults.encodeBinding(NovaGestures.homeButton), true)
        assertEquals(setOf<Gesture?>(Gesture.SWIPE_LEFT, Gesture.DOUBLE_TAP), changes.map { it.gesture }.toSet())
        assertEquals(GestureAction.NONE, changes.single { it.gesture == Gesture.DOUBLE_TAP }.to.action)
        assertEquals("A", changes.single { it.gesture == Gesture.DOUBLE_TAP }.from.label)
    }

    @Test
    fun theHomeButtonIsSearchAndMirrorsTheLegacySwitch() {
        assertEquals(GestureAction.OPEN_SEARCH, NovaGestures.homeButton.action)
        assertTrue(NovaGestures.homeSearch)
    }
}

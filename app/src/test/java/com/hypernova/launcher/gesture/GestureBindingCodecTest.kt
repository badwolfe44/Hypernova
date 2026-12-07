package com.hypernova.launcher.gesture

import org.junit.Assert.assertEquals
import org.junit.Test

class GestureBindingCodecTest {

    private fun roundTrip(binding: GestureBinding): GestureBinding? =
        GestureDefaults.decode(setOf(GestureDefaults.encode(Gesture.DOUBLE_TAP, binding)))[Gesture.DOUBLE_TAP]

    // An app's shortcut screen hands back an intent, and its URI is full of
    // ':'s - the field separator - which used to cut it short.
    @Test
    fun intentUriPayloadSurvives() {
        val binding = GestureBinding(
            GestureAction.LAUNCH_INTENT,
            payload = "intent:tel:5551234#Intent;action=android.intent.action.CALL;end",
            label = "Call: Mom"
        )
        assertEquals(binding, roundTrip(binding))
    }

    @Test
    fun percentSignsSurvive() {
        val binding = GestureBinding(GestureAction.LAUNCH_APP, payload = "com.a/com.a.Main@0", label = "100% %3A app")
        assertEquals(binding, roundTrip(binding))
    }

    // Written before payloads were escaped: a label with ':' in it (every
    // "App: Shortcut" label) was already fine, as the label is the last field.
    @Test
    fun entriesWrittenBeforeEscapingStillDecode() {
        val stored = "DOUBLE_TAP:LAUNCH_SHORTCUT:com.a|chat@s.whatsapp.net@0:Chrome: New tab"
        val decoded = GestureDefaults.decode(setOf(stored))
        assertEquals(
            GestureBinding(GestureAction.LAUNCH_SHORTCUT, "com.a|chat@s.whatsapp.net@0", "Chrome: New tab"),
            decoded[Gesture.DOUBLE_TAP]
        )
    }

    // Nothing to escape: written exactly as before, so older builds read it.
    @Test
    fun plainFieldsAreWrittenAsTheyAre() {
        val binding = GestureBinding(GestureAction.LAUNCH_APP, payload = "com.a/com.a.Main@0", label = "Calculator")
        val encoded = GestureDefaults.encode(Gesture.DOUBLE_TAP, binding)
        assertEquals("DOUBLE_TAP:LAUNCH_APP:com.a/com.a.Main@0:Calculator", encoded)
    }

    // An entry from before escaping keeps a literal "%3A" (a URL-encoded
    // shortcut id) as it was.
    @Test
    fun oldEntriesAreNotUnescaped() {
        val decoded = GestureDefaults.decode(setOf("DOUBLE_TAP:LAUNCH_SHORTCUT:com.a|id%3Ax@0:Maps"))
        assertEquals("com.a|id%3Ax@0", decoded[Gesture.DOUBLE_TAP]?.payload)
    }

    @Test
    fun aValueThatStartsWithTheMarkerSurvives() {
        val binding = GestureBinding(GestureAction.LAUNCH_APP, payload = "com.a/com.a.Main@0", label = "~tilde app")
        assertEquals(binding, roundTrip(binding))
    }

    // The Home button's action is a binding with no gesture before it (#394).
    @Test
    fun theHomeButtonOpensTheAppItWasGiven() {
        val app = GestureBinding(GestureAction.LAUNCH_APP, payload = "com.a/com.a.Main@10", label = "Work: 100%")
        assertEquals(app, HomeButtonAction.effective(GestureDefaults.encodeBinding(app), homeSearch = false))
        val intent = GestureBinding(GestureAction.LAUNCH_INTENT, payload = "intent:tel:555#Intent;end", label = "Mom")
        assertEquals(intent, HomeButtonAction.effective(GestureDefaults.encodeBinding(intent), homeSearch = false))
    }

    // Stores from before it could: an action's name alone, or nothing but
    // the old search switch.
    @Test
    fun theHomeButtonsOldValuesStillRead() {
        assertEquals("OPEN_DRAWER", GestureDefaults.encodeBinding(GestureBinding(GestureAction.OPEN_DRAWER)))
        assertEquals(GestureBinding(GestureAction.OPEN_DRAWER), HomeButtonAction.effective("OPEN_DRAWER", true))
        assertEquals(GestureBinding(GestureAction.OPEN_SEARCH), HomeButtonAction.effective("", true))
        assertEquals(GestureBinding(GestureAction.NONE), HomeButtonAction.effective("", false))
        assertEquals(GestureBinding(GestureAction.NONE), HomeButtonAction.effective("LAUNCH_APP", false))
    }

    // The home button offers every launcher action a gesture can run, the
    // four it always had among them, and each one it offers is stored and
    // read back as itself.
    @Test
    fun theHomeButtonOffersWhatAGestureDoes() {
        assertEquals(GestureDefaults.pickerActions, HomeButtonAction.choices)
        for (old in listOf(
            GestureAction.OPEN_SEARCH, GestureAction.OPEN_DRAWER,
            GestureAction.EXPAND_NOTIFICATIONS, GestureAction.DEFAULT_PAGE
        )) {
            assert(old in HomeButtonAction.choices)
        }
        for (action in listOf(GestureAction.RECENTS, GestureAction.LOCK_SCREEN, GestureAction.QUICK_SETTINGS, GestureAction.TOGGLE_DOCK)) {
            assert(action in HomeButtonAction.choices)
        }
        for (action in HomeButtonAction.choices.filterNot { it.needsPayload }) {
            val stored = GestureDefaults.encodeBinding(GestureBinding(action))
            assertEquals(GestureBinding(action), HomeButtonAction.effective(stored, homeSearch = false))
        }
    }

    // Widening the list changes no default: an unset home button still derives
    // from the old search switch.
    @Test
    fun theHomeButtonsDefaultIsUnchanged() {
        assertEquals(GestureBinding(GestureAction.OPEN_SEARCH), HomeButtonAction.effective("", homeSearch = true))
    }

    @Test
    fun pickerNeverOffersTheSavedSearchAction() {
        assert(GestureAction.SEARCH_QUERY !in GestureDefaults.pickerActions)
        assert(GestureAction.NONE !in GestureDefaults.pickerActions)
        assert(GestureAction.JUMP_TO_PAGE in GestureDefaults.pickerActions)
    }

    // Gesture lists saved before the three-finger swipes (#97), in prefs or
    // a backup, have no entries for them: they read as Nothing, and the
    // rest of the list as it was.
    @Test
    fun listsFromBeforeThreeFingerSwipesStillDecode() {
        val decoded = GestureDefaults.decode(setOf("TWO_FINGER_SWIPE_DOWN:LOCK_SCREEN", "SWIPE_UP:OPEN_SETTINGS"))
        assertEquals(GestureBinding(GestureAction.NONE), decoded[Gesture.THREE_FINGER_SWIPE_UP])
        assertEquals(GestureBinding(GestureAction.NONE), decoded[Gesture.THREE_FINGER_SWIPE_DOWN])
        assertEquals(GestureBinding(GestureAction.LOCK_SCREEN), decoded[Gesture.TWO_FINGER_SWIPE_DOWN])
        assertEquals(GestureBinding(GestureAction.OPEN_SETTINGS), decoded[Gesture.SWIPE_UP])
        assertEquals(GestureBinding(GestureAction.NONE), GestureDefaults.decode(emptySet())[Gesture.THREE_FINGER_SWIPE_DOWN])
    }

    @Test
    fun threeFingerSwipesSaveAndReadBack() {
        val app = GestureBinding(GestureAction.LAUNCH_APP, payload = "com.a/com.a.Main@0", label = "Camera")
        val stored = setOf(
            GestureDefaults.encode(Gesture.THREE_FINGER_SWIPE_UP, app),
            GestureDefaults.encode(Gesture.THREE_FINGER_SWIPE_DOWN, GestureBinding(GestureAction.LOCK_SCREEN))
        )
        assertEquals(
            setOf("THREE_FINGER_SWIPE_UP:LAUNCH_APP:com.a/com.a.Main@0:Camera", "THREE_FINGER_SWIPE_DOWN:LOCK_SCREEN"),
            stored
        )
        val decoded = GestureDefaults.decode(stored)
        assertEquals(app, decoded[Gesture.THREE_FINGER_SWIPE_UP])
        assertEquals(GestureBinding(GestureAction.LOCK_SCREEN), decoded[Gesture.THREE_FINGER_SWIPE_DOWN])
        // Every other gesture keeps its default.
        assertEquals(GestureBinding(GestureAction.OPEN_DRAWER), decoded[Gesture.SWIPE_UP])
        assertEquals(GestureBinding(GestureAction.NONE), decoded[Gesture.TWO_FINGER_SWIPE_UP])
    }

    // Off unless you bind them.
    @Test
    fun threeFingerSwipesDefaultToNothing() {
        assertEquals(GestureBinding(GestureAction.NONE), GestureDefaults.bindings[Gesture.THREE_FINGER_SWIPE_UP])
        assertEquals(GestureBinding(GestureAction.NONE), GestureDefaults.bindings[Gesture.THREE_FINGER_SWIPE_DOWN])
        assertEquals(Gesture.entries.toSet(), GestureDefaults.bindings.keys)
    }
}

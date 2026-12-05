package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// B35 and B134: a stored direct call from an untrusted source becomes a dial.
class StoredIntentsTest {

    private val call = "tel:0900123#Intent;action=android.intent.action.CALL;launchFlags=0x10000000;end"
    private val callLast = "tel:0900123#Intent;action=android.intent.action.CALL;end"
    private val callButton = "#Intent;action=android.intent.action.CALL_BUTTON;end"

    @Test
    fun `a direct call becomes a dial, wherever the action sits`() {
        assertEquals(
            "tel:0900123#Intent;action=android.intent.action.DIAL;launchFlags=0x10000000;end",
            StoredIntents.dialInsteadOfCall(call)
        )
        assertEquals("tel:0900123#Intent;action=android.intent.action.DIAL;end", StoredIntents.dialInsteadOfCall(callLast))
    }

    @Test
    fun `other actions are left alone`() {
        assertFalse(StoredIntents.isDirectCall(callButton))
        assertEquals(callButton, StoredIntents.dialInsteadOfCall(callButton))
        assertTrue(StoredIntents.isDirectCall(call))
    }

    @Test
    fun `a layout is rewritten only where it holds a direct call`() {
        val app = LauncherItem(id = "a", itemType = ItemType.APP, packageName = "com.a")
        val shortcut = LauncherItem(id = "s", itemType = ItemType.SHORTCUT, intentUri = call)
        val clean = listOf(app)
        assertSame(clean, StoredIntents.withoutDirectCalls(clean))
        val fixed = StoredIntents.withoutDirectCalls(listOf(app, shortcut))
        assertEquals(app, fixed[0])
        assertFalse(StoredIntents.isDirectCall(fixed[1].intentUri!!))
    }

    @Test
    fun `an escaped call action is caught as Android would read it`() {
        val escaped = "tel:0900123#Intent;action=android.intent.action.CAL%4C;end"
        assertTrue(StoredIntents.isDirectCall(escaped))
        assertEquals(
            "tel:0900123#Intent;action=android.intent.action.DIAL;end",
            StoredIntents.dialInsteadOfCall(escaped)
        )
        val allEscaped = "#Intent;action=%61ndroid.intent.action.CALL;launchFlags=0x10000000;end"
        assertTrue(StoredIntents.isDirectCall(allEscaped))
        // Other actions, escaped or not, and broken escapes stay as written.
        val other = "#Intent;action=android.intent.action.CALL%5FBUTTON;end"
        assertFalse(StoredIntents.isDirectCall(other))
        assertEquals(other, StoredIntents.dialInsteadOfCall(other))
        assertEquals("a%zzb%4", StoredIntents.percentDecoded("a%zzb%4"))
        // A second action straight after the first: Android keeps the last.
        val twice = "#Intent;action=android.intent.action.DIAL;action=android.intent.action.CALL;end"
        assertTrue(StoredIntents.isDirectCall(twice))
        assertFalse(StoredIntents.isDirectCall(StoredIntents.dialInsteadOfCall(twice)))
    }

    @Test
    fun `an escaped call in a gesture binding is caught through the binding's own escaping`() {
        val escaped = "tel:0900123#Intent;action=android.intent.action.CAL%4C;end"
        val binding = com.supernova.launcher.gesture.GestureBinding(
            com.supernova.launcher.gesture.GestureAction.LAUNCH_INTENT, escaped, "Call"
        )
        val stored = com.supernova.launcher.gesture.GestureDefaults.encode(
            com.supernova.launcher.gesture.Gesture.DOUBLE_TAP, binding
        )
        val fixed = StoredIntents.prefsWithoutDirectCalls(LauncherPrefs(gestureBindings = setOf(stored)))
        val payload = com.supernova.launcher.gesture.GestureDefaults.decode(fixed.gestureBindings)
            .getValue(com.supernova.launcher.gesture.Gesture.DOUBLE_TAP).payload!!
        assertFalse(StoredIntents.isDirectCall(payload))
    }

    @Test
    fun `an icon's swipe actions are rewritten too`() {
        val swiped = LauncherItem(
            id = "a", itemType = ItemType.APP, packageName = "com.a",
            swipeAction = call, swipeActionDown = "com.b/.Main@0"
        )
        val fixed = StoredIntents.withoutDirectCalls(listOf(swiped)).single()
        assertFalse(StoredIntents.isDirectCall(fixed.swipeAction!!))
        assertEquals("com.b/.Main@0", fixed.swipeActionDown)
    }

    @Test
    fun `feed card targets and actions are rewritten`() {
        val card = com.supernova.launcher.feed.FeedCard(
            id = "c", featuredTarget = callLast,
            actions = listOf(com.supernova.launcher.feed.CardAction(type = "intent", target = call))
        )
        val fixed = StoredIntents.cardsWithoutDirectCalls(listOf(card)).single()
        assertFalse(StoredIntents.isDirectCall(fixed.featuredTarget!!))
        assertFalse(StoredIntents.isDirectCall(fixed.actions.single().target))
        val clean = listOf(com.supernova.launcher.feed.FeedCard(id = "d"))
        assertSame(clean, StoredIntents.cardsWithoutDirectCalls(clean))
    }

    @Test
    fun `gesture and Home button bindings from a backup dial instead of calling`() {
        val binding = com.supernova.launcher.gesture.GestureBinding(
            com.supernova.launcher.gesture.GestureAction.LAUNCH_INTENT, call, "Call"
        )
        val gesture = com.supernova.launcher.gesture.GestureDefaults.encode(
            com.supernova.launcher.gesture.Gesture.DOUBLE_TAP, binding
        )
        val home = com.supernova.launcher.gesture.GestureDefaults.encodeBinding(binding)
        val prefs = LauncherPrefs(gestureBindings = setOf(gesture, "SWIPE_UP:OPEN_DRAWER"), homeButtonAction = home)
        val fixed = StoredIntents.prefsWithoutDirectCalls(prefs)
        val decoded = com.supernova.launcher.gesture.GestureDefaults.decode(fixed.gestureBindings)
        val payload = decoded.getValue(com.supernova.launcher.gesture.Gesture.DOUBLE_TAP).payload!!
        assertFalse(StoredIntents.isDirectCall(payload))
        assertTrue(payload.contains(";action=android.intent.action.DIAL;"))
        assertTrue("SWIPE_UP:OPEN_DRAWER" in fixed.gestureBindings)
        val homeBinding = com.supernova.launcher.gesture.GestureDefaults.decodeBinding(fixed.homeButtonAction)
        assertFalse(StoredIntents.isDirectCall(homeBinding.payload!!))
        val clean = LauncherPrefs()
        assertSame(clean, StoredIntents.prefsWithoutDirectCalls(clean))
    }

    @Test
    fun `a Back button binding from a backup dials instead of calling`() {
        val binding = com.supernova.launcher.gesture.GestureBinding(
            com.supernova.launcher.gesture.GestureAction.LAUNCH_INTENT, call, "Call"
        )
        val back = com.supernova.launcher.gesture.GestureDefaults.encodeBinding(binding)
        val fixed = StoredIntents.prefsWithoutDirectCalls(LauncherPrefs(backButtonAction = back))
        val backBinding = com.supernova.launcher.gesture.GestureDefaults.decodeBinding(fixed.backButtonAction)
        assertFalse(StoredIntents.isDirectCall(backBinding.payload!!))
        assertTrue(backBinding.payload!!.contains(";action=android.intent.action.DIAL;"))
    }
}

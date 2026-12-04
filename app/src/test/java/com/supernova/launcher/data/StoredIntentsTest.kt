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
}

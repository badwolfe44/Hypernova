package com.supernova.launcher.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ActionShortcutTest {

    @Test
    fun encodeDecodeRoundTripsAPayloadlessAction() {
        val uri = ActionShortcut.encode(GestureAction.OPEN_DRAWER)
        assertEquals("supernova://action/OPEN_DRAWER", uri)
        val decoded = ActionShortcut.decode(uri)
        assertEquals(GestureAction.OPEN_DRAWER, decoded?.action)
        assertNull(decoded?.payload)
    }

    @Test
    fun encodeDecodeCarriesAPayload() {
        val uri = ActionShortcut.encode(GestureAction.JUMP_TO_PAGE, "2")
        val decoded = ActionShortcut.decode(uri)
        assertEquals(GestureAction.JUMP_TO_PAGE, decoded?.action)
        assertEquals("2", decoded?.payload)
    }

    // A folder's Open first app: the first is place 0, and a payload of "0"
    // is a payload; one saved with none still decodes (the first).
    @Test
    fun folderItemCarriesItsPlace() {
        val decoded = ActionShortcut.decode(ActionShortcut.encode(GestureAction.LAUNCH_FOLDER_ITEM, "0"))
        assertEquals(GestureAction.LAUNCH_FOLDER_ITEM, decoded?.action)
        assertEquals("0", decoded?.payload)
        val bare = ActionShortcut.decode("supernova://action/LAUNCH_FOLDER_ITEM")
        assertEquals(GestureAction.LAUNCH_FOLDER_ITEM, bare?.action)
        assertNull(bare?.payload)
    }

    // The folder is the icon the swipe is on, so neither the gesture, Home
    // and Back pickers nor the standalone action list offer it.
    @Test
    fun folderItemIsOnlyOfferedOnAFolderIcon() {
        assertFalse(GestureAction.LAUNCH_FOLDER_ITEM in GestureDefaults.pickerActions)
        assertFalse(GestureAction.LAUNCH_FOLDER_ITEM in HomeButtonAction.choices)
        assertFalse(GestureAction.LAUNCH_FOLDER_ITEM in BackButtonAction.choices)
        assertFalse(GestureAction.LAUNCH_FOLDER_ITEM in ActionShortcut.choices)
    }

    // Swipe actions saved before Open first app still decode as they were,
    // and a newer backup's action this version doesn't know reads as Nothing.
    @Test
    fun olderAndNewerSwipeActionsStillDecode() {
        assertEquals(GestureAction.OPEN_DRAWER, ActionShortcut.decode("supernova://action/OPEN_DRAWER")?.action)
        assertEquals("3", ActionShortcut.decode("supernova://action/JUMP_TO_PAGE?p=3")?.payload)
        assertEquals(GestureAction.NONE, ActionShortcut.decode("supernova://action/SOME_LATER_ACTION?p=1")?.action)
        assertEquals(GestureAction.NONE, GestureDefaults.decodeBinding("SOME_LATER_ACTION").action)
    }

    @Test
    fun decodeReturnsNullForForeignUris() {
        assertNull(ActionShortcut.decode(null))
        assertNull(ActionShortcut.decode("https://example.com"))
        assertNull(ActionShortcut.decode("intent:#Intent;action=android.intent.action.VIEW;end"))
    }

    @Test
    fun payloadActionWithoutPayloadDecodesToNull() {
        // A page-jump with no page index is meaningless; decode rejects it so
        // launchItem falls through rather than jumping nowhere.
        assertNull(ActionShortcut.decode("supernova://action/JUMP_TO_PAGE"))
    }

    @Test
    fun unknownActionNameDecodesToNoneBinding() {
        val decoded = ActionShortcut.decode("supernova://action/NOT_A_REAL_ACTION")
        assertEquals(GestureAction.NONE, decoded?.action)
    }

    @Test
    fun privateSpaceIsOfferedOnlyWithAPrivateSpace() {
        val withSpace = ActionShortcut.offered(ActionShortcut.choices, hasPrivateSpace = true)
        val without = ActionShortcut.offered(ActionShortcut.choices, hasPrivateSpace = false)
        assertEquals(ActionShortcut.choices, withSpace)
        assertEquals(ActionShortcut.choices - GestureAction.PRIVATE_SPACE, without)
        assert(GestureAction.PRIVATE_SPACE in GestureDefaults.pickerActions)
    }

    @Test
    fun choicesAreAllRenderableAndPayloadless() {
        // Everything offered as a standalone icon must be launchable with no
        // target; payload actions are added through their own target pickers.
        ActionShortcut.choices.forEach { action ->
            val uri = ActionShortcut.encode(action)
            assertEquals(action, ActionShortcut.decode(uri)?.action)
        }
    }
}

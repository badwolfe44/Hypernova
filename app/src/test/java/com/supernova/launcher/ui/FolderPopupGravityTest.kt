package com.supernova.launcher.ui

import android.view.Gravity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FolderPopupGravityTest {

    // Off is what it always was: the card in the middle of the screen.
    @Test
    fun theCardIsCentredByDefault() {
        assertEquals(Gravity.CENTER, FolderPopup.immersiveGravity(alignBottom = false))
    }

    // On rests it along the bottom edge, still centred across.
    @Test
    fun alignedToTheBottomItSitsAtTheBottomEdge() {
        val gravity = FolderPopup.immersiveGravity(alignBottom = true)
        assertEquals(Gravity.BOTTOM, gravity and Gravity.VERTICAL_GRAVITY_MASK)
        assertEquals(Gravity.CENTER_HORIZONTAL, gravity and Gravity.HORIZONTAL_GRAVITY_MASK)
        assertNotEquals(Gravity.CENTER, gravity)
    }
}

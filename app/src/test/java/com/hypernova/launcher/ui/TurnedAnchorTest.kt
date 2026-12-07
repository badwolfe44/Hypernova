package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnedAnchorTest {

    // The pill's turns, either way round, stand it up; an upright view, or
    // one turned half over, is not turned for a menu's purposes.
    @Test
    fun quarterTurnsAreTheOnlyTurnsCounted() {
        assertTrue(TurnedAnchor.isQuarterTurn(-90f))
        assertTrue(TurnedAnchor.isQuarterTurn(90f))
        assertTrue(TurnedAnchor.isQuarterTurn(270f))
        assertTrue(TurnedAnchor.isQuarterTurn(-270f))
        assertFalse(TurnedAnchor.isQuarterTurn(0f))
        assertFalse(TurnedAnchor.isQuarterTurn(180f))
        assertFalse(TurnedAnchor.isQuarterTurn(-180f))
        assertFalse(TurnedAnchor.isQuarterTurn(12f))
    }

    // A pill beside a left-edge dock: the menu opens to its right, over the
    // page, never back over the pill or the dock column.
    @Test
    fun aPillOnTheLeftOpensItsMenuToTheRight() {
        val left = TurnedAnchor.besideLeft(
            anchorLeft = 80, anchorRight = 128, cardWidth = 300, windowWidth = 1600, edge = 8, gap = 2
        )
        assertEquals(130, left)
    }

    // Beside a right-edge dock: to its left.
    @Test
    fun aPillOnTheRightOpensItsMenuToTheLeft() {
        val left = TurnedAnchor.besideLeft(
            anchorLeft = 1472, anchorRight = 1520, cardWidth = 300, windowWidth = 1600, edge = 8, gap = 2
        )
        assertEquals(1472 - 2 - 300, left)
    }

    // No room on either side: the roomier one, kept on the screen.
    @Test
    fun noRoomEitherSideTakesTheRoomierOneOnScreen() {
        val left = TurnedAnchor.besideLeft(
            anchorLeft = 100, anchorRight = 148, cardWidth = 400, windowWidth = 360, edge = 8, gap = 2
        )
        assertEquals(8, left)
    }

    // Level with the pill's middle; a card taller than the room under the
    // middle is pushed back up inside the bars.
    @Test
    fun theMenuStandsLevelWithThePillsMiddle() {
        assertEquals(400 - 100, TurnedAnchor.besideTop(200, 600, 200, 32, 760))
        assertEquals(760 - 300, TurnedAnchor.besideTop(600, 760, 300, 32, 760))
        assertEquals(32, TurnedAnchor.besideTop(0, 40, 300, 32, 760))
    }
}

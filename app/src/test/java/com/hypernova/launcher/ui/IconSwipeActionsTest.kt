package com.hypernova.launcher.ui

import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import com.hypernova.launcher.ui.IconSwipeActions.Offered
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconSwipeActionsTest {
    private fun app(
        up: String? = null,
        upLabel: String? = null,
        down: String? = null,
        downLabel: String? = null
    ) = LauncherItem(
        id = "a",
        itemType = ItemType.APP,
        swipeAction = up,
        swipeLabel = upLabel,
        swipeActionDown = down,
        swipeLabelDown = downLabel
    )

    @Test
    fun noSwipesOffersNothing() {
        assertTrue(IconSwipeActions.offered(app()).isEmpty())
    }

    @Test
    fun eachBoundSwipeIsOfferedWithItsName() {
        val item = app(up = "com.cam/.Main", upLabel = "Camera", down = "com.mail/.Inbox", downLabel = "Mail")
        assertEquals(listOf(Offered(false, "Camera"), Offered(true, "Mail")), IconSwipeActions.offered(item))
    }

    @Test
    fun onlyTheBoundDirectionIsOffered() {
        assertEquals(listOf(Offered(true, "Mail")), IconSwipeActions.offered(app(down = "x/.Y", downLabel = "Mail")))
        assertEquals(listOf(Offered(false, "Camera")), IconSwipeActions.offered(app(up = "x/.Y", upLabel = "Camera")))
    }

    @Test
    fun aLabelOnItsOwnOffersNothing() {
        assertTrue(IconSwipeActions.offered(app(upLabel = "Camera", downLabel = "Mail")).isEmpty())
    }

    @Test
    fun aSwipeSavedWithoutANameHasNoLabel() {
        assertEquals(listOf(Offered(false, null)), IconSwipeActions.offered(app(up = "x/.Y")))
        assertEquals(listOf(Offered(true, null)), IconSwipeActions.offered(app(down = "x/.Y", downLabel = "  ")))
    }

    @Test
    fun swipeToOpenFolderKeepsItsSwipeUpForOpenFolder() {
        val folder = LauncherItem(
            id = "f",
            itemType = ItemType.FOLDER,
            swipeAction = "x/.Up",
            swipeLabel = "Camera",
            swipeActionDown = "x/.Down",
            swipeLabelDown = "Mail",
            swipeToOpen = true
        )
        assertEquals(listOf(Offered(true, "Mail")), IconSwipeActions.offered(folder))
        assertEquals(
            listOf(Offered(false, "Camera"), Offered(true, "Mail")),
            IconSwipeActions.offered(folder.copy(swipeToOpen = false))
        )
    }
}

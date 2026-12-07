package com.hypernova.launcher.gesture

import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrawerOpeningTest {

    private fun dockItem(rank: Int, intentUri: String? = null, id: String = "d$rank") = LauncherItem(
        id = id, itemType = ItemType.SHORTCUT, container = ContainerType.DOCK, rank = rank, intentUri = intentUri
    )

    private fun drawerIcon(rank: Int) = dockItem(rank, DrawerOpening.iconUri)

    private fun swipeUp(action: GestureAction): Set<String> =
        setOf(GestureDefaults.encode(Gesture.SWIPE_UP, GestureBinding(action)))

    // A fresh install has the swipe-up gesture on the drawer, so it reads as Swipe.
    @Test
    fun aFreshInstallReadsAsSwipe() {
        assertEquals(DrawerOpenMode.SWIPE, DrawerOpening.modeOf(emptySet(), emptyList()))
    }

    @Test
    fun withNoSwipeADockIconIsIconAndNothingIsOther() {
        val none = swipeUp(GestureAction.NONE)
        assertEquals(DrawerOpenMode.ICON, DrawerOpening.modeOf(none, listOf(drawerIcon(2))))
        assertEquals(DrawerOpenMode.OTHER, DrawerOpening.modeOf(none, emptyList()))
        // A swipe given to another action is not the drawer's either.
        assertEquals(DrawerOpenMode.OTHER, DrawerOpening.modeOf(swipeUp(GestureAction.OPEN_SEARCH), emptyList()))
    }

    @Test
    fun theSwipeWinsWhenBothOpenTheDrawer() {
        assertEquals(DrawerOpenMode.SWIPE, DrawerOpening.modeOf(emptySet(), listOf(drawerIcon(2))))
    }

    // Only a dock icon counts: the same icon on a home page does not.
    @Test
    fun aHomeScreenDrawerIconIsNotADockIcon() {
        val onPage = LauncherItem(
            id = "w", itemType = ItemType.SHORTCUT, container = ContainerType.WORKSPACE, intentUri = DrawerOpening.iconUri
        )
        assertEquals(DrawerOpenMode.OTHER, DrawerOpening.modeOf(swipeUp(GestureAction.NONE), listOf(onPage)))
        // Nor does another action's dock icon.
        val search = dockItem(1, ActionShortcut.encode(GestureAction.OPEN_SEARCH))
        assertEquals(DrawerOpenMode.OTHER, DrawerOpening.modeOf(swipeUp(GestureAction.NONE), listOf(search)))
    }

    @Test
    fun swipeBindsTheDrawerOnlyWhenItIsNotAlready() {
        assertNull(DrawerOpening.swipeUpFor(DrawerOpenMode.SWIPE, emptySet()))
        assertEquals(
            GestureBinding(GestureAction.OPEN_DRAWER),
            DrawerOpening.swipeUpFor(DrawerOpenMode.SWIPE, swipeUp(GestureAction.NONE))
        )
        assertEquals(
            GestureBinding(GestureAction.OPEN_DRAWER),
            DrawerOpening.swipeUpFor(DrawerOpenMode.SWIPE, swipeUp(GestureAction.OPEN_SEARCH))
        )
    }

    @Test
    fun iconAndOtherFreeTheSwipeOnlyWhenItIsTheDrawers() {
        for (mode in listOf(DrawerOpenMode.ICON, DrawerOpenMode.OTHER)) {
            assertEquals(GestureBinding(GestureAction.NONE), DrawerOpening.swipeUpFor(mode, emptySet()))
            assertNull(DrawerOpening.swipeUpFor(mode, swipeUp(GestureAction.NONE)))
            // A swipe the user gave to something else stays theirs.
            assertNull(DrawerOpening.swipeUpFor(mode, swipeUp(GestureAction.OPEN_SEARCH)))
        }
    }

    @Test
    fun theIconGoesToTheFreeSlotNearestTheMiddle() {
        assertEquals(2, DrawerOpening.freeDockRank(emptyList(), 5))
        assertEquals(1, DrawerOpening.freeDockRank(listOf(dockItem(2)), 5))
        assertEquals(3, DrawerOpening.freeDockRank(listOf(dockItem(1), dockItem(2)), 5))
        assertEquals(0, DrawerOpening.freeDockRank(listOf(dockItem(1), dockItem(2), dockItem(3)), 5))
        // An even dock has two middles: the left one.
        assertEquals(1, DrawerOpening.freeDockRank(emptyList(), 4))
    }

    // A full main page gives no slot, and nothing is offered that would move an icon.
    @Test
    fun aFullMainPageHasNoFreeSlot() {
        assertNull(DrawerOpening.freeDockRank((0 until 5).map { dockItem(it) }, 5))
        assertNull(DrawerOpening.freeDockRank(emptyList(), 0))
    }

    // Other dock pages' ranks (page * dockCount + slot) and the home screen's
    // items do not use up the main page's slots.
    @Test
    fun otherPagesAndHomeItemsDoNotCount() {
        val otherPage = dockItem(7)
        val onPage = LauncherItem(id = "p", itemType = ItemType.APP, rank = 2)
        assertEquals(2, DrawerOpening.freeDockRank(listOf(otherPage, onPage), 5))
    }
}

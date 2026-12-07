package com.hypernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// A long-press menu's actions end with App info, then Remove or Uninstall,
// whatever order the menu adds them in (upstream 219968d0).
class MenuPlaceTest {

    // Each action put where insertAt says, in the order added.
    private fun order(vararg added: Pair<String, MenuPlace>): List<String> {
        val shown = mutableListOf<Pair<String, MenuPlace>>()
        added.forEach { action -> shown.add(MenuPlace.insertAt(shown.map { it.second }, action.second), action) }
        return shown.map { it.first }
    }

    @Test
    fun anEmptyMenuTakesTheFirstActionAtTheStart() {
        assertEquals(0, MenuPlace.insertAt(emptyList(), MenuPlace.REMOVE))
    }

    @Test
    fun homeAppMenuMovesRemoveAndAppInfoToTheEnd() {
        val shown = order(
            "Remove" to MenuPlace.REMOVE,
            "Move to" to MenuPlace.ACTION,
            "Widgets" to MenuPlace.ACTION,
            "App info" to MenuPlace.APP_INFO,
            "Edit" to MenuPlace.ACTION,
            "Close app" to MenuPlace.ACTION,
            "Export PNG" to MenuPlace.ACTION
        )
        assertEquals(
            listOf("Move to", "Widgets", "Edit", "Close app", "Export PNG", "App info", "Remove"),
            shown
        )
    }

    @Test
    fun drawerMenuEndsWithAppInfoThenUninstall() {
        val shown = order(
            "Add to home" to MenuPlace.ACTION,
            "Add to dock" to MenuPlace.ACTION,
            "App info" to MenuPlace.APP_INFO,
            "Uninstall" to MenuPlace.REMOVE,
            "Edit" to MenuPlace.ACTION,
            "Hide" to MenuPlace.ACTION,
            "Store" to MenuPlace.ACTION
        )
        assertEquals(
            listOf("Add to home", "Add to dock", "Edit", "Hide", "Store", "App info", "Uninstall"),
            shown
        )
    }

    @Test
    fun widgetMenuWithRemoveBeforeAppInfoStillEndsWithRemove() {
        val shown = order(
            "Resize" to MenuPlace.ACTION,
            "Remove" to MenuPlace.REMOVE,
            "App info" to MenuPlace.APP_INFO,
            "Widget settings" to MenuPlace.ACTION
        )
        assertEquals(listOf("Resize", "Widget settings", "App info", "Remove"), shown)
    }

    @Test
    fun menusWithoutPlacedActionsKeepTheirOrder() {
        val shown = order("Paste" to MenuPlace.ACTION, "Replace" to MenuPlace.ACTION, "Settings" to MenuPlace.ACTION)
        assertEquals(listOf("Paste", "Replace", "Settings"), shown)
    }
}

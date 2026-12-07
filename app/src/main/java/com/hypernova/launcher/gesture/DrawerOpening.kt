package com.hypernova.launcher.gesture

import com.hypernova.launcher.data.ContainerType
import com.hypernova.launcher.data.LauncherItem

// How the drawer is opened, as the App drawer's Open App Drawer row offers it.
// Nothing here is stored of its own: the row reads the mode off the swipe-up
// gesture and the dock, and a pick writes those same two things.
enum class DrawerOpenMode {
    // A swipe up on the home screen opens it (the swipe-up gesture is bound
    // to Open app drawer): what a fresh install does.
    SWIPE,

    // A dock icon opens it and the swipe up is free.
    ICON,

    // Neither: the drawer opens from a gesture or an icon of the user's own.
    OTHER
}

// What a pick has to tell the user. DOCK_OFF and DOCK_FULL: Icon did nothing,
// as there was no dock to put it on or no free slot on its main page.
// ICON_KEPT: Other freed the swipe, but a dock icon still opens the drawer
// (no icon is ever removed for a pick), so the row keeps reading Icon.
enum class DrawerOpenNote { DOCK_OFF, DOCK_FULL, ICON_KEPT }

object DrawerOpening {

    // The Open app drawer icon is the same launcher-action icon the add sheet
    // places, found by the uri it is stored under.
    val iconUri: String = ActionShortcut.encode(GestureAction.OPEN_DRAWER)

    fun hasDockIcon(items: List<LauncherItem>): Boolean =
        items.any { it.container == ContainerType.DOCK && it.intentUri == iconUri }

    // The swipe wins when it opens the drawer, whether or not a dock icon
    // also does; with no swipe, a dock icon is what opens it.
    fun modeOf(gestureBindings: Set<String>, items: List<LauncherItem>): DrawerOpenMode = when {
        GestureDefaults.swipeUpOpensDrawer(gestureBindings) -> DrawerOpenMode.SWIPE
        hasDockIcon(items) -> DrawerOpenMode.ICON
        else -> DrawerOpenMode.OTHER
    }

    // What the swipe-up gesture should be bound to after picking a mode, or
    // null to leave it as it is: Swipe binds it to the drawer; the other two
    // only free it, and only when it is the drawer's, so a swipe the user
    // gave to something else stays theirs.
    fun swipeUpFor(mode: DrawerOpenMode, gestureBindings: Set<String>): GestureBinding? = when (mode) {
        DrawerOpenMode.SWIPE ->
            GestureBinding(GestureAction.OPEN_DRAWER).takeUnless { GestureDefaults.swipeUpOpensDrawer(gestureBindings) }
        DrawerOpenMode.ICON, DrawerOpenMode.OTHER ->
            GestureBinding(GestureAction.NONE).takeIf { GestureDefaults.swipeUpOpensDrawer(gestureBindings) }
    }

    // The slot the icon goes to: a free one on the dock's main page, the one
    // nearest its middle, the left of two equally near. Null when that page
    // is full. Only a free slot is ever offered, so no icon is moved out of
    // the dock to make room. Stored ranks are page * dockCount + slot, so the
    // main page's are 0 until dockCount.
    fun freeDockRank(items: List<LauncherItem>, dockCount: Int): Int? {
        if (dockCount <= 0) return null
        val taken = items.filter { it.container == ContainerType.DOCK }.map { it.rank }.toSet()
        val middle = (dockCount - 1) / 2.0
        return (0 until dockCount)
            .filter { it !in taken }
            .minWithOrNull(compareBy({ kotlin.math.abs(it - middle) }, { it }))
    }
}

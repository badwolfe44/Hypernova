package com.supernova.launcher.ui

import com.supernova.launcher.data.DrawerGroup

// Which drawer tab carries the top rows: the recently opened apps, the
// frequent shortcuts and the drawer cards. The All tab always does. With
// Hide the All tab on, the tab the drawer opens on can stand in for it
// (Top rows on default tab); otherwise the rows show nowhere, as before.
object DrawerTopRows {

    // The tab standing in for All: the default tab's tag while All is
    // hidden, else null. A tab's tag is never null once All is gone.
    fun standIn(allHidden: Boolean, defaultTab: Any?): Any? = if (allHidden) defaultTab else null

    // Whether the tab with this tag (null for All) shows the top rows.
    fun shownOn(tab: Any?, standIn: Any?, enabled: Boolean): Boolean =
        tab == null || (enabled && standIn != null && sameTab(tab, standIn))

    // A group tab is the same tab by its group's id, as the bar holds it.
    fun sameTab(a: Any?, b: Any?): Boolean =
        if (a is DrawerGroup && b is DrawerGroup) a.id == b.id else a == b
}

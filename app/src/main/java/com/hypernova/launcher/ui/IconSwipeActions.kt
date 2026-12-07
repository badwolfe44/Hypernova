package com.hypernova.launcher.ui

import com.hypernova.launcher.data.ItemType
import com.hypernova.launcher.data.LauncherItem

// A screen reader or a switch can't flick an icon, so each swipe a home,
// dock or folder icon binds is offered as an accessibility action of its
// own, named for what it runs. A swipe-to-open folder's swipe up is left
// out: it opens the folder, which its Open folder action already does.
object IconSwipeActions {

    // One swipe to offer: down or up, and the name of what it runs (null
    // for a swipe saved without one).
    data class Offered(val down: Boolean, val label: String?)

    fun offered(item: LauncherItem): List<Offered> {
        val opensOnSwipe = item.itemType == ItemType.FOLDER && item.swipeToOpen
        return listOfNotNull(
            Offered(false, named(item.swipeLabel)).takeIf { item.swipeAction != null && !opensOnSwipe },
            Offered(true, named(item.swipeLabelDown)).takeIf { item.swipeActionDown != null }
        )
    }

    private fun named(label: String?): String? = label?.trim()?.takeIf { it.isNotEmpty() }
}

package com.hypernova.launcher.ui

import com.hypernova.launcher.data.DrawerGroup

// Where each drawer tab was left, so switching away from a tab and back
// finds it where it was rather than at its top (and its first page). Held
// in memory only: with Remember position off it is dropped as the drawer
// opens again, with it on it lasts as long as the drawer's own position.
class DrawerTabScroll {

    // A tab's place. The list's first item in view, counted without the
    // list's header row (-1: the header row itself), and how far its top
    // sits below the list's top padding. The paged style's page, from 0.
    data class Spot(val item: Int, val offset: Int, val page: Int)

    // A group tab is the same tab by its group's id, as the bar holds it;
    // the All, Work and Private tabs by their tags.
    private data class GroupKey(val id: String)

    private val spots = HashMap<Any?, Spot>()

    fun save(tab: Any?, spot: Spot) {
        spots[key(tab)] = spot
    }

    fun spotFor(tab: Any?): Spot? = spots[key(tab)]

    fun clear() = spots.clear()

    private fun key(tab: Any?): Any? = if (tab is DrawerGroup) GroupKey(tab.id) else tab

    companion object {
        // The item at an adapter position, without the header row.
        fun itemOf(position: Int, hasHeader: Boolean): Int = if (hasHeader) position - 1 else position

        // The adapter position for an item, kept inside a list of count
        // rows (the tab may have lost apps since); the header row is 0.
        fun positionOf(item: Int, hasHeader: Boolean, count: Int): Int {
            val position = when {
                item < 0 -> 0
                hasHeader -> item + 1
                else -> item
            }
            return position.coerceIn(0, (count - 1).coerceAtLeast(0))
        }

        // The offset a spot takes in a tab swipe's preview, whose header is
        // a row of its own (headerRow) or headerRoom px of its top padding;
        // paddingShift is the list's top padding less the preview's. A spot
        // on the header row, where the header is padding, becomes the first
        // app's, as far below as the header reaches. null: from the top.
        fun peekOffsetOf(spot: Spot, headerRow: Boolean, headerRoom: Int, paddingShift: Int): Int? = when {
            spot.item >= 0 || headerRow -> spot.offset + paddingShift
            headerRoom > 0 -> spot.offset + headerRoom + paddingShift
            else -> null
        }

        // The page a pager position shows. With wrap-around the pager's
        // positions repeat the pages over and over.
        fun pageOf(current: Int, pages: Int, infinite: Boolean): Int = when {
            pages <= 0 -> 0
            infinite && pages > 1 -> Math.floorMod(current, pages)
            else -> current.coerceIn(0, pages - 1)
        }

        // The pager position for a page, from first (the pager's first
        // page): the last page for one the tab no longer has.
        fun pagerItemFor(page: Int, pages: Int, first: Int): Int =
            first + page.coerceIn(0, (pages - 1).coerceAtLeast(0))
    }
}

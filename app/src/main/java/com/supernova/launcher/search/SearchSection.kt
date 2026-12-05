package com.supernova.launcher.search

// The groups the search results list draws, in the order the user puts them
// in (#73). The constants' own order is the list's order before there was a
// choice, so an empty setting keeps it. WEB is the web engine's row with
// the "Search with" providers under it. ACTIONS (#118), the rows for a typed
// number, email address, timer or alarm, came later: an order stored
// before it has it put back after ADDRESS.
enum class SearchSection {
    CALCULATOR,
    ADDRESS,
    ACTIONS,
    APPS,
    CARDS,
    FOLDERS,
    SHORTCUTS,
    CONTACTS,
    CALENDAR,
    WEB;

    companion object {
        private const val SEPARATOR = ","

        // The stored order (section names, comma-separated) made whole: a
        // name it doesn't know, or one twice, is dropped, and a section it
        // leaves out goes back in at its default place, right after the
        // section that comes before it by default. "" is the default order.
        fun decode(stored: String): List<SearchSection> {
            val kept = stored.split(SEPARATOR)
                .mapNotNull { name -> entries.firstOrNull { it.name == name.trim() } }
                .distinct()
            val order = kept.toMutableList()
            for (section in entries) {
                if (section in order) continue
                val before = entries.subList(0, section.ordinal).lastOrNull { it in order }
                order.add(if (before == null) 0 else order.indexOf(before) + 1, section)
            }
            return order
        }

        // The order as stored; the default order is stored as "", so a
        // setting put back to it reads as never changed.
        fun encode(order: List<SearchSection>): String {
            val whole = decode(order.joinToString(SEPARATOR) { it.name })
            return if (whole == entries) "" else whole.joinToString(SEPARATOR) { it.name }
        }

        // `order` with the section at `from` moved one place up (-1) or
        // down (+1); unchanged at either end.
        fun step(order: List<SearchSection>, from: Int, delta: Int): List<SearchSection> {
            val to = from + delta
            if (from !in order.indices || to !in order.indices) return order
            return order.toMutableList().apply { add(to, removeAt(from)) }
        }
    }
}

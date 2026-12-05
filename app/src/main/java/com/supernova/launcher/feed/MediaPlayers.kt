package com.supernova.launcher.feed

// Which of several active media sessions the now-playing card follows, and
// which ones its switcher offers. Keys are session tokens on a device; any
// comparable value in tests.
object MediaPlayers {

    // The player the user picked while it is still active and has something
    // to show (a blank one would hide the card, switcher and all); else the
    // first one playing; else the first one.
    fun <K> choose(keys: List<K>, playing: Set<K>, picked: K?, withContent: Set<K>): K? =
        picked?.takeIf { it in keys && it in withContent }
            ?: keys.firstOrNull { it in playing } ?: keys.firstOrNull()

    // The players the switcher lists, in session order: those with something
    // to show, and the one the card follows even while it has nothing yet.
    fun <K> offered(keys: List<K>, withContent: Set<K>, current: K?): List<K> =
        keys.filter { it in withContent || it == current }

    // A switcher with one entry has nothing to switch to.
    fun switcherShown(players: Int): Boolean = players > 1
}

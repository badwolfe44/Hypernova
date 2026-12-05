package com.supernova.launcher.feed

// The feed's own order of cards, the launcher's built-in ones included,
// as the user arranges it (a long-press and a drag, or Move up, Move down
// and Move to top in a card's menu).
//
// Stored as one list of keys (LauncherModel.feedOrder): a custom card's id,
// or one of the built-in keys below. The feed shows them in that order, with
// a fullscreen card last whatever the order says.
object FeedOrder {

    const val MEDIA = "builtin:media"
    const val CALENDAR = "builtin:calendar"
    const val CONTACTS = "builtin:contacts"
    const val PHOTOS = "builtin:photos"
    const val SCREENSHOTS = "builtin:screenshots"
    const val GAMES = "builtin:games"
    const val SHORTCUTS = "builtin:shortcuts"

    // Where they stood before the order could be changed: first.
    val BUILT_INS = listOf(MEDIA, CALENDAR, CONTACTS, PHOTOS, SCREENSHOTS, GAMES, SHORTCUTS)

    // One card as the feed shows it; card is null for a built-in.
    data class Entry(val key: String, val card: FeedCard?)

    // Every key in feed order: the stored order wherever it names something
    // that still exists, then any card it doesn't name (a new one) at the
    // end, and a built-in it doesn't name at the front, where the feed
    // always had them. An empty list is the order the feed had before.
    fun resolve(stored: List<String>, cardIds: List<String>): List<String> {
        val known = HashSet<String>(BUILT_INS).apply { addAll(cardIds) }
        val kept = stored.filter { it in known }.distinct()
        val missingBuiltIns = BUILT_INS.filter { it !in kept }
        val missingCards = cardIds.filter { it !in kept }
        return missingBuiltIns + kept + missingCards
    }

    // The feed: the cards in `order`, with the built-ins among them, and
    // last of all a "Fullscreen" card wherever it stands in that order -
    // it takes the whole screen, so the feed opens on it and everything
    // else is a scroll up away. Disabled cards drop out, and so does a
    // built-in not in `shownBuiltIns` (switched off, or nothing to show).
    fun layout(order: List<String>, cards: List<FeedCard>, shownBuiltIns: Set<String>): List<Entry> {
        val byId = cards.associateBy { it.id }
        val shown = ArrayList<Entry>()
        for (key in resolve(order, cards.map { it.id })) {
            val card = byId[key]
            when {
                card == null -> if (key in shownBuiltIns) shown.add(Entry(key, null))
                card.enabled -> shown.add(Entry(key, card))
                else -> Unit
            }
        }
        val (fullPage, others) = shown.partition { it.card?.fillPage == true }
        return others + fullPage
    }

    // `order` with `key` taken out and put back right before `target`, or
    // right after it. Unchanged when either is missing.
    fun move(order: List<String>, key: String, target: String, after: Boolean): List<String> {
        if (key == target || key !in order || target !in order) return order
        val without = order.filter { it != key }
        val at = without.indexOf(target) + if (after) 1 else 0
        return without.toMutableList().apply { add(at, key) }
    }

    // A move made without a drag: from a card's menu, or a screen reader's
    // actions on it.
    enum class Step { UP, DOWN, TOP }

    // The steps `key` can take among `movable`, the cards that can move in
    // the order they are shown (a full-page card, which stays last, and a
    // row that is no card are left out). The first card has no Move up or
    // Move to top, the last no Move down; a key not among them, none.
    fun steps(movable: List<String>, key: String): List<Step> {
        val at = movable.indexOf(key)
        if (at < 0) return emptyList()
        return listOfNotNull(
            Step.UP.takeIf { at > 0 },
            Step.DOWN.takeIf { at < movable.lastIndex },
            Step.TOP.takeIf { at > 0 }
        )
    }

    // Where `step` puts `key`: next to which card, and whether after it (for
    // move). Null when the step doesn't apply.
    fun stepTarget(movable: List<String>, key: String, step: Step): Pair<String, Boolean>? {
        if (step !in steps(movable, key)) return null
        val at = movable.indexOf(key)
        return when (step) {
            Step.UP -> movable[at - 1] to false
            Step.DOWN -> movable[at + 1] to true
            Step.TOP -> movable.first() to false
        }
    }

    // A Move to list's places for `key` among `movable` (#109): above each
    // other card, and below the last one, each a place it can go to once -
    // the card right under it is left out (above it is where it is), and so
    // is below the last when it is the last. Each is a card to go next to
    // and whether after it, as for move.
    fun places(movable: List<String>, key: String): List<Pair<String, Boolean>> {
        val at = movable.indexOf(key)
        if (at < 0) return emptyList()
        val above = movable.withIndex()
            .filter { (i, _) -> i != at && i != at + 1 }
            .map { (_, target) -> target to false }
        val last = movable.last().takeIf { it != key }?.let { it to true }
        return above + listOfNotNull(last)
    }
}

package com.supernova.launcher.feed

// A notes card: a quick plain-text note and, under it, an optional
// checklist whose items tick off on the card itself; ticked items can be
// cleared away. Typed in on the phone and kept with the card
// (FeedCard.note): nothing goes online. Several notes cards can stand in
// the feed, each with its own title (the card's name). Pure; the note
// sheet (NoteSheet) and the card's tick boxes save through these.
object CardNotes {

    // How much one card holds: checklist items, and characters of the note
    // and of one item. Far past what a feed card shows, but a backup or a
    // paste can't make it unbounded.
    const val MAX_ITEMS = 50
    const val MAX_TEXT = 10_000
    const val MAX_ITEM_TEXT = 500

    fun isNotes(card: FeedCard): Boolean = FeaturedType.fromName(card.featuredType) == FeaturedType.NOTES

    // The card's note; an empty one for a card that has none yet.
    fun of(card: FeedCard): CardNote = card.note ?: CardNote()

    // Nothing written: no text and no item with any.
    fun isBlank(note: CardNote): Boolean = note.text.isBlank() && note.items.none { it.text.isNotBlank() }

    // The checklist as the card shows it, each with its place in the
    // stored list: items with text, at most MAX_ITEMS.
    fun shownItems(note: CardNote): List<IndexedValue<CardCheckItem>> =
        note.items.withIndex().filter { it.value.text.isNotBlank() }.take(MAX_ITEMS)

    // Whether any shown item is ticked, so Clear ticked items has work.
    fun hasTicked(note: CardNote): Boolean = shownItems(note).any { it.value.done }

    // What is stored: the note as typed less trailing blank space, the items
    // trimmed, those left empty dropped, everything kept to its limits.
    fun cleaned(note: CardNote): CardNote = CardNote(
        text = note.text.trimEnd().take(MAX_TEXT),
        items = note.items
            .map { it.copy(text = it.text.trim().take(MAX_ITEM_TEXT)) }
            .filter { it.text.isNotEmpty() }
            .take(MAX_ITEMS)
    )

    // The note a save should write after an edit, or null when, cleaned,
    // it is what was last written: the sheet saves only real changes.
    fun toSave(lastSaved: CardNote, now: CardNote): CardNote? = cleaned(now).takeIf { it != cleaned(lastSaved) }

    // The card with this note on it, cleaned.
    fun withNote(card: FeedCard, note: CardNote): FeedCard = card.copy(note = cleaned(note))

    // One item ticked (done) or unticked from the card: the one at index
    // when it still has that text, else the first with it; the card as it
    // was when that one is no longer on it. The box's new state is set, not
    // flipped, so two quick taps on one box end where the box shows.
    fun ticked(card: FeedCard, index: Int, item: CardCheckItem, done: Boolean): FeedCard {
        val items = of(card).items
        val at = if (items.getOrNull(index)?.text == item.text) index else items.indexOfFirst { it.text == item.text }
        if (at < 0) return card
        val list = items.toMutableList()
        list[at] = list[at].copy(done = done)
        return card.copy(note = of(card).copy(items = list))
    }

    // Clear ticked items: the ticked ones go, the rest stay in their order.
    fun clearedTicked(note: CardNote): CardNote = note.copy(items = note.items.filterNot { it.done })
}

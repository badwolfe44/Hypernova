package com.hypernova.launcher.feed

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CardNotesTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val milk = CardCheckItem("Milk")
    private val bread = CardCheckItem("Bread", done = true)
    private val eggs = CardCheckItem("Eggs")

    @Test
    fun theCardKindAndItsNote() {
        val card = FeedCard.newNotesCard("n")
        assertTrue(CardNotes.isNotes(card))
        assertFalse(CardCountdowns.isCountdowns(card))
        assertFalse(CardNotes.isNotes(FeedCard(id = "a")))
        assertFalse(CardNotes.isNotes(FeedCard.newCountdownsCard("c")))
        // No note yet: an empty one.
        assertEquals(CardNote(), CardNotes.of(card))
        assertTrue(CardNotes.isBlank(CardNotes.of(card)))
        assertTrue(CardNotes.isBlank(CardNote("  \n", listOf(CardCheckItem(" ")))))
        assertFalse(CardNotes.isBlank(CardNote(items = listOf(milk))))
        // The apps list leaves a notes card as it is.
        val written = card.copy(note = CardNote("Hi", listOf(milk)))
        assertEquals(written, CardItems.apply(written, emptyList(), largeTile = true))
        assertTrue(CardItems.of(card).isEmpty())
    }

    @Test
    fun cleanedTrimsDropsEmptyItemsAndKeepsLimits() {
        val typed = CardNote(
            "  Shopping\nlist  \n\n",
            listOf(CardCheckItem("  Milk "), CardCheckItem("   "), bread) +
                List(CardNotes.MAX_ITEMS) { CardCheckItem("n$it") }
        )
        val kept = CardNotes.cleaned(typed)
        // Leading space is the user's; trailing blank space goes.
        assertEquals("  Shopping\nlist", kept.text)
        assertEquals(CardNotes.MAX_ITEMS, kept.items.size)
        assertEquals(listOf(milk, bread), kept.items.take(2))
        assertEquals(CardNotes.MAX_TEXT, CardNotes.cleaned(CardNote("x".repeat(CardNotes.MAX_TEXT + 5))).text.length)
        assertEquals(
            CardNotes.MAX_ITEM_TEXT,
            CardNotes.cleaned(CardNote(items = listOf(CardCheckItem("y".repeat(CardNotes.MAX_ITEM_TEXT + 1))))).items[0].text.length
        )
    }

    @Test
    fun toSaveOnlyForARealChange() {
        val saved = CardNote("Hi", listOf(milk))
        // Typing that cleans back to what was saved writes nothing.
        assertNull(CardNotes.toSave(saved, saved))
        assertNull(CardNotes.toSave(saved, CardNote("Hi  ", listOf(milk, CardCheckItem("")))))
        assertEquals(CardNote("Hi there", listOf(milk)), CardNotes.toSave(saved, CardNote("Hi there", listOf(milk))))
        assertEquals(CardNote("Hi", listOf(milk.copy(done = true))), CardNotes.toSave(saved, CardNote("Hi", listOf(milk.copy(done = true)))))
    }

    @Test
    fun shownItemsKeepTheirStoredPlace() {
        val note = CardNote(items = listOf(CardCheckItem(""), milk, bread))
        assertEquals(listOf(1 to milk, 2 to bread), CardNotes.shownItems(note).map { it.index to it.value })
        assertTrue(CardNotes.hasTicked(note))
        assertFalse(CardNotes.hasTicked(CardNote(items = listOf(milk, CardCheckItem("", done = true)))))
    }

    @Test
    fun aTickFromTheCard() {
        val card = FeedCard.newNotesCard("n").copy(note = CardNote("List", listOf(milk, bread, eggs)))
        val ticked = CardNotes.ticked(card, 0, milk, done = true)
        assertEquals(listOf(milk.copy(done = true), bread, eggs), ticked.note?.items)
        assertEquals("List", ticked.note?.text)
        assertEquals(listOf(milk, bread.copy(done = false), eggs), CardNotes.ticked(card, 1, bread, done = false).note?.items)
        // The list moved on meanwhile: the item is found where it now is.
        assertEquals(listOf(milk, bread, eggs.copy(done = true)), CardNotes.ticked(card, 0, eggs, done = true).note?.items)
        // No longer on the card: nothing changes.
        assertSame(card, CardNotes.ticked(card, 0, CardCheckItem("Gone"), done = true))
    }

    @Test
    fun quickTicksEachBuildOnTheLast() {
        val card = FeedCard.newNotesCard("n").copy(note = CardNote("List", listOf(milk, eggs)))
        // Two boxes, both tapped from the same shown card: both stay ticked.
        val both = CardNotes.ticked(CardNotes.ticked(card, 0, milk, done = true), 1, eggs, done = true)
        assertEquals(listOf(milk.copy(done = true), eggs.copy(done = true)), both.note?.items)
        // One box tapped twice from the same shown item: it ends unticked,
        // as the box shows, not ticked twice.
        val twice = CardNotes.ticked(CardNotes.ticked(card, 0, milk, done = true), 0, milk, done = false)
        assertEquals(listOf(milk, eggs), twice.note?.items)
    }

    @Test
    fun clearTickedKeepsTheRestInOrder() {
        val note = CardNote("List", listOf(milk, bread, eggs, CardCheckItem("Jam", done = true)))
        assertEquals(CardNote("List", listOf(milk, eggs)), CardNotes.clearedTicked(note))
    }

    @Test
    fun severalNotesCardsKeepTheirOwnTitlesAndNotes() {
        val a = FeedCard.newNotesCard("a").copy(name = "Shopping", note = CardNote(items = listOf(milk)))
        val b = FeedCard.newNotesCard("b").copy(name = "Ideas", note = CardNote("Paint the shed"))
        val edited = CardNotes.withNote(a, CardNote("Saturday ", listOf(milk, CardCheckItem(" "))))
        assertEquals(CardNote("Saturday", listOf(milk)), edited.note)
        assertEquals("Shopping", edited.name)
        assertEquals(CardNote("Paint the shed"), b.note)
    }

    // Older stores and backups have no note key: every card there decodes
    // with none, and as the kind it was.
    @Test
    fun theNoteIsAnOptionalFieldOfTheCard() {
        val old = json.decodeFromString<FeedCard>(
            """{"id":"c","name":"Old","featuredType":"COUNTDOWNS","countdowns":[{"title":"Trip","date":"2026-12-17"}]}"""
        )
        assertNull(old.note)
        assertFalse(CardNotes.isNotes(old))
        assertTrue(CardCountdowns.isCountdowns(old))
        val apps = json.decodeFromString<FeedCard>("""{"id":"a","featuredType":"APP","featuredTarget":"p/c@0"}""")
        assertNull(apps.note)
        val card = FeedCard.newNotesCard("n").copy(
            name = "Shopping",
            note = CardNote("For Saturday", listOf(milk, bread))
        )
        assertEquals(card, json.decodeFromString<FeedCard>(json.encodeToString(card)))
        // A note or an item missing some of its keys takes their defaults.
        val partial = json.decodeFromString<FeedCard>(
            """{"id":"n","featuredType":"NOTES","note":{"items":[{"text":"Milk"},{}]}}"""
        )
        assertEquals(CardNote("", listOf(milk, CardCheckItem())), partial.note)
        // A notes card saved with no note at all is an empty one.
        val bare = json.decodeFromString<FeedCard>("""{"id":"n","featuredType":"NOTES"}""")
        assertTrue(CardNotes.isNotes(bare))
        assertEquals(CardNote(), CardNotes.of(bare))
    }
}

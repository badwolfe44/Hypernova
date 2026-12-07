package com.hypernova.launcher.feed

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardPlacesTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun coordinatesAreTwoNumbersInRange() {
        assertEquals("48.8584" to "2.2945", CardPlaces.coordinates("48.8584, 2.2945"))
        assertEquals("-33.86" to "151.21", CardPlaces.coordinates("  -33.86 151.21 "))
        assertEquals("40.7" to "-74", CardPlaces.coordinates("+40.7;-74"))
        // As typed: no 1.0E-4.
        assertEquals("0.0001" to "0", CardPlaces.coordinates("0.0001,0"))
        // Out of range, or not numbers at all: an address.
        assertNull(CardPlaces.coordinates("91, 10"))
        assertNull(CardPlaces.coordinates("10, 181"))
        assertNull(CardPlaces.coordinates("10 Downing Street"))
        assertNull(CardPlaces.coordinates("48.8584"))
        assertNull(CardPlaces.coordinates(""))
    }

    @Test
    fun coordinatesShowIsolatedLeftToRight() {
        assertEquals("\u206648.8584, 2.2945\u2069", CardPlaces.displayAddress("48.8584, 2.2945"))
        assertEquals("\u2066-33.86 151.21\u2069", CardPlaces.displayAddress("-33.86 151.21"))
        assertEquals("10 Downing Street", CardPlaces.displayAddress("10 Downing Street"))
        assertEquals("91, 10", CardPlaces.displayAddress("91, 10"))
        assertEquals("", CardPlaces.displayAddress(""))
    }

    @Test
    fun coordinatesDropAPinLabelledWithTheName() {
        assertEquals(
            "geo:48.8584,2.2945?q=48.8584,2.2945(Eiffel%20Tower)",
            CardPlaces.geoUri(CardPlace("Eiffel Tower", "48.8584, 2.2945"))
        )
        assertEquals("geo:-33.86,151.21?q=-33.86,151.21", CardPlaces.geoUri(CardPlace("", "-33.86 151.21")))
        // A bracket in the name cannot end the label early.
        assertEquals(
            "geo:1,2?q=1,2(Home%20%28old%29)",
            CardPlaces.geoUri(CardPlace("Home (old)", "1,2"))
        )
    }

    @Test
    fun anAddressOrANameIsSearchedFor() {
        assertEquals(
            "geo:0,0?q=10%20Downing%20St%2C%20London",
            CardPlaces.geoUri(CardPlace("Work", " 10 Downing St, London "))
        )
        assertEquals("geo:0,0?q=Caf%C3%A9%20%26%20Bar", CardPlaces.geoUri(CardPlace("Café & Bar", "")))
        assertNull(CardPlaces.geoUri(CardPlace(" ", " ")))
    }

    @Test
    fun theEditorKeepsOnlyPlacesWithSomethingInThem() {
        val typed = listOf(CardPlace(" Home ", " 1, 2 "), CardPlace("", "  ")) +
            (1..10).map { CardPlace("P$it", "") }
        val kept = CardPlaces.cleaned(typed)
        assertEquals(CardPlaces.MAX, kept.size)
        assertEquals(CardPlace("Home", "1, 2"), kept.first())
        assertEquals("P7", kept.last().name)
    }

    @Test
    fun aPlacesCardIsItsOwnKind() {
        val card = FeedCard.newPlacesCard("p")
        assertTrue(CardPlaces.isPlaces(card))
        assertFalse(CardItems.isWidget(card))
        assertFalse(CardItems.largeTile(card))
        assertTrue(CardItems.of(card).isEmpty())
        assertFalse(CardPlaces.isPlaces(FeedCard(id = "a")))
        assertFalse(CardPlaces.isPlaces(FeedCard.newWidgetCard("w")))
        // The apps list leaves a places card as it is.
        val withPlaces = card.copy(places = listOf(CardPlace("Home", "1,2")))
        assertEquals(withPlaces, CardItems.apply(withPlaces, emptyList(), largeTile = true))
    }

    // Older stores and backups have no places key: every card there decodes
    // with none, and as the kind it was.
    @Test
    fun placesAreAnOptionalFieldOfTheCard() {
        val old = json.decodeFromString<FeedCard>(
            """{"id":"c","name":"Old","featuredType":"APP","featuredTarget":"pkg/cls@0"}"""
        )
        assertTrue(old.places.isEmpty())
        assertFalse(CardPlaces.isPlaces(old))
        assertEquals(1, CardItems.of(old).size)
        val card = FeedCard.newPlacesCard("p").copy(
            name = "Places",
            places = listOf(CardPlace("Home", "51.5, -0.12"), CardPlace(address = "Main St 1"))
        )
        assertEquals(card, json.decodeFromString<FeedCard>(json.encodeToString(card)))
        // A place missing a key decodes with it empty.
        val partial = json.decodeFromString<FeedCard>(
            """{"id":"p","featuredType":"PLACES","places":[{"name":"Gym"},{"address":"1,2"}]}"""
        )
        assertEquals(listOf(CardPlace("Gym", ""), CardPlace("", "1,2")), partial.places)
    }
}

package com.hypernova.launcher.feed

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTogglesTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun theCardKindShowsEveryButtonUntilPicked() {
        val card = FeedCard.newTogglesCard("t")
        assertTrue(CardToggles.isToggles(card))
        assertFalse(CardNotes.isNotes(card))
        assertFalse(CardToggles.isToggles(FeedCard(id = "a")))
        assertFalse(CardToggles.isToggles(FeedCard.newNotesCard("n")))
        assertNull(card.toggles)
        assertEquals(
            listOf(
                QuickToggle.TORCH, QuickToggle.WIFI, QuickToggle.INTERNET, QuickToggle.BLUETOOTH,
                QuickToggle.VOLUME, QuickToggle.NFC, QuickToggle.DISPLAY
            ),
            CardToggles.chosen(card)
        )
        // The apps list leaves a quick toggles card as it is.
        val picked = card.copy(toggles = listOf("WIFI"))
        assertEquals(picked, CardItems.apply(picked, emptyList(), largeTile = true))
        assertTrue(CardItems.of(card).isEmpty())
    }

    @Test
    fun aPickKeepsItsOrderAndDropsUnknownNamesAndRepeats() {
        val card = FeedCard.newTogglesCard("t").copy(toggles = listOf("VOLUME", "beam", "wifi", "VOLUME", "TORCH"))
        assertEquals(listOf(QuickToggle.VOLUME, QuickToggle.WIFI, QuickToggle.TORCH), CardToggles.chosen(card))
        // Every button taken off: none, not all of them back.
        assertEquals(emptyList<QuickToggle>(), CardToggles.chosen(card.copy(toggles = emptyList())))
    }

    @Test
    fun theFlashlightAndNfcShowOnlyOnAPhoneWithThem() {
        val card = FeedCard.newTogglesCard("t").copy(toggles = listOf("NFC", "TORCH", "WIFI"))
        assertEquals(
            listOf(QuickToggle.NFC, QuickToggle.TORCH, QuickToggle.WIFI),
            CardToggles.shown(card, hasFlash = true, hasNfc = true)
        )
        assertEquals(listOf(QuickToggle.WIFI), CardToggles.shown(card, hasFlash = false, hasNfc = false))
        assertEquals(listOf(QuickToggle.TORCH, QuickToggle.WIFI), CardToggles.shown(card, hasFlash = true, hasNfc = false))
        // A pick stays as stored though the phone lacks some of it.
        assertEquals(listOf("NFC", "TORCH", "WIFI"), card.toggles)
    }

    @Test
    fun addableListsTheRestInTheUsualOrder() {
        val picked = listOf(QuickToggle.VOLUME, QuickToggle.WIFI)
        assertEquals(
            listOf(QuickToggle.TORCH, QuickToggle.INTERNET, QuickToggle.BLUETOOTH, QuickToggle.NFC, QuickToggle.DISPLAY),
            CardToggles.addable(picked, hasFlash = true, hasNfc = true)
        )
        assertEquals(
            listOf(QuickToggle.INTERNET, QuickToggle.BLUETOOTH, QuickToggle.DISPLAY),
            CardToggles.addable(picked, hasFlash = false, hasNfc = false)
        )
        assertEquals(emptyList<QuickToggle>(), CardToggles.addable(CardToggles.ALL, hasFlash = true, hasNfc = true))
    }

    @Test
    fun movingAndStoringAPick() {
        val list = listOf(QuickToggle.TORCH, QuickToggle.WIFI, QuickToggle.VOLUME)
        assertEquals(listOf(QuickToggle.WIFI, QuickToggle.TORCH, QuickToggle.VOLUME), CardToggles.moved(list, 1, 0))
        assertEquals(listOf(QuickToggle.TORCH, QuickToggle.VOLUME, QuickToggle.WIFI), CardToggles.moved(list, 1, 2))
        assertEquals(list, CardToggles.moved(list, 0, 3))
        assertEquals(list, CardToggles.moved(list, -1, 0))
        assertEquals(listOf("WIFI", "TORCH"), CardToggles.stored(listOf(QuickToggle.WIFI, QuickToggle.TORCH, QuickToggle.WIFI)))
        val card = CardToggles.withToggles(FeedCard.newTogglesCard("t").copy(name = "Quick"), listOf(QuickToggle.DISPLAY))
        assertEquals(listOf("DISPLAY"), card.toggles)
        assertEquals("Quick", card.name)
        assertEquals(listOf(QuickToggle.DISPLAY), CardToggles.chosen(card))
    }

    @Test
    fun editingOnAPhoneWithoutAButtonKeepsItInThePick() {
        val before = listOf(QuickToggle.TORCH, QuickToggle.WIFI, QuickToggle.NFC, QuickToggle.VOLUME)
        // Nothing changed: the hidden ones stay where they were.
        assertEquals(before, CardToggles.withHidden(listOf(QuickToggle.WIFI, QuickToggle.VOLUME), before, false, false))
        // Moved and removed among the shown ones; the hidden ones kept.
        assertEquals(
            listOf(QuickToggle.TORCH, QuickToggle.VOLUME, QuickToggle.NFC),
            CardToggles.withHidden(listOf(QuickToggle.VOLUME), before, hasFlash = false, hasNfc = false)
        )
        // A button this phone has, taken off, stays off.
        assertEquals(
            listOf(QuickToggle.WIFI, QuickToggle.NFC),
            CardToggles.withHidden(listOf(QuickToggle.WIFI), before, hasFlash = true, hasNfc = false)
        )
        // An added button goes at the end, after a hidden one there.
        assertEquals(
            listOf(QuickToggle.TORCH, QuickToggle.WIFI, QuickToggle.NFC, QuickToggle.VOLUME, QuickToggle.DISPLAY),
            CardToggles.withHidden(
                listOf(QuickToggle.WIFI, QuickToggle.VOLUME, QuickToggle.DISPLAY), before, hasFlash = false, hasNfc = false
            )
        )
    }

    @Test
    fun anUntouchedPickIsSavedAsItWas() {
        val every = FeedCard.newTogglesCard("t")
        assertNull(CardToggles.storedFor(every, CardToggles.ALL))
        assertEquals(listOf("WIFI"), CardToggles.storedFor(every, listOf(QuickToggle.WIFI)))
        // Names a newer version wrote stay while the pick is unchanged.
        val newer = every.copy(toggles = listOf("WIFI", "HOTSPOT"))
        assertEquals(listOf("WIFI", "HOTSPOT"), CardToggles.storedFor(newer, listOf(QuickToggle.WIFI)))
        assertEquals(listOf("WIFI", "NFC"), CardToggles.storedFor(newer, listOf(QuickToggle.WIFI, QuickToggle.NFC)))
    }

    @Test
    fun eachButtonOpensItsPanelFromAndroid10ElseItsSettingsScreen() {
        assertEquals(emptyList<String>(), CardToggles.settingsActions(QuickToggle.TORCH, 34))
        assertEquals(
            listOf("android.settings.panel.action.WIFI", "android.settings.WIFI_SETTINGS"),
            CardToggles.settingsActions(QuickToggle.WIFI, 29)
        )
        assertEquals(listOf("android.settings.WIFI_SETTINGS"), CardToggles.settingsActions(QuickToggle.WIFI, 28))
        assertEquals(
            listOf("android.settings.panel.action.INTERNET_CONNECTIVITY", "android.settings.WIRELESS_SETTINGS"),
            CardToggles.settingsActions(QuickToggle.INTERNET, 34)
        )
        assertEquals(listOf("android.settings.WIRELESS_SETTINGS"), CardToggles.settingsActions(QuickToggle.INTERNET, 28))
        // Bluetooth and the screen have no panel.
        assertEquals(listOf("android.settings.BLUETOOTH_SETTINGS"), CardToggles.settingsActions(QuickToggle.BLUETOOTH, 34))
        assertEquals(listOf("android.settings.DISPLAY_SETTINGS"), CardToggles.settingsActions(QuickToggle.DISPLAY, 34))
        assertEquals(
            listOf("android.settings.panel.action.VOLUME", "android.settings.SOUND_SETTINGS"),
            CardToggles.settingsActions(QuickToggle.VOLUME, 30)
        )
        assertEquals(listOf("android.settings.SOUND_SETTINGS"), CardToggles.settingsActions(QuickToggle.VOLUME, 28))
        assertEquals(
            listOf("android.settings.panel.action.NFC", "android.settings.NFC_SETTINGS"),
            CardToggles.settingsActions(QuickToggle.NFC, 29)
        )
        assertTrue(CardToggles.isPanel("android.settings.panel.action.WIFI"))
        assertFalse(CardToggles.isPanel("android.settings.WIFI_SETTINGS"))
    }

    // Older stores and backups have no toggles key: every card there
    // decodes with none, and as the kind it was.
    @Test
    fun theButtonsAreAnOptionalFieldOfTheCard() {
        val old = json.decodeFromString<FeedCard>(
            """{"id":"n","name":"Old","featuredType":"NOTES","note":{"text":"Hi"}}"""
        )
        assertNull(old.toggles)
        assertFalse(CardToggles.isToggles(old))
        assertTrue(CardNotes.isNotes(old))
        val apps = json.decodeFromString<FeedCard>("""{"id":"a","featuredType":"APP","featuredTarget":"p/c@0"}""")
        assertNull(apps.toggles)
        // A quick toggles card saved without a pick shows every button.
        val bare = json.decodeFromString<FeedCard>("""{"id":"t","featuredType":"TOGGLES"}""")
        assertTrue(CardToggles.isToggles(bare))
        assertEquals(CardToggles.ALL, CardToggles.chosen(bare))
        val card = FeedCard.newTogglesCard("t").copy(name = "Quick", toggles = listOf("TORCH", "VOLUME"))
        assertEquals(card, json.decodeFromString<FeedCard>(json.encodeToString(card)))
        // A version that doesn't know the kind reads it as no kind at all.
        assertNull(FeaturedType.fromName("SOMETHING_NEW"))
    }
}

package com.hypernova.launcher.ui

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedTransitionTest {

    private val width = 1080f

    @Test
    fun `overlay fades the desktop and never moves it`() {
        assertEquals(1f, FeedTransition.OVERLAY.homeAlpha(0f))
        assertEquals(0.75f, FeedTransition.OVERLAY.homeAlpha(0.25f))
        assertEquals(0f, FeedTransition.OVERLAY.homeAlpha(1f))
        assertEquals(0f, FeedTransition.OVERLAY.homeShiftX(0.5f, -width))
        assertEquals(0f, FeedTransition.OVERLAY.homeShiftX(1f, width))
    }

    @Test
    fun `page keeps the desktop whole and pushes it by the pane's travel`() {
        assertEquals(1f, FeedTransition.PAGE.homeAlpha(0f))
        assertEquals(1f, FeedTransition.PAGE.homeAlpha(1f))
        assertEquals(0f, FeedTransition.PAGE.homeShiftX(0f, -width))
        assertEquals(width / 2, FeedTransition.PAGE.homeShiftX(0.5f, -width))
        assertEquals(width, FeedTransition.PAGE.homeShiftX(1f, -width))
    }

    // The desktop's edge stays against the pane's at every step of a swipe:
    // the pane at parked + shown * width, the desktop's left edge at its shift.
    @Test
    fun `on page the desktop's edge follows the pane's`() {
        for (step in 0..10) {
            val shown = step / 10f
            val paneRight = -width + shown * width + width
            assertEquals(paneRight, FeedTransition.PAGE.homeShiftX(shown, -width), 0.001f)
        }
    }

    // A pane parked on the right (mirrored) pushes the desktop left.
    @Test
    fun `page mirrors with the side the pane parks on`() {
        assertEquals(-width, FeedTransition.PAGE.homeShiftX(1f, width))
        assertEquals(-width / 4, FeedTransition.PAGE.homeShiftX(0.25f, width))
    }

    @Test
    fun `out of range progress is held to the pane's travel`() {
        assertEquals(width, FeedTransition.PAGE.homeShiftX(1.5f, -width))
        assertEquals(0f, FeedTransition.PAGE.homeShiftX(-0.5f, -width))
        assertEquals(1f, FeedTransition.OVERLAY.homeAlpha(-1f))
        assertEquals(0f, FeedTransition.OVERLAY.homeAlpha(2f))
    }

    @Test
    fun `overlay, as it always was, is the default`() {
        assertEquals(FeedTransition.OVERLAY, LauncherPrefs().feedTransition)
        assertEquals(FeedTransition.OVERLAY, FeedTransition.entries.first())
    }

    @Test
    fun `names read back leniently`() {
        assertEquals(FeedTransition.PAGE, FeedTransition.fromName("page"))
        assertEquals(FeedTransition.OVERLAY, FeedTransition.fromName("OVERLAY"))
        assertEquals(FeedTransition.OVERLAY, FeedTransition.fromName("CUBE"))
    }

    // Saved settings from before the setting existed have no key for it.
    @Test
    fun `a store without the key reads as overlay`() {
        assertEquals(FeedTransition.OVERLAY, LauncherPreferences.decode(emptyPreferences()).feedTransition)
        val older = mutablePreferencesOf(Pref.feedEnabled.key to true, Pref.feedTheme.key to "DARK")
        assertEquals(FeedTransition.OVERLAY, LauncherPreferences.decode(older).feedTransition)
        val page = mutablePreferencesOf(Pref.feedTransition.key to "PAGE")
        assertEquals(FeedTransition.PAGE, LauncherPreferences.decode(page).feedTransition)
    }

    @Test
    fun `a backup without the key reads as overlay`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"feedEnabled":true,"feedTheme":"DARK"}"""
        assertEquals(FeedTransition.OVERLAY, json.decodeFromString(LauncherPrefs.serializer(), old).feedTransition)
        val encoded = json.encodeToString(LauncherPrefs.serializer(), LauncherPrefs(feedTransition = FeedTransition.PAGE))
        assertEquals(
            FeedTransition.PAGE,
            json.decodeFromString(LauncherPrefs.serializer(), encoded).feedTransition
        )
    }
}

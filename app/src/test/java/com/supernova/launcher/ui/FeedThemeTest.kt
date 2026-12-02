package com.supernova.launcher.ui

import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedThemeTest {

    private val dayWithScreenBits = Configuration.UI_MODE_NIGHT_NO or Configuration.UI_MODE_TYPE_NORMAL
    private val nightWithScreenBits = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL

    // Following leaves the ui mode exactly as the launcher has it.
    @Test
    fun followChangesNothing() {
        assertEquals(dayWithScreenBits, FeedTheme.uiModeFor(dayWithScreenBits, FeedTheme.FOLLOW))
        assertEquals(nightWithScreenBits, FeedTheme.uiModeFor(nightWithScreenBits, FeedTheme.FOLLOW))
    }

    // Light and Dark set the night bits whatever the launcher is, and keep the rest.
    @Test
    fun lightAndDarkSetTheNightBitsOnly() {
        assertEquals(dayWithScreenBits, FeedTheme.uiModeFor(nightWithScreenBits, FeedTheme.LIGHT))
        assertEquals(nightWithScreenBits, FeedTheme.uiModeFor(dayWithScreenBits, FeedTheme.DARK))
        val tv = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_NO
        assertEquals(
            Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES,
            FeedTheme.uiModeFor(tv, FeedTheme.DARK)
        )
    }

    // Stored by name, read back leniently, and an unknown name falls back to Follow.
    @Test
    fun readsBackByNameAndFallsBackToFollow() {
        assertEquals(FeedTheme.DARK, FeedTheme.fromName("dark"))
        assertEquals(FeedTheme.LIGHT, FeedTheme.fromName("LIGHT"))
        assertEquals(FeedTheme.FOLLOW, FeedTheme.fromName("SEPIA"))
    }

    // Follow is first, so a fresh install and the menu both lead with it.
    @Test
    fun followIsTheDefaultAndFirst() {
        assertEquals(FeedTheme.FOLLOW, FeedTheme.entries.first())
    }
}

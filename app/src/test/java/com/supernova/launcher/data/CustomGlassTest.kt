package com.supernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

// Custom glass: a fourth style whose tint, sheen and grain are the user's.
class CustomGlassTest {

    private fun assertLook(expected: GlassLook, actual: GlassLook) {
        assertEquals(expected.tintAlpha, actual.tintAlpha, DELTA)
        assertEquals(expected.haze, actual.haze, DELTA)
        assertEquals(expected.sheen, actual.sheen, DELTA)
        assertEquals(expected.glow, actual.glow, DELTA)
        assertEquals(expected.edge, actual.edge, DELTA)
        assertEquals(expected.grain, actual.grain)
    }

    @Test
    fun `Custom at its defaults draws as Frosted`() {
        assertLook(IconGlass.FROSTED.look(CustomGlass()), IconGlass.CUSTOM.look(CustomGlass()))
    }

    @Test
    fun `Custom takes its tint, sheen and grain from the sliders`() {
        val look = IconGlass.CUSTOM.look(CustomGlass(tint = 20, sheen = 60, grain = false))
        assertEquals(0.20f, look.tintAlpha, DELTA)
        assertEquals(0.60f, look.sheen, DELTA)
        assertEquals(0.20f, look.glow, DELTA)
        assertFalse(look.grain)
        assertEquals("no grain, no frost's milkiness", 0f, look.haze, DELTA)
    }

    @Test
    fun `a number out of range is held to 0 to 100`() {
        val look = CustomGlass(tint = 150, sheen = -10).look()
        assertEquals(1f, look.tintAlpha, DELTA)
        assertEquals(0f, look.sheen, DELTA)
    }

    @Test
    fun `the other styles ignore the custom numbers`() {
        val custom = CustomGlass(tint = 5, sheen = 95, grain = false)
        IconGlass.entries.filter { it != IconGlass.CUSTOM }.forEach { glass ->
            assertLook(glass.look(CustomGlass()), glass.look(custom))
        }
    }

    @Test
    fun `a style's cache signature is its name, and Custom's carries its numbers`() {
        assertEquals("FROSTED", glassSignature(IconGlass.FROSTED, CustomGlass(tint = 5)))
        assertEquals("OFF", glassSignature(IconGlass.OFF, CustomGlass()))
        assertNotEquals(
            glassSignature(IconGlass.CUSTOM, CustomGlass()),
            glassSignature(IconGlass.CUSTOM, CustomGlass(sheen = 35))
        )
    }

    @Test
    fun `a store or backup without the custom glass keys reads the defaults`() {
        val stored = mutablePreferencesOf(Pref.iconGlass.key to "SMOKED")
        val read = LauncherPreferences.decode(stored)
        assertEquals(IconGlass.SMOKED, read.iconGlass)
        assertEquals(CustomGlass(), CustomGlass.from(read))

        val json = Json { ignoreUnknownKeys = true }
        val restored = json.decodeFromString(LauncherPrefs.serializer(), """{"iconGlass":"FROSTED"}""")
        assertEquals(IconGlass.FROSTED, restored.iconGlass)
        assertEquals(CustomGlass.DEFAULT_TINT, restored.iconGlassCustomTint)
        assertEquals(CustomGlass.DEFAULT_SHEEN, restored.iconGlassCustomSheen)
        assertEquals(true, restored.iconGlassCustomGrain)
    }

    @Test
    fun `Custom is stored by name and an older build's names still read`() {
        val read = LauncherPreferences.decode(mutablePreferencesOf(Pref.iconGlass.key to "CUSTOM"))
        assertEquals(IconGlass.CUSTOM, read.iconGlass)
        assertEquals(IconGlass.OFF, LauncherPrefs().iconGlass)
        assertEquals(IconGlass.CLEAR, IconGlass.fromName("CLEAR"))
    }

    private companion object {
        const val DELTA = 0.0001f
    }
}

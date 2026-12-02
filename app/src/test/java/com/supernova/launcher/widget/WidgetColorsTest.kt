package com.supernova.launcher.widget

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.WidgetColorMode
import com.supernova.launcher.ui.theme.AccentColor
import com.supernova.launcher.ui.theme.PaletteFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetColorsTest {

    private val palette = PaletteFactory.fromSeed(0xFF3366CC.toInt())

    // Thirteen shades of five families, each answered once.
    @Test
    fun everySystemShadeGetsOneColour() {
        val pairs = WidgetColors.mapping(palette)
        assertEquals(65, pairs.size)
        assertEquals(65, pairs.map { it.first }.distinct().size)
    }

    // The first accent is the palette's primary ramp, shade for shade, and
    // the neutrals follow theirs: the darkest shade of one is the darkest
    // tone, 1000 to tone 0.
    @Test
    fun theRampsLineUpWithTheShades() {
        val byId = WidgetColors.mapping(palette).toMap()
        assertEquals(palette.primary.first(), byId.getValue(android.R.color.system_accent1_1000))
        assertEquals(palette.primary.last(), byId.getValue(android.R.color.system_accent1_0))
        assertEquals(palette.primary[5], byId.getValue(android.R.color.system_accent1_500))
        assertEquals(palette.neutral[8], byId.getValue(android.R.color.system_neutral1_200))
        assertEquals(palette.neutralVariant[3], byId.getValue(android.R.color.system_neutral2_700))
    }

    // The other two accents are not the first one, but of its family.
    @Test
    fun theOtherAccentsAreSoftenedNotCopied() {
        val byId = WidgetColors.mapping(palette).toMap()
        val primary = byId.getValue(android.R.color.system_accent1_500)
        val secondary = byId.getValue(android.R.color.system_accent2_500)
        assertNotEquals(primary, secondary)
        assertEquals(secondary, byId.getValue(android.R.color.system_accent3_500))
    }

    // Nothing is asked of the widgets until the setting is on.
    @Test
    fun theWidgetsKeepTheirOwnColoursByDefault() {
        assertEquals(WidgetColorMode.DEFAULT, LauncherPrefs().widgetColorMode)
        assertEquals("", WidgetColors.key(LauncherPrefs()))
    }

    // What the widgets should wear changes the key, so they are rebound.
    @Test
    fun theKeyFollowsWhatTheWidgetsWear() {
        val accent = LauncherPrefs(widgetColorMode = WidgetColorMode.ACCENT, widgetColorAccent = AccentColor.GREEN)
        val other = accent.copy(widgetColorAccent = AccentColor.RED)
        assertNotEquals(WidgetColors.key(accent), WidgetColors.key(other))
        assertTrue(WidgetColors.key(accent).isNotEmpty())
        // The launcher's colours are the palette's: a new seed is new colours.
        val launcher = LauncherPrefs(widgetColorMode = WidgetColorMode.LAUNCHER, paletteSeed = "#112233")
        assertNotEquals(WidgetColors.key(launcher), WidgetColors.key(launcher.copy(paletteSeed = "#445566")))
        // But the preset accent is no part of it while they follow the palette.
        assertEquals(
            WidgetColors.key(launcher.copy(widgetColorAccent = AccentColor.RED)),
            WidgetColors.key(launcher.copy(widgetColorAccent = AccentColor.GREEN))
        )
    }
}

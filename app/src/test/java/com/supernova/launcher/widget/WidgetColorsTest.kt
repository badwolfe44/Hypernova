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

    // A widget with no choice of its own wears the setting's colours; its own
    // choice wins, and one this build cannot read follows the setting.
    @Test
    fun aWidgetsOwnChoiceWinsOverTheSetting() {
        val accent = LauncherPrefs(widgetColorMode = WidgetColorMode.ACCENT, widgetColorAccent = AccentColor.GREEN)
        assertEquals(WidgetColors.Source.Accent(AccentColor.GREEN), WidgetColors.source(accent))
        assertEquals(WidgetColors.Source.Own, WidgetColors.source(accent, WidgetColors.OWN))
        assertEquals(WidgetColors.Source.Launcher, WidgetColors.source(accent, WidgetColors.LAUNCHER))
        assertEquals(WidgetColors.Source.Seed(0xFF112233.toInt()), WidgetColors.source(accent, "#FF112233"))
        assertEquals(WidgetColors.Source.Accent(AccentColor.GREEN), WidgetColors.source(accent, "from-the-future"))
        assertEquals(WidgetColors.key(accent), WidgetColors.key(accent, null))
        assertEquals("", WidgetColors.key(accent, WidgetColors.OWN))
        assertNotEquals(WidgetColors.key(accent, "#FF112233"), WidgetColors.key(accent, "#FF445566"))
        // A widget can wear colours while the setting leaves the others theirs.
        assertTrue(WidgetColors.key(LauncherPrefs(), "#FF112233").isNotEmpty())
    }

    // A widget set to the launcher's palette while the setting is not: the
    // setting's key misses a Colour palette change, the widget's own key
    // catches it, so the home page signature (which carries the latter)
    // rebinds the widget.
    @Test
    fun aWidgetOnTheLauncherPaletteFollowsItWhenTheSettingDoesNot() {
        for (mode in listOf(WidgetColorMode.DEFAULT, WidgetColorMode.ACCENT, WidgetColorMode.CUSTOM)) {
            val before = LauncherPrefs(widgetColorMode = mode, widgetColorCustom = "#FF112233", paletteSeed = "#112233")
            val after = before.copy(paletteSeed = "#445566")
            assertEquals(WidgetColors.key(before), WidgetColors.key(after))
            assertNotEquals(
                WidgetColors.key(before, WidgetColors.LAUNCHER),
                WidgetColors.key(after, WidgetColors.LAUNCHER)
            )
        }
    }

    // The Custom colour mode wears its colour; with none picked yet, the
    // preset accent stands in.
    @Test
    fun theCustomModeWearsItsColourOrTheAccent() {
        val custom = LauncherPrefs(widgetColorMode = WidgetColorMode.CUSTOM, widgetColorAccent = AccentColor.RED)
        assertEquals(WidgetColors.Source.Accent(AccentColor.RED), WidgetColors.source(custom))
        assertEquals(
            WidgetColors.Source.Seed(0xFF8D6E63.toInt()),
            WidgetColors.source(custom.copy(widgetColorCustom = "#808D6E63"))
        )
        assertNotEquals(
            WidgetColors.key(custom.copy(widgetColorCustom = "#FF112233")),
            WidgetColors.key(custom.copy(widgetColorCustom = "#FF445566"))
        )
    }

    // Stored colours read back opaque (a palette has no opacity); anything
    // else reads as no colour.
    @Test
    fun storedColoursParseOpaque() {
        assertEquals(0xFF112233.toInt(), WidgetColors.parseColor("#112233"))
        assertEquals(0xFF112233.toInt(), WidgetColors.parseColor("#00112233"))
        assertEquals(0xFFABCDEF.toInt(), WidgetColors.parseColor("abcdef"))
        assertEquals(null, WidgetColors.parseColor(""))
        assertEquals(null, WidgetColors.parseColor("#12345"))
        assertEquals(null, WidgetColors.parseColor("#GG2233"))
        assertEquals(null, WidgetColors.parseColor(WidgetColors.OWN))
        assertEquals("#FF112233", WidgetColors.format(0x00112233))
        assertEquals(0xFF607D8B.toInt(), WidgetColors.parseColor(WidgetColors.format(0xFF607D8B.toInt())))
    }

    // The widget-only presets add colours the accents don't have.
    @Test
    fun theExtraPresetsAreNewColours() {
        val colours = WidgetColors.EXTRA_PRESETS.map { it.second }
        assertEquals(colours.size, colours.distinct().size)
        assertEquals(WidgetColors.EXTRA_PRESETS.size, WidgetColors.EXTRA_PRESETS.map { it.first }.distinct().size)
    }
}

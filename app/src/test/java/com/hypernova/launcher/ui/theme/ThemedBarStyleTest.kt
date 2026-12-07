package com.hypernova.launcher.ui.theme

import com.hypernova.launcher.ui.DesktopSearchBarConfig
import com.hypernova.launcher.ui.DrawerSearchBarConfig
import com.hypernova.launcher.ui.SearchBarConfig
import kotlin.test.Test
import kotlin.test.assertEquals

class ThemedBarStyleTest {

    @Test
    fun plainBarWearsTheIconsColors() {
        for (night in listOf(false, true)) {
            val bar = ThemedColors.barStyle(SurfaceStyle(), themedIcons = true, night)
            assertEquals(ThemedColors.plate(night).spec, bar.surface)
            assertEquals(ThemedColors.glyph(night).spec, bar.text)
            assertEquals(ThemedColors.glyph(night).spec, bar.accent)
        }
    }

    // Only a bar with a plate takes the glyph's colour: a glass one and the
    // drawer's outlined field are see-through, so they keep their own.
    @Test
    fun onlyBarsWithAPlateAreThemed() {
        assertEquals(
            listOf(SurfaceId.SEARCH_BAR, SurfaceId.DRAWER_SEARCH_BAR),
            Styles.themedBars(SearchBarConfig())
        )
        assertEquals(
            listOf(SurfaceId.SEARCH_BAR),
            Styles.themedBars(SearchBarConfig(drawer = DrawerSearchBarConfig(filled = false)))
        )
        assertEquals(
            listOf(SurfaceId.SEARCH_BAR),
            Styles.themedBars(SearchBarConfig(drawer = DrawerSearchBarConfig(glass = "FROSTED")))
        )
        assertEquals(
            listOf(SurfaceId.DRAWER_SEARCH_BAR),
            Styles.themedBars(SearchBarConfig(desktop = DesktopSearchBarConfig(glass = "FROSTED")))
        )
    }

    @Test
    fun withoutThemedIconsNothingChanges() {
        assertEquals(SurfaceStyle(), ThemedColors.barStyle(SurfaceStyle(), themedIcons = false, night = true))
    }

    @Test
    fun anyColorOfItsOwnKeepsTheWholeBar() {
        val color = ColorSpec(fixed = "#FF102030")
        val own = listOf(SurfaceStyle(surface = color), SurfaceStyle(text = color), SurfaceStyle(accent = color))
        for (style in own) assertEquals(style, ThemedColors.barStyle(style, themedIcons = true, night = false))
    }

    // Both modes', today's and v0.3.0's, with an opacity of their own too.
    @Test
    fun setupsTintTurnsWithTheIcons() {
        assertEquals(4, ThemedColors.TINTED_BARS.distinct().size)
        for (tint in ThemedColors.TINTED_BARS) {
            for (night in listOf(false, true)) {
                assertEquals(ThemedColors.bar(night), ThemedColors.barStyle(tint, themedIcons = true, night))
            }
            assertEquals(tint, ThemedColors.barStyle(tint, themedIcons = false, night = false))
            val faded = tint.copy(alpha = 0.5f)
            assertEquals(
                ThemedColors.bar(night = true).copy(alpha = 0.5f),
                ThemedColors.barStyle(faded, themedIcons = true, night = true)
            )
            val recoloured = tint.copy(text = ColorSpec(fixed = "#FFFFFFFF"))
            assertEquals(recoloured, ThemedColors.barStyle(recoloured, themedIcons = true, night = false))
        }
    }

    @Test
    fun opacityAndContrastOfItsOwnStay() {
        val bar = ThemedColors.barStyle(SurfaceStyle(alpha = 0.5f, minContrast = 40), themedIcons = true, night = false)
        assertEquals(0.5f, bar.alpha)
        assertEquals(40, bar.minContrast)
        assertEquals(ThemedColors.plate(night = false).spec, bar.surface)
    }

    // A style stored before SECONDARY was a role reads as it was, and one
    // the Tinted finish stores now, with SECONDARY in it, reads back whole.
    @Test
    fun stylesWithAndWithoutTheSecondaryRoleDecode() {
        val old = """{"surfaces":{"SEARCH_BAR":{"surface":{"role":"NEUTRAL","tone":20},""" +
            """"text":{"role":"PRIMARY","tone":80},"accent":{"role":"PRIMARY","tone":80}}}}"""
        assertEquals(ThemedColors.TINTED_BARS[3], StyleConfig.decode(old).styleFor(SurfaceId.SEARCH_BAR))

        val now = StyleConfig.EMPTY.with(SurfaceId.SEARCH_BAR, ThemedColors.bar(night = true))
        assertEquals(now, StyleConfig.decode(now.encode()))
        assertEquals(ColorSpec(PaletteRole.SECONDARY, 20), now.styleFor(SurfaceId.SEARCH_BAR).surface)
    }
}

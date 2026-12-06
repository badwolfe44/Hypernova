package com.supernova.launcher.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The popup menu's Icons colour (#33): an optional key in the popup's style.
class PopupIconColourTest {

    private val red = 0xFFE53935.toInt()

    // Settings saved before the slot existed have no icons key: the popup's
    // style still decodes, with the icons at default (the text colour).
    @Test
    fun aStyleWithoutTheKeyDecodesAtDefault() {
        val raw = """{"surfaces":{"POPUP":{"surface":{"fixed":"#FF102030"},"text":{"fixed":"#FFFFFFFF"}}}}"""
        val popup = StyleConfig.decode(raw).styleFor(SurfaceId.POPUP)
        assertEquals("#FF102030", popup.surface.fixed)
        assertTrue(popup.icons.isDefault)
    }

    // Unset, nothing new is written: the stored text is what it always was.
    @Test
    fun anUnsetSlotWritesNoKey() {
        val config = StyleConfig().with(SurfaceId.POPUP, SurfaceStyle(text = ColorSpec(fixed = "#FFFFFFFF")))
        assertFalse(config.encode().contains("icons"))
    }

    @Test
    fun aSetSlotRoundTrips() {
        val style = SurfaceStyle(icons = ColorSpec(fixed = "#FFE53935"))
        val config = StyleConfig().with(SurfaceId.POPUP, style)
        assertEquals(style, StyleConfig.decode(config.encode()).styleFor(SurfaceId.POPUP))
    }

    // A style holding only an icons colour is kept, and cleared it goes.
    @Test
    fun anIconsOnlyStyleIsNotEmpty() {
        assertFalse(SurfaceStyle(icons = ColorSpec(role = PaletteRole.PRIMARY, tone = 40)).isEmpty())
        assertTrue(SurfaceStyle().isEmpty())
        val cleared = StyleConfig()
            .with(SurfaceId.POPUP, SurfaceStyle(icons = ColorSpec(fixed = "#FFE53935")))
            .with(SurfaceId.POPUP, SurfaceStyle())
        assertEquals(StyleConfig.EMPTY, cleared)
    }

    // Only the popup menu reads it; unset, its icons keep the text colour.
    @Test
    fun onlyThePopupTakesTheColour() {
        assertEquals(red, Styles.iconsFor(SurfaceId.POPUP, red))
        assertNull(Styles.iconsFor(SurfaceId.POPUP, null))
        for (id in SurfaceId.entries.filter { it != SurfaceId.POPUP }) {
            assertNull(id.name, Styles.iconsFor(id, red))
        }
    }

    // A surface built with no icon colour tints its icons with its text.
    @Test
    fun theIconFallsBackToTheText() {
        val surface = ResolvedSurface(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), red, null)
        assertEquals(0xFFFFFFFF.toInt(), surface.icon)
    }
}

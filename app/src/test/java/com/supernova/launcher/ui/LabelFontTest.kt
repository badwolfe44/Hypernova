package com.supernova.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelFontTest {

    // The weights added next to Default are stored and read back by name,
    // case-insensitively, like every other font.
    @Test
    fun weightsRoundTripByName() {
        for (font in listOf(LabelFont.LIGHT, LabelFont.MEDIUM, LabelFont.BOLD)) {
            assertEquals(font, LabelFont.fromName(font.name))
            assertEquals(font, LabelFont.fromName(font.name.lowercase()))
        }
    }

    // A font saved before the weights existed reads back as it was written,
    // and an unknown name still falls back to Default.
    @Test
    fun existingFontsAndFallbackAreUnchanged() {
        assertEquals(LabelFont.CONDENSED, LabelFont.fromName("CONDENSED"))
        assertEquals(LabelFont.SERIF, LabelFont.fromName("SERIF"))
        assertEquals(LabelFont.MONOSPACE, LabelFont.fromName("MONOSPACE"))
        assertEquals(LabelFont.DEFAULT, LabelFont.fromName("NO_SUCH_FONT"))
    }

    // Default stays first, so a fresh install and the font menu both lead with it.
    @Test
    fun defaultStaysFirst() {
        assertEquals(LabelFont.DEFAULT, LabelFont.entries.first())
        assertTrue(LabelFont.entries.indexOf(LabelFont.LIGHT) < LabelFont.entries.indexOf(LabelFont.SERIF))
    }

    // Custom (#122) is stored by name like the rest and comes last, after
    // the built-in fonts.
    @Test
    fun customRoundTripsByNameAndComesLast() {
        assertEquals(LabelFont.CUSTOM, LabelFont.fromName("CUSTOM"))
        assertEquals(LabelFont.CUSTOM, LabelFont.fromName("custom"))
        assertEquals(LabelFont.CUSTOM, LabelFont.entries.last())
    }
}

package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Older app icons: the pre-adaptive bitmap found for an adaptive icon.
class LegacyIconPathTest {

    private val adaptive = "res/mipmap-anydpi-v26/ic_launcher.xml"

    @Test
    fun theDensestBitmapOfTheSameNameIsPicked() {
        val entries = listOf(
            adaptive,
            "res/mipmap-mdpi-v4/ic_launcher.png",
            "res/mipmap-xxxhdpi-v4/ic_launcher.png",
            "res/mipmap-xhdpi-v4/ic_launcher.png",
            "res/mipmap-xxxhdpi-v4/ic_launcher_foreground.png"
        )
        assertEquals("res/mipmap-xxxhdpi-v4/ic_launcher.png", LegacyIconPath.pick(adaptive, entries))
        assertEquals(640, LegacyIconPath.densityOf("res/mipmap-xxxhdpi-v4/ic_launcher.png"))
    }

    @Test
    fun adaptiveAndQualifiedFoldersAreSkipped() {
        val entries = listOf(
            adaptive,
            "res/mipmap-xxxhdpi-v26/ic_launcher.png",
            "res/mipmap-night-xxxhdpi/ic_launcher.png",
            "res/mipmap-anydpi/ic_launcher.png",
            "res/drawable-xxxhdpi/ic_launcher.png",
            "res/mipmap-hdpi/ic_launcher.9.png",
            "res/mipmap-hdpi/ic_launcher.webp"
        )
        assertEquals("res/mipmap-hdpi/ic_launcher.webp", LegacyIconPath.pick(adaptive, entries))
        assertEquals(240, LegacyIconPath.densityOf("res/mipmap-hdpi/ic_launcher.webp"))
    }

    @Test
    fun theRoundIconStandsInWhenThereIsNoOther() {
        val entries = listOf("res/mipmap-xxhdpi/ic_launcher_round.png", "res/mipmap-anydpi-v26/ic_launcher_round.xml")
        assertEquals("res/mipmap-xxhdpi/ic_launcher_round.png", LegacyIconPath.pick(adaptive, entries))
    }

    @Test
    fun anAppWithOnlyAnAdaptiveIconKeepsIt() {
        val entries = listOf(adaptive, "res/mipmap-anydpi-v26/ic_launcher_round.xml")
        assertNull(LegacyIconPath.pick(adaptive, entries))
    }

    // Shortened resource paths ("res/Ab.xml") don't name the icon.
    @Test
    fun shortenedPathsFindNothing() {
        assertNull(LegacyIconPath.pick("res/Ab.xml", listOf("res/Ac.png", "res/mipmap-xxhdpi/Ab.png")))
    }

    @Test
    fun aPlainFolderCountsAsMdpi() {
        val entries = listOf("res/drawable/app_icon.png", "res/drawable-ldpi/app_icon.png")
        assertEquals("res/drawable/app_icon.png", LegacyIconPath.pick("res/drawable-anydpi-v26/app_icon.xml", entries))
        assertEquals(160, LegacyIconPath.densityOf("res/drawable/app_icon.png"))
    }
}

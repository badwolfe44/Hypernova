package com.supernova.launcher.onboarding

import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconPackChoiceTest {

    // No pack installed: the Finish step shows no pack row at all.
    @Test
    fun noInstalledPackMeansNoRow() {
        assertTrue(OnboardingChoices.iconPackOptions(emptyList()).isEmpty())
    }

    // System leads the row, then each pack in the order found, once each.
    @Test
    fun systemComesFirstThenThePacks() {
        assertEquals(
            listOf(OnboardingChoices.NO_ICON_PACK, "com.example.packa", "com.example.packb"),
            OnboardingChoices.iconPackOptions(listOf("com.example.packa", "com.example.packb", "com.example.packa"))
        )
    }

    // A fresh install has no pack, so its tile, System, is the chosen one.
    @Test
    fun systemIsChosenByDefault() {
        assertEquals(OnboardingChoices.NO_ICON_PACK, LauncherPrefs().iconPack)
    }

    // A tile writes only the icon pack setting, as Settings' picker does;
    // System writes it back to no pack.
    @Test
    fun aTileWritesTheIconPackSetting() {
        val pack = OnboardingChoices.iconPackWrites("com.example.packa")
        assertEquals(listOf(Pref.iconPack), pack.map { it.spec })
        assertEquals(listOf("com.example.packa"), pack.map { it.value })
        assertEquals(listOf(""), OnboardingChoices.iconPackWrites(OnboardingChoices.NO_ICON_PACK).map { it.value })
    }
}

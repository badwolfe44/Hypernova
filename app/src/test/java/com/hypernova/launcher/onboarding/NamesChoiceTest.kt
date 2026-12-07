package com.hypernova.launcher.onboarding

import com.hypernova.launcher.ui.LabelFont
import com.hypernova.launcher.data.LauncherPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NamesChoiceTest {

    // A lettering the step has a tile for is that tile.
    @Test
    fun aLetteringWithATileIsThatTile() {
        assertEquals(
            OnboardingChoices.Names.SERIF,
            OnboardingChoices.Names.of(LauncherPrefs(showLabels = true, labelFont = LabelFont.SERIF))
        )
        assertEquals(OnboardingChoices.Names.HIDDEN, OnboardingChoices.Names.of(LauncherPrefs(showLabels = false)))
    }

    // Light, Medium and Bold are chosen in Settings and have no tile. The
    // step used to throw on them, so running the setup again crashed.
    @Test
    fun aLetteringWithNoTileChoosesNoneInsteadOfFailing() {
        listOf(LabelFont.LIGHT, LabelFont.MEDIUM, LabelFont.BOLD).forEach { font ->
            assertNull(OnboardingChoices.Names.of(LauncherPrefs(showLabels = true, labelFont = font)))
        }
    }
}

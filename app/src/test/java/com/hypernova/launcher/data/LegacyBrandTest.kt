package com.hypernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LegacyBrandTest {

    private val release = "com.hypernova.launcher"
    private val debug = "com.hypernova.launcher.debug"

    @Test
    fun `a backup without the old name is returned untouched`() {
        val raw = """{"items":[{"packageName":"com.android.chrome"}]}"""
        assertSame(raw, LegacyBrand.adopt(raw, release))
    }

    @Test
    fun `the old package becomes this install's package`() {
        assertEquals(
            """{"packageName":"com.hypernova.launcher.debug"}""",
            LegacyBrand.adopt("""{"packageName":"com.supernova.launcher"}""", debug)
        )
        assertEquals(
            """{"packageName":"com.hypernova.launcher"}""",
            LegacyBrand.adopt("""{"packageName":"com.supernova.launcher.debug"}""", release)
        )
    }

    @Test
    fun `class names move to the new namespace`() {
        assertEquals(
            """{"className":"com.hypernova.launcher.SettingsActivity"}""",
            LegacyBrand.adopt("""{"className":"com.supernova.launcher.SettingsActivity"}""", debug)
        )
    }

    @Test
    fun `components in long and short form, escaped or not`() {
        assertEquals(
            """component=com.hypernova.launcher.debug/com.hypernova.launcher.SettingsActivity;end""",
            LegacyBrand.adopt("""component=com.supernova.launcher.debug/com.supernova.launcher.SettingsActivity;end""", debug)
        )
        assertEquals(
            """component=com.hypernova.launcher.debug/com.hypernova.launcher.SettingsActivity;end""",
            LegacyBrand.adopt("""component=com.supernova.launcher/.SettingsActivity;end""", debug)
        )
        assertEquals(
            """"com.hypernova.launcher\/com.hypernova.launcher.ui.X"""",
            LegacyBrand.adopt(""""com.supernova.launcher\/.ui.X"""", release)
        )
    }

    @Test
    fun `intent packages, actions and extras`() {
        assertEquals(
            "intent:#Intent;action=com.hypernova.launcher.APPLY_ICON_THEME;package=com.hypernova.launcher;" +
                "S.com.hypernova.launcher.extra.HOME_OFFSET=1;end",
            LegacyBrand.adopt(
                "intent:#Intent;action=com.supernova.launcher.APPLY_ICON_THEME;package=com.supernova.launcher;" +
                    "S.com.supernova.launcher.extra.HOME_OFFSET=1;end",
                release
            )
        )
    }

    @Test
    fun `launcher actions placed as icons, escaped or not`() {
        assertEquals(
            """{"intentUri":"hypernova://action/OPEN_DRAWER"}""",
            LegacyBrand.adopt("""{"intentUri":"supernova://action/OPEN_DRAWER"}""", release)
        )
        assertEquals(
            """{"intentUri":"hypernova:\/\/action\/JUMP_TO_PAGE?p=2"}""",
            LegacyBrand.adopt("""{"intentUri":"supernova:\/\/action\/JUMP_TO_PAGE?p=2"}""", release)
        )
        assertEquals(
            "OPEN_DRAWER",
            com.hypernova.launcher.gesture.ActionShortcut.decode(
                LegacyBrand.adopt("supernova://action/OPEN_DRAWER", release)
            )?.action?.name
        )
    }

    @Test
    fun `icons picked from another app keep their source`() {
        assertEquals(
            """{"iconPackPackage":"hypernova:app","iconDrawableName":"0/com.android.chrome/com.google.Main"}""",
            LegacyBrand.adopt(
                """{"iconPackPackage":"supernova:app","iconDrawableName":"0/com.android.chrome/com.google.Main"}""",
                release
            )
        )
    }

    @Test
    fun `other apps that merely contain the word are left alone`() {
        val raw = """{"packageName":"com.example.supernovawallpapers","label":"My supernova photos"}"""
        assertEquals(raw, LegacyBrand.adopt(raw, release))
    }
}

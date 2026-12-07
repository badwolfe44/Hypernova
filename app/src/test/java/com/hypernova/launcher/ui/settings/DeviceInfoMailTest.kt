package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceInfoMailTest {

    private val details = DeviceInfoMail.Details(
        version = "v0.3.0 (42)",
        androidRelease = "14",
        apiLevel = 34,
        device = "Google Pixel 8",
        widthPx = 1080,
        heightPx = 2400,
        densityDpi = 420,
        gridRows = 6,
        gridCols = 5,
        iconPackLabel = "Simply Minimal Icons",
        iconPackPackage = "com.example.minimal"
    )

    // Stands in for Context.getString with the English text of each string
    // the body uses.
    private val english = mapOf(
        R.string.device_info_heading to "Device details",
        R.string.device_info_line to "%1\$s: %2\$s",
        R.string.device_info_app to "Hypernova",
        R.string.device_info_app_value to "%1\$s",
        R.string.device_info_android to "Android",
        R.string.device_info_android_value to "%1\$s (API %2\$d)",
        R.string.device_info_device to "Device",
        R.string.device_info_screen to "Screen",
        R.string.device_info_screen_value to "%1\$d × %2\$d px, %4\$s (%3\$d)",
        R.string.device_info_grid to "Home grid",
        R.string.grid_value to "%1\$d × %2\$d",
        R.string.device_info_icon_pack to "Icon pack",
        R.string.icon_pack_system to "System default"
    )

    private fun body(details: DeviceInfoMail.Details) =
        DeviceInfoMail.body(details) { id, args -> english.getValue(id).format(*args) }

    @Test
    fun theBodyLeavesRoomToWriteThenListsEachDetail() {
        assertEquals(
            "\n\nDevice details\n" +
                "Hypernova: v0.3.0 (42)\n" +
                "Android: 14 (API 34)\n" +
                "Device: Google Pixel 8\n" +
                "Screen: 1080 × 2400 px, xxhdpi (420)\n" +
                "Home grid: 6 × 5\n" +
                "Icon pack: Simply Minimal Icons (com.example.minimal)\n",
            body(details)
        )
    }

    @Test
    fun noPackAppliedSaysTheSystemIcons() {
        val text = body(details.copy(iconPackLabel = null, iconPackPackage = null))
        assertTrue(text.contains("Icon pack: System default\n"))
    }

    @Test
    fun aPackWithoutALabelOfItsOwnIsNamedByItsPackage() {
        assertEquals(
            "com.example.minimal",
            DeviceInfoMail.iconPack(details.copy(iconPackLabel = "com.example.minimal"), "System default")
        )
        assertEquals(
            "com.example.minimal",
            DeviceInfoMail.iconPack(details.copy(iconPackLabel = null), "System default")
        )
        assertEquals("System default", DeviceInfoMail.iconPack(details.copy(iconPackPackage = ""), "System default"))
    }

    @Test
    fun eachDpiFallsInAndroidsDensityBucket() {
        assertEquals("ldpi", DeviceInfoMail.densityBucket(120))
        assertEquals("mdpi", DeviceInfoMail.densityBucket(160))
        assertEquals("hdpi", DeviceInfoMail.densityBucket(240))
        assertEquals("xhdpi", DeviceInfoMail.densityBucket(320))
        assertEquals("xxhdpi", DeviceInfoMail.densityBucket(400))
        assertEquals("xxhdpi", DeviceInfoMail.densityBucket(480))
        assertEquals("xxxhdpi", DeviceInfoMail.densityBucket(560))
    }

    @Test
    fun mailtoLinkCarriesSubjectAndBodyEncoded() {
        assertEquals(
            "mailto:?subject=Hypernova%20device%20info" +
                "&body=%0A%0ADevice%20details%0AScreen%3A%201080%20%C3%97%202400%20px%2C%20a%26b%3Dc%3F%2B%0A",
            DeviceInfoMail.mailtoUri(
                "Hypernova device info",
                "\n\nDevice details\nScreen: 1080 × 2400 px, a&b=c?+\n"
            )
        )
    }
}

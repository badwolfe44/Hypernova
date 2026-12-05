package com.supernova.launcher.ui.theme

import com.supernova.launcher.data.LauncherPrefs
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

// Night mode's Auto at a place of the user's choosing (#98): what is stored,
// what reads back, the built-in cities, and the night it gives.
class NightLocationTest {

    // Kept in the style settings, as LauncherPrefs has no room for another
    // field. Style settings and backups written before it have no place,
    // which leaves Auto on the time zone's estimate.
    @Test
    fun styleSettingsAndBackupsWithoutAPlaceReadAsUnset() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val config = StyleConfig.decode(older)
        assertEquals("", config.nightLocation)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertNull(NightLocation.of(LauncherPrefs(styleConfig = older)))
        assertNull(NightLocation.of(LauncherPrefs()))

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val backup = json.decodeFromString(LauncherPrefs.serializer(), """{"gridRows":5,"themeMode":"AUTO"}""")
        assertEquals("", NightLocation.storedIn(backup))
        assertNull(NightLocation.of(backup))
    }

    @Test
    fun aPlaceIsKeptBesideTheStyleSettingsAndInABackup() {
        val older = """{"surfaces":{"DOCK":{"alpha":0.5}},"pinnedColors":["#112233"]}"""
        val stored = NightLocation.into(older, "-33.8688,151.2093")
        val config = StyleConfig.decode(stored)
        assertEquals("-33.8688,151.2093", config.nightLocation)
        assertEquals(0.5f, config.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(listOf("#112233"), config.pinnedColors)
        assertEquals(StyleConfig.decode(older), StyleConfig.decode(NightLocation.into(stored, "")))
        // A place alone is still written; taken away again, nothing is.
        val alone = NightLocation.into("", "1,2")
        assertEquals(NightLocation.Place(1.0, 2.0), NightLocation.of(LauncherPrefs(styleConfig = alone)))
        assertEquals("", NightLocation.into(alone, ""))

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val prefs = LauncherPrefs(styleConfig = stored)
        val back = json.decodeFromString(LauncherPrefs.serializer(), json.encodeToString(LauncherPrefs.serializer(), prefs))
        assertEquals(NightLocation.Place(-33.8688, 151.2093), NightLocation.of(back))
    }

    @Test
    fun nothingStoredOrSomethingUnreadableIsUnset() {
        assertNull(NightLocation.parse(""))
        assertNull(NightLocation.parse("x"))
        assertNull(NightLocation.parse("48.8"))
        assertNull(NightLocation.parse("48.8,2.3,1"))
        assertNull(NightLocation.parse("north,east"))
        assertNull(NightLocation.parse("91,0"))
        assertNull(NightLocation.parse("0,-180.5"))
        assertNull(NightLocation.parse("NaN,0"))
    }

    @Test
    fun aPlaceRoundTripsToFourDecimalsWhateverTheLanguage() {
        val place = NightLocation.Place(-33.86881, 151.20929)
        val stored = NightLocation.encode(place)
        assertEquals("-33.8688,151.2093", stored)
        assertEquals(NightLocation.Place(-33.8688, 151.2093), NightLocation.parse(stored))
        assertEquals("0,-0.5", NightLocation.encode(NightLocation.Place(-0.00001, -0.5)))
        assertEquals("-33.8688" to "151.2093", NightLocation.coordinates(NightLocation.parse(stored)!!))
    }

    @Test
    fun typedNumbersTakeACommaOrAMinusSignAndHoldToTheirRanges() {
        assertEquals(NightLocation.Place(48.85, 2.35), NightLocation.place(" 48,85 ", "2.35"))
        assertEquals(NightLocation.Place(-12.5, -77.0), NightLocation.place("−12.5", "-77"))
        assertEquals(NightLocation.Place(90.0, -180.0), NightLocation.place("90", "-180"))
        assertNull(NightLocation.place("", "2"))
        assertNull(NightLocation.place("90.1", "2"))
        assertNull(NightLocation.place("10", "181"))
    }

    @Test
    fun eachFieldIsCheckedOnItsOwnSoTheDialogCanMarkTheOneThatIsWrong() {
        assertEquals(48.85, NightLocation.latitude("48,85")!!, 0.0)
        assertEquals(-12.5, NightLocation.latitude("−12.5")!!, 0.0)
        assertNull(NightLocation.latitude("200"))
        assertEquals(-180.0, NightLocation.longitude("-180")!!, 0.0)
        assertNull(NightLocation.longitude("200"))
        assertNull(NightLocation.longitude(""))
    }

    @Test
    fun theFieldsLetACommaDecimalAndTheMinusSignThrough() {
        "-33,45 −33.45 +0".filter { it != ' ' }.forEach { char ->
            assertTrue("$char", char in NightLocation.TYPED_CHARACTERS)
        }
    }

    @Test
    fun everyCityIsInRangeListedOnceAndFoundAgainFromWhatIsStored() {
        val cities = NightCities.all
        assertTrue("a list worth picking from", cities.size in 150..400)
        assertEquals(cities.size, cities.map { it.label }.toSet().size)
        assertEquals(cities.size, cities.map { NightLocation.encode(it.place) }.toSet().size)
        cities.forEach { city ->
            assertTrue(city.label, city.latitude in -90.0..90.0 && city.longitude in -180.0..180.0)
            assertEquals(city.label, NightLocation.cityOf(NightLocation.encode(city.place))?.label)
        }
        assertNull(NightLocation.cityOf(""))
        assertNull(NightLocation.cityOf("10,10"))
    }

    @Test
    fun theCitySearchIgnoresCaseAndAccents() {
        assertEquals(NightCities.all, NightLocation.search("  "))
        assertEquals(listOf("São Paulo, Brazil"), NightLocation.search("sao paulo").map { it.label })
        assertEquals(listOf("Tromsø, Norway"), NightLocation.search("TROMSO").map { it.label })
        assertTrue(NightLocation.search("paris").any { it.label == "Paris, France" })
        assertTrue(NightLocation.search("japan").size > 3)
        assertEquals(emptyList<NightCities.City>(), NightLocation.search("atlantis"))
    }

    @Test
    fun aPlaceGivesItsOwnSunsetAndNoPlaceKeepsTheTimeZoneEstimate() {
        val date = LocalDate.of(2026, 12, 21)
        val zone = ZoneId.of("Europe/Paris")
        val paris = NightLocation.parse(NightLocation.encode(NightLocation.Place(48.8566, 2.3522)))
        val night = NightWindow.of(date, zone, paris) as NightWindow.Tonight.Window
        // Almanac: sunset 16:56, sunrise 08:42.
        assertTrue("sunset ${night.sunset}", kotlin.math.abs(night.sunset - (16 * 60 + 56)) <= 4)
        assertTrue("sunrise ${night.sunrise}", kotlin.math.abs(night.sunrise - (8 * 60 + 42)) <= 4)

        val (lat, lon) = NightWindow.estimate(zone)
        val estimated = SolarTimes.of(date, lat, lon, zone)!!
        assertEquals(
            NightWindow.Tonight.Window(estimated.sunset, estimated.sunrise),
            NightWindow.of(date, zone, null)
        )
    }

    @Test
    fun aPlaceInsideThePolarCircleIsDarkAllDayInWinter() {
        val longyearbyen = NightLocation.cityOf("78.2232,15.6267")!!.place
        assertEquals(
            NightWindow.Tonight.AllDay(dark = true),
            NightWindow.of(LocalDate.of(2026, 12, 21), ZoneId.of("Arctic/Longyearbyen"), longyearbyen)
        )
        assertEquals(
            NightWindow.Tonight.AllDay(dark = false),
            NightWindow.of(LocalDate.of(2026, 6, 21), ZoneId.of("Arctic/Longyearbyen"), longyearbyen)
        )
    }
}

package com.hypernova.launcher.ui.theme

import com.hypernova.launcher.data.LauncherPrefs
import java.text.Normalizer
import java.util.Locale

// Where Night mode's Auto works out sunset and sunrise for (#98): a city
// from the built-in list or a latitude and longitude typed in, kept as
// "latitude,longitude" in degrees in the style settings
// (StyleConfig.nightLocation). Nothing stored (or anything that doesn't read
// as a place) leaves the time zone estimate in charge. No location access,
// nothing online: the list ships with the app.
object NightLocation {

    // The value stored under these settings; "" for none.
    fun storedIn(prefs: LauncherPrefs): String = StyleConfig.decode(prefs.styleConfig).nightLocation

    // The place these settings give Auto; null for the time zone's estimate.
    fun of(prefs: LauncherPrefs): Place? = parse(storedIn(prefs))

    // The style settings' text with `stored` as the place, all else kept.
    fun into(styleConfig: String, stored: String): String =
        StyleConfig.decode(styleConfig).copy(nightLocation = stored).encode()

    data class Place(val latitude: Double, val longitude: Double)

    // The stored value as a place; null for unset, or for something that
    // isn't two numbers in range.
    fun parse(stored: String): Place? {
        val parts = stored.split(',')
        if (parts.size != 2) return null
        return place(parts[0], parts[1])
    }

    // Two typed numbers as a place, a comma for the decimal point taken as
    // well; null when either is not a number or out of range.
    fun place(latitude: String, longitude: String): Place? {
        val lat = latitude(latitude) ?: return null
        val lon = longitude(longitude) ?: return null
        return Place(lat, lon)
    }

    // One typed field on its own, so the dialog can mark the one that's
    // wrong: null when it is not a number or out of its range.
    fun latitude(text: String): Double? = number(text)?.takeIf { it in -90.0..90.0 }

    fun longitude(text: String): Double? = number(text)?.takeIf { it in -180.0..180.0 }

    // What a coordinate field lets through: digits, a sign, and a point or
    // a comma for the decimal - the minus sign (U+2212) as well as the
    // hyphen, so a pasted value reaches number() whole.
    const val TYPED_CHARACTERS = "0123456789+-.,−"

    // The value to store, to four decimals (about 10 m), the same digits
    // whatever the phone's language.
    fun encode(place: Place): String = "${format(place.latitude)},${format(place.longitude)}"

    // For display: as stored, a comma and a space between the two.
    fun coordinates(place: Place): Pair<String, String> = format(place.latitude) to format(place.longitude)

    // The built-in city a stored value is, if it is one.
    fun cityOf(stored: String): NightCities.City? {
        val place = parse(stored) ?: return null
        val encoded = encode(place)
        return NightCities.all.firstOrNull { encode(it.place) == encoded }
    }

    // The cities whose name or country contains every word of the query,
    // accents and case aside; the whole list for a blank query.
    fun search(query: String): List<NightCities.City> {
        val words = fold(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return NightCities.all
        return NightCities.all.filter { city ->
            val text = fold(city.label)
            words.all { it in text }
        }
    }

    private fun number(text: String): Double? =
        text.trim().replace(',', '.').replace('−', '-').toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun format(value: Double): String {
        val text = String.format(Locale.ROOT, "%.4f", value).trimEnd('0').trimEnd('.')
        return if (text == "-0") "0" else text
    }

    private fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            // The few letters that are not a letter and an accent.
            .replace("ø", "o").replace("æ", "ae").replace("ß", "ss").replace("ł", "l")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
}

package com.supernova.launcher.feed

import java.net.URLEncoder

// A places card: saved places, each opening the user's maps app through a
// geo: link. Nothing is looked up here or anywhere else - no location
// access, no network: the maps app is handed the text the user typed, an
// address to search for or a latitude and longitude to drop a pin on.
object CardPlaces {

    // How many places one card holds.
    const val MAX = 8

    // The bounds a latitude and a longitude have.
    private const val MAX_LATITUDE = 90.0
    private const val MAX_LONGITUDE = 180.0

    // "48.8584, 2.2945", "-33.86 151.21", "+40.7;-74": two decimal numbers,
    // kept as typed (Double's own text would turn 0.0001 into 1.0E-4).
    private val COORDINATES = Regex("""^\s*([-+]?\d{1,3}(?:\.\d+)?)\s*[,;\s]\s*([-+]?\d{1,3}(?:\.\d+)?)\s*$""")

    fun isPlaces(card: FeedCard): Boolean = FeaturedType.fromName(card.featuredType) == FeaturedType.PLACES

    // The latitude and longitude the text names, as typed less a leading +,
    // or null when it is not a pair of coordinates in range (an address).
    fun coordinates(text: String): Pair<String, String>? {
        val match = COORDINATES.matchEntire(text) ?: return null
        val lat = match.groupValues[1].removePrefix("+")
        val lon = match.groupValues[2].removePrefix("+")
        val inRange = (lat.toDoubleOrNull()?.let { kotlin.math.abs(it) <= MAX_LATITUDE } ?: false) &&
            (lon.toDoubleOrNull()?.let { kotlin.math.abs(it) <= MAX_LONGITUDE } ?: false)
        return if (inRange) lat to lon else null
    }

    // A place's address as shown: coordinates are digits and separators
    // with no direction of their own, so in a right-to-left layout they
    // would read longitude first ("2.2945 ,48.8584"). Isolated left to
    // right, they read as typed while the line keeps its own direction.
    // An address is shown as it is.
    fun displayAddress(text: String): String =
        if (coordinates(text) != null) "$LTR_ISOLATE$text$POP_ISOLATE" else text

    private const val LTR_ISOLATE = '\u2066'
    private const val POP_ISOLATE = '\u2069'

    // The link a place opens: coordinates drop a pin there, labelled with
    // the place's name; an address (or, with none, the name) is searched
    // for. Null for a place with nothing in it.
    fun geoUri(place: CardPlace): String? {
        val name = place.name.trim()
        val address = place.address.trim()
        val point = coordinates(address)
        if (point != null) {
            val (lat, lon) = point
            val label = if (name.isEmpty()) "" else "(${encode(name)})"
            return "geo:$lat,$lon?q=$lat,$lon$label"
        }
        val query = address.ifEmpty { name }
        if (query.isEmpty()) return null
        return "geo:0,0?q=${encode(query)}"
    }

    // What the editor saves: each place trimmed, the empty ones dropped, at
    // most MAX.
    fun cleaned(places: List<CardPlace>): List<CardPlace> =
        places.map { CardPlace(it.name.trim(), it.address.trim()) }
            .filter { it.name.isNotEmpty() || it.address.isNotEmpty() }
            .take(MAX)

    // A query string's escaping, with a space as %20: maps apps read a + as
    // a plus sign.
    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}

package com.hypernova.launcher.data

import com.hypernova.launcher.runLogged
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

// Pinned search results (#119): what a long press on a search result pinned,
// shown under Pinned at the top of the empty search window. One saved list,
// kept as JSON in the usage store (UsageKeys.searchPins): LauncherPrefs has
// no room left for a field (a JVM method takes at most 255 arguments). It is
// the user's choice, not history, so no Clear of usage data takes it. A store
// without the key reads as no pins, which is how every phone starts.
//
// One pin names its result by what stays the same: a contact by its lookup
// key (the row id rides along to find it faster), an app shortcut by its
// app, profile and id, a calculation by its expression, a web address by
// itself, and a typed action (#118) by the text and the row it was.
@Serializable
data class SearchPin(
    // A Kind name. One this build doesn't know is kept, but never shown.
    val kind: String,
    // The contact's lookup key, the shortcut's id, the expression, the
    // address, or the typed text.
    val id: String,
    // The contact's or shortcut's name when it was pinned.
    val label: String = "",
    // A shortcut's app and profile.
    val packageName: String = "",
    val userSerial: Long = 0L,
    // A contact's row id when it was pinned.
    val contactId: Long = 0L,
    // A typed action's row (TypedActions.Kind name).
    val action: String = ""
) {
    enum class Kind { CONTACT, SHORTCUT, CALCULATION, LINK, ACTION }

    val type: Kind? get() = Kind.entries.firstOrNull { it.name == kind }

    // Two pins of the same result are the same pin, whatever their names.
    fun sameAs(other: SearchPin): Boolean =
        kind == other.kind && id == other.id && packageName == other.packageName &&
            userSerial == other.userSerial && action == other.action
}

object SearchPins {
    // A long list stops being a quick row of favourites; pinning past it
    // lets the oldest pin go.
    const val MAX = 20

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }
    private val serializer = ListSerializer(SearchPin.serializer())

    // The stored list: none for a missing or unreadable value, an entry
    // without an id dropped, and a pin twice kept once.
    fun decode(raw: String?): List<SearchPin> {
        if (raw.isNullOrBlank()) return emptyList()
        val read = runLogged("read pinned search results") { json.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
        return clean(read)
    }

    fun encode(pins: List<SearchPin>): String = json.encodeToString(serializer, clean(pins))

    fun contains(pins: List<SearchPin>, pin: SearchPin): Boolean = pins.any { it.sameAs(pin) }

    // Pinned again it comes off; else it goes on at the end, the oldest
    // making room past MAX.
    fun toggled(pins: List<SearchPin>, pin: SearchPin): List<SearchPin> =
        if (contains(pins, pin)) pins.filterNot { it.sameAs(pin) } else (pins + pin).takeLast(MAX)

    fun without(pins: List<SearchPin>, gone: List<SearchPin>): List<SearchPin> =
        pins.filterNot { pin -> gone.any { it.sameAs(pin) } }

    // A backup's pins after this phone's own: these stay first, and one
    // already here isn't added twice. Restoring the same file twice changes
    // nothing more.
    fun merged(held: List<SearchPin>, restored: List<SearchPin>): List<SearchPin> {
        val out = clean(held).toMutableList()
        clean(restored).forEach { pin -> if (out.size < MAX && !contains(out, pin)) out.add(pin) }
        return out
    }

    // A backup's shortcut pins on this phone's own user, as its app keys
    // are moved (UsageBackup.onOwnUser).
    fun onOwnUser(pins: List<SearchPin>, ownSerial: Long): List<SearchPin> =
        if (ownSerial == 0L) pins
        else pins.map { if (it.type == SearchPin.Kind.SHORTCUT && it.userSerial == 0L) it.copy(userSerial = ownSerial) else it }

    private fun clean(pins: List<SearchPin>): List<SearchPin> {
        val out = ArrayList<SearchPin>()
        pins.forEach { pin -> if (pin.id.isNotBlank() && !contains(out, pin)) out.add(pin) }
        return out.takeLast(MAX)
    }
}

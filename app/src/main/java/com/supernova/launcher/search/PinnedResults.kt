package com.supernova.launcher.search

import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.data.SearchPin

// Pinned search results (#119): a result as its pin, and a pin as the row
// it shows. Contacts, app shortcuts, calculations, web addresses and the
// rows for typed text can be pinned; apps and folders already have the
// empty window's own rows, and an event passes.
object PinnedResults {

    fun pinOf(result: SearchResult): SearchPin? = when (result) {
        is SearchResult.Contact -> result.lookupKey.takeIf { it.isNotBlank() }?.let {
            SearchPin(SearchPin.Kind.CONTACT.name, it, label = result.name, contactId = result.contactId)
        }
        is SearchResult.Shortcut -> SearchPin(
            SearchPin.Kind.SHORTCUT.name, result.shortcutId, label = result.label,
            packageName = result.packageName, userSerial = result.userSerial
        )
        is SearchResult.Calculation -> result.expression.trim().takeIf { it.isNotEmpty() }?.let {
            SearchPin(SearchPin.Kind.CALCULATION.name, it)
        }
        is SearchResult.Link -> SearchPin(SearchPin.Kind.LINK.name, result.url)
        is SearchResult.Action -> result.text.trim().takeIf { it.isNotEmpty() }?.let {
            SearchPin(SearchPin.Kind.ACTION.name, it, action = result.kind.name)
        }
        else -> null
    }

    // A pin that needs nothing from the phone, read again: the calculation
    // worked out afresh, the address, the typed text's row. Null for a
    // contact or shortcut (PinnedResolver's), for a kind this build doesn't
    // know, and for text that no longer reads as what was pinned.
    fun offline(pin: SearchPin): SearchResult? = when (pin.type) {
        SearchPin.Kind.CALCULATION -> Calculator.evaluate(pin.id)?.let {
            SearchResult.Calculation(pin.id, it.display, it.value)
        }
        SearchPin.Kind.LINK -> SearchResult.Link(pin.id)
        SearchPin.Kind.ACTION -> TypedActions.parse(pin.id)?.let { match ->
            TypedActions.kinds(match).firstOrNull { it.name == pin.action }
                ?.let { SearchResult.Action(it, match, pin.id) }
        }
        SearchPin.Kind.CONTACT, SearchPin.Kind.SHORTCUT, null -> null
    }
}

// The pinned rows as the phone has them now: each contact found again by
// its lookup key, each shortcut among its app's published ones. Runs off the
// main thread (contacts and shortcuts are each a binder call).
//
// A pin is gone, and dropped quietly, only when the phone says so: the
// contact no longer exists, the shortcut's app is no longer installed, or
// the app no longer publishes it. One it can't ask about now (no contacts
// permission, a paused or locked profile, a hidden app, Supernova not the
// home app) is left out of the rows but kept.
class PinnedResolver(
    private val contacts: ContactSearchProvider,
    // The app's published shortcuts; null when they can't be read.
    private val shortcuts: (packageName: String, userSerial: Long) -> List<ShortcutInfo>?,
    private val shortcutIcon: (ShortcutInfo) -> Drawable?,
    private val searchableApps: () -> List<LaunchableApp>,
    // True only when the phone says the app is uninstalled for that user.
    private val uninstalled: (packageName: String, userSerial: Long) -> Boolean,
    // A profile whose rows search doesn't show now (the private space,
    // a paused work profile).
    private val profileHidden: (Long) -> Boolean
) {
    class Resolved(val rows: List<SearchResult>, val gone: List<SearchPin>)

    fun resolve(pins: List<SearchPin>): Resolved {
        if (pins.isEmpty()) return Resolved(emptyList(), emptyList())
        val rows = ArrayList<SearchResult>()
        val gone = ArrayList<SearchPin>()
        val apps by lazy { searchableApps() }
        val published = HashMap<Pair<String, Long>, List<ShortcutInfo>?>()
        for (pin in pins) {
            when (pin.type) {
                SearchPin.Kind.CONTACT -> {
                    if (!contacts.granted()) continue
                    contacts.byLookup(pin.id, pin.contactId)
                        .onSuccess { found -> if (found == null) gone.add(pin) else rows.add(found) }
                }
                SearchPin.Kind.SHORTCUT -> {
                    if (profileHidden(pin.userSerial)) continue
                    val app = apps.firstOrNull { it.packageName == pin.packageName && it.userSerial == pin.userSerial }
                    if (app == null) {
                        if (uninstalled(pin.packageName, pin.userSerial)) gone.add(pin)
                        continue
                    }
                    val list = published.getOrPut(pin.packageName to pin.userSerial) {
                        shortcuts(pin.packageName, pin.userSerial)
                    } ?: continue
                    val shortcut = list.firstOrNull { it.id == pin.id && it.isEnabled }
                    if (shortcut == null) {
                        gone.add(pin)
                        continue
                    }
                    rows.add(
                        SearchResult.Shortcut(
                            packageName = pin.packageName,
                            shortcutId = pin.id,
                            label = (shortcut.shortLabel ?: shortcut.longLabel ?: pin.label).toString(),
                            userSerial = pin.userSerial,
                            icon = shortcutIcon(shortcut),
                            appName = app.label
                        )
                    )
                }
                else -> PinnedResults.offline(pin)?.let(rows::add)
            }
        }
        return Resolved(rows, gone)
    }
}

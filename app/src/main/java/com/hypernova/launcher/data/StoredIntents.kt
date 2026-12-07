package com.hypernova.launcher.data

import com.hypernova.launcher.feed.FeedCard

// Intents stored on home items as URIs (Intent.toUri with URI_INTENT_SCHEME).
// One that places a call straight away is only kept from an app allowed to
// place calls itself; from anywhere else (a backup file, another launcher's
// layout, an app without the phone permission) it opens the dialler with
// the number instead, one tap from calling.
internal object StoredIntents {

    // Every action field of an intent URI. Android decodes a field's %XX
    // escapes before using it, so "CAL%4C" is the call action too: the value
    // is compared decoded, not as written (B134 review).
    // The closing ';' is looked at, not taken, so a second action field
    // straight after the first (the last one is the one Android keeps) is
    // matched too.
    private val actionField = Regex(";action=([^;]*)(?=;)")
    private const val CALL = "android.intent.action.CALL"
    private const val DIAL_FIELD = ";action=android.intent.action.DIAL"

    fun isDirectCall(uri: String): Boolean =
        actionField.findAll(uri).any { percentDecoded(it.groupValues[1]) == CALL }

    fun dialInsteadOfCall(uri: String): String =
        actionField.replace(uri) { match ->
            if (percentDecoded(match.groupValues[1]) == CALL) DIAL_FIELD else match.value
        }

    // %XX escapes as UTF-8 bytes, as android.net.Uri.decode reads them; a
    // malformed escape is kept as written.
    internal fun percentDecoded(value: String): String {
        if ('%' !in value) return value
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            val hex = if (c == '%' && i + 2 < value.length &&
                value[i + 1].isHexDigit() && value[i + 2].isHexDigit()
            ) {
                value.substring(i + 1, i + 3).toInt(16)
            } else {
                null
            }
            if (hex != null) {
                out.write(hex)
                i += 3
            } else {
                out.write(c.toString().toByteArray(Charsets.UTF_8))
                i++
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    private fun dialOrNull(value: String?): String? = value?.let(::dialInsteadOfCall)

    // A restored or imported layout, with every direct call made a dial:
    // the item's own intent and its swipe-up and swipe-down actions, which
    // can hold an intent too.
    fun withoutDirectCalls(items: List<LauncherItem>): List<LauncherItem> =
        if (items.none(::holdsDirectCall)) {
            items
        } else {
            items.map { item ->
                if (!holdsDirectCall(item)) {
                    item
                } else {
                    item.copy(
                        intentUri = dialOrNull(item.intentUri),
                        swipeAction = dialOrNull(item.swipeAction),
                        swipeActionDown = dialOrNull(item.swipeActionDown)
                    )
                }
            }
        }

    private fun holdsDirectCall(item: LauncherItem): Boolean =
        listOfNotNull(item.intentUri, item.swipeAction, item.swipeActionDown).any(::isDirectCall)

    // The feed's cards from a backup: a card's featured target and its
    // actions can be stored intents as well.
    fun cardsWithoutDirectCalls(cards: List<FeedCard>): List<FeedCard> =
        if (cards.none(::holdsDirectCall)) {
            cards
        } else {
            cards.map { card ->
                if (!holdsDirectCall(card)) {
                    card
                } else {
                    card.copy(
                        featuredTarget = dialOrNull(card.featuredTarget),
                        actions = card.actions.map { it.copy(target = dialInsteadOfCall(it.target)) }
                    )
                }
            }
        }

    private fun holdsDirectCall(card: FeedCard): Boolean =
        (listOfNotNull(card.featuredTarget) + card.actions.map { it.target }).any(::isDirectCall)

    // A backup's settings: the gesture bindings, the Home button's and the
    // Back button's, whose Launch shortcut payload is a stored intent (B134).
    // Each binding is read as the launcher reads it: its field escaping turns
    // a '%' in the payload into "%25", which hid an escaped call action from
    // a match on the stored text. Only a binding that changes is written back.
    fun prefsWithoutDirectCalls(prefs: LauncherPrefs): LauncherPrefs {
        val gestures = prefs.gestureBindings.mapTo(LinkedHashSet()) { entry ->
            val parts = entry.split(':', limit = 2)
            val gesture = parts.takeIf { it.size == 2 }?.let { com.hypernova.launcher.gesture.Gesture.fromName(it[0]) }
            val dialled = gesture?.let { bindingDialled(parts[1]) }
            if (gesture != null && dialled != null) {
                com.hypernova.launcher.gesture.GestureDefaults.encode(gesture, dialled)
            } else {
                entry
            }
        }
        val home = bindingDialled(prefs.homeButtonAction)
            ?.let(com.hypernova.launcher.gesture.GestureDefaults::encodeBinding) ?: prefs.homeButtonAction
        val back = bindingDialled(prefs.backButtonAction)
            ?.let(com.hypernova.launcher.gesture.GestureDefaults::encodeBinding) ?: prefs.backButtonAction
        return if (gestures == prefs.gestureBindings && home == prefs.homeButtonAction &&
            back == prefs.backButtonAction
        ) {
            prefs
        } else {
            prefs.copy(gestureBindings = gestures, homeButtonAction = home, backButtonAction = back)
        }
    }

    // The binding with its payload dialled, or null when it holds no call.
    private fun bindingDialled(stored: String): com.hypernova.launcher.gesture.GestureBinding? {
        val binding = com.hypernova.launcher.gesture.GestureDefaults.decodeBinding(stored)
        val payload = binding.payload ?: return null
        return if (isDirectCall(payload)) binding.copy(payload = dialInsteadOfCall(payload)) else null
    }
}

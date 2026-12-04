package com.supernova.launcher.data

import com.supernova.launcher.feed.FeedCard

// Intents stored on home items as URIs (Intent.toUri with URI_INTENT_SCHEME).
// One that places a call straight away is only kept from an app allowed to
// place calls itself; from anywhere else (a backup file, another launcher's
// layout, an app without the phone permission) it opens the dialler with
// the number instead, one tap from calling.
internal object StoredIntents {

    private val directCall = Regex(";action=android\\.intent\\.action\\.CALL;")

    fun isDirectCall(uri: String): Boolean = directCall.containsMatchIn(uri)

    fun dialInsteadOfCall(uri: String): String =
        directCall.replace(uri, ";action=android.intent.action.DIAL;")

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

    // A backup's settings: the gesture bindings and the Home button's, whose
    // Launch shortcut payload is a stored intent (B134). The marker survives
    // the bindings' own field escaping, which touches only ':' and '%'.
    fun prefsWithoutDirectCalls(prefs: LauncherPrefs): LauncherPrefs =
        if (prefs.gestureBindings.none(::isDirectCall) && !isDirectCall(prefs.homeButtonAction)) {
            prefs
        } else {
            prefs.copy(
                gestureBindings = prefs.gestureBindings.mapTo(LinkedHashSet(), ::dialInsteadOfCall),
                homeButtonAction = dialInsteadOfCall(prefs.homeButtonAction)
            )
        }
}

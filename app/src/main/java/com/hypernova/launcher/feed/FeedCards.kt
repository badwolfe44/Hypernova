package com.hypernova.launcher.feed

import kotlinx.serialization.Serializable

// Model-v5 custom feed cards. Every field is default-supplied or nullable so
// v4 documents (no feedCards at all) and hand-rolled/junk JSON decode without
// migration work, matching the LauncherItem discipline. Keys a card no
// longer has (the retired drawer conditions: conditions, activationEnabled)
// are ignored on decode.
//
// featuredType is one of the FeaturedType names; featuredTarget encodes the
// launch target with the same conventions the gesture payloads use:
//   APP      -> "pkg/cls@userSerial"
//   SHORTCUT -> "pkg|shortcutId@userSerial"
//   WIDGET   -> appWidgetId as a decimal string; widgetProvider carries the
//               flattened provider component for post-restore rebinds.
//   PLACES   -> no target: the card's places list is its content.
//   COUNTDOWNS -> no target: the card's countdowns list is its content.
//   NOTES    -> no target: the card's note is its content.
//   TOGGLES  -> no target: the card's buttons are its content.
//   WEEK     -> no target: the launcher's own launch history is its content.
@Serializable
data class FeedCard(
    val id: String,
    val name: String = "",
    val featuredType: String? = null,
    val featuredTarget: String? = null,
    // Host id of a WIDGET featured card. Nulled on backup import unless still
    // bound here, exactly like LauncherItem.appWidgetId.
    val appWidgetId: Int? = null,
    val widgetProvider: String? = null,
    val actions: List<CardAction> = emptyList(),
    val enabled: Boolean = true,
    // Retired "Pin to top": kept so old stores and backups still decode,
    // read by nothing - the feed's order is the stored one (FeedOrder).
    val pinned: Boolean = false,
    // Height of a featured widget's tile ("Widget height"). Read through
    // widgetHeight, which keeps an old or hand-edited value in range.
    val widgetHeightDp: Int = DEFAULT_WIDGET_HEIGHT_DP,
    // "Card background": off draws the card bare, with no plate and no
    // header row, so a featured widget sits on the page as on the home
    // screen. Its menu is then a long-press away.
    val showFrame: Boolean = true,
    // "Fullscreen": a featured widget grows so the whole card fills the
    // feed page's visible height (CardFill). Elsewhere (search, previews)
    // it keeps widgetHeight. Absent in older stores, so off.
    val fillPage: Boolean = false,
    // "Show in app drawer": while this schedule holds, the card also sits
    // at the top of the app drawer (DrawerCards). Null, as every older
    // store and backup has it: the feed only.
    val drawerSchedule: DrawerSchedule? = null,
    // "Show in the feed at set times": while this schedule holds the card
    // is in the feed, and outside it the feed leaves it out (DrawerCards.
    // inFeedNow). Null, as every older store and backup has it: always.
    val feedSchedule: DrawerSchedule? = null,
    // A places card's saved places (featuredType PLACES), each opening the
    // maps app (CardPlaces). Empty, as every older store and backup has it,
    // and on every other kind of card.
    val places: List<CardPlace> = emptyList(),
    // A countdowns card's dates (featuredType COUNTDOWNS), counted down to
    // on the card (CardCountdowns). Empty, as every older store and backup
    // has it, and on every other kind of card.
    val countdowns: List<CardCountdown> = emptyList(),
    // A notes card's note and checklist (featuredType NOTES), typed in on
    // the card (CardNotes). Null, as every older store and backup has it,
    // and on every other kind of card; a notes card without one is empty.
    val note: CardNote? = null,
    // A quick toggles card's buttons (featuredType TOGGLES), QuickToggle
    // names in the order they show (CardToggles). Null, as every older
    // store and backup has it, and on every other kind of card; a quick
    // toggles card without it shows every button in the usual order.
    val toggles: List<String>? = null
) {
    // The stored widget height, kept to the stepper's range: a backup or an
    // old store may hold anything.
    val widgetHeight: Int get() = widgetHeightDp.coerceIn(WIDGET_HEIGHT_MIN_DP, WIDGET_HEIGHT_MAX_DP)

    companion object {
        // Action chips are a compact row; more than six stops being one.
        const val MAX_ACTIONS = 6

        // The "Widget height" stepper.
        const val DEFAULT_WIDGET_HEIGHT_DP = 160
        const val WIDGET_HEIGHT_MIN_DP = 60
        const val WIDGET_HEIGHT_MAX_DP = 800
        const val WIDGET_HEIGHT_STEP_DP = 10

        // A card made for a widget just picked: the widget on its own, with
        // no plate or title, the way it sits on the home screen. Card
        // background turns it back on.
        fun newWidgetCard(id: String): FeedCard = FeedCard(id = id, showFrame = false)

        // A places card not yet holding any place: the editor fills it.
        fun newPlacesCard(id: String): FeedCard = FeedCard(id = id, featuredType = FeaturedType.PLACES.name)

        // A countdowns card not yet holding any date: the editor fills it.
        fun newCountdownsCard(id: String): FeedCard = FeedCard(id = id, featuredType = FeaturedType.COUNTDOWNS.name)

        // A notes card with nothing written on it yet.
        fun newNotesCard(id: String): FeedCard = FeedCard(id = id, featuredType = FeaturedType.NOTES.name)

        // A quick toggles card with its buttons as they come: all of them.
        fun newTogglesCard(id: String): FeedCard = FeedCard(id = id, featuredType = FeaturedType.TOGGLES.name)

        // A Your week card (#131): nothing to fill, it reads the launch history.
        fun newWeekCard(id: String): FeedCard = FeedCard(id = id, featuredType = FeaturedType.WEEK.name)
    }
}

enum class FeaturedType {
    APP,
    SHORTCUT,
    WIDGET,
    // A list of saved places (FeedCard.places), never an action.
    PLACES,
    // A list of dates counted down to (FeedCard.countdowns), never an action.
    COUNTDOWNS,
    // A plain-text note and a checklist (FeedCard.note), never an action.
    NOTES,
    // Flashlight and shortcuts to the phone's own panels (FeedCard.toggles),
    // never an action.
    TOGGLES,
    // Your week (#131): the launcher's own launch history summed up
    // (YourWeek), never an action.
    WEEK;

    companion object {
        fun fromName(name: String?): FeaturedType? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

// When a card shows in the app drawer, or in the feed: on these days,
// between these times.
// Days are ISO (1 = Monday .. 7 = Sunday); none listed means every day.
// Minutes are since midnight: start equal to end is the whole day, and an end
// before the start runs past midnight, the night belonging to the day it
// began on.
@Serializable
data class DrawerSchedule(
    val days: List<Int> = emptyList(),
    val startMinute: Int = 0,
    val endMinute: Int = 0
)

// One saved place on a places card: a name, and what the user typed for
// where it is, an address or "latitude, longitude". Both are free text; the
// maps app is handed them through a geo: link (CardPlaces.geoUri).
@Serializable
data class CardPlace(
    val name: String = "",
    val address: String = ""
)

// One date on a countdowns card: what it is, the day as an ISO date
// ("2026-12-25"), the time of day if one was set (minutes since midnight;
// null for none), and whether it comes round every year, as a birthday or
// an anniversary does. Typed in by the user: nothing is read from a
// calendar (CardCountdowns).
@Serializable
data class CardCountdown(
    val title: String = "",
    val date: String = "",
    val minute: Int? = null,
    val yearly: Boolean = false
)

// A notes card's content: a plain-text note, and a checklist under it,
// each item its text and whether it is ticked. Typed in by the user and
// kept on the phone (CardNotes).
@Serializable
data class CardNote(
    val text: String = "",
    val items: List<CardCheckItem> = emptyList()
)

@Serializable
data class CardCheckItem(
    val text: String = "",
    val done: Boolean = false
)

// One tappable chip under a card. type/target reuse the FeaturedType names and
// target encodings (APP and SHORTCUT only; a widget is never an action).
@Serializable
data class CardAction(
    val type: String = "",
    val target: String = "",
    val label: String = ""
)

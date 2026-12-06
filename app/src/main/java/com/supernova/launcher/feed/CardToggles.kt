package com.supernova.launcher.feed

import android.provider.Settings

// One button on a quick toggles card. The flashlight turns on and off on
// the card itself (CameraManager.setTorchMode, which needs no permission);
// every other button opens the phone's own panel or settings screen for
// it, where the user flips the switch: the launcher changes nothing there
// itself, so it asks for no permission.
enum class QuickToggle {
    TORCH,
    WIFI,
    INTERNET,
    BLUETOOTH,
    VOLUME,
    NFC,
    DISPLAY;

    companion object {
        fun fromName(name: String?): QuickToggle? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

// A quick toggles card: a row of buttons, which ones and in what order the
// user's pick (FeedCard.toggles). The flashlight shows only on a phone with
// a flash, NFC only on one with NFC. Pure; the card (CardViewBinder), its
// editor and its taps (FeedCardRoutes) go through these.
object CardToggles {

    // Every button, in the order a new card shows them.
    val ALL: List<QuickToggle> = QuickToggle.entries

    fun isToggles(card: FeedCard): Boolean = FeaturedType.fromName(card.featuredType) == FeaturedType.TOGGLES

    // The buttons picked, in their order: every one when the card has no
    // pick stored (a new card, or one saved before there was a pick).
    // Names this version doesn't know, and repeats, are left out.
    fun chosen(card: FeedCard): List<QuickToggle> =
        card.toggles?.mapNotNull(QuickToggle::fromName)?.distinct() ?: ALL

    // Whether this phone has what the button is for: a flash, NFC.
    fun available(toggle: QuickToggle, hasFlash: Boolean, hasNfc: Boolean): Boolean = when (toggle) {
        QuickToggle.TORCH -> hasFlash
        QuickToggle.NFC -> hasNfc
        else -> true
    }

    // The buttons the card shows on this phone.
    fun shown(card: FeedCard, hasFlash: Boolean, hasNfc: Boolean): List<QuickToggle> =
        chosen(card).filter { available(it, hasFlash, hasNfc) }

    // The buttons the editor can still add: those not on the card that this
    // phone has, in the usual order.
    fun addable(picked: List<QuickToggle>, hasFlash: Boolean, hasNfc: Boolean): List<QuickToggle> =
        ALL.filter { it !in picked && available(it, hasFlash, hasNfc) }

    // The editor shows and changes only the buttons this phone has; the
    // others in the pick (NFC on a tablet without it, a pick restored from
    // another phone) stay in it, each put back where it was, so a save
    // here never drops a button that phone would show.
    fun withHidden(
        edited: List<QuickToggle>,
        before: List<QuickToggle>,
        hasFlash: Boolean,
        hasNfc: Boolean
    ): List<QuickToggle> {
        val result = edited.distinct().toMutableList()
        before.forEachIndexed { index, toggle ->
            if (!available(toggle, hasFlash, hasNfc) && toggle !in result) {
                result.add(index.coerceAtMost(result.size), toggle)
            }
        }
        return result
    }

    // What a save stores: the card's own pick as it was when the buttons
    // are those it already had, so an untouched pick of every button (null)
    // stays so, and names a newer version wrote are kept; else the new
    // pick.
    fun storedFor(card: FeedCard, list: List<QuickToggle>): List<String>? =
        if (list == chosen(card)) card.toggles else stored(list)

    // One button moved from one place to another; the list as it was when
    // either place is out of range.
    fun moved(list: List<QuickToggle>, from: Int, to: Int): List<QuickToggle> {
        if (from !in list.indices || to !in list.indices) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }

    // The pick as stored on the card.
    fun stored(list: List<QuickToggle>): List<String> = list.distinct().map { it.name }

    // The card with this pick on it.
    fun withToggles(card: FeedCard, list: List<QuickToggle>): FeedCard = card.copy(toggles = stored(list))

    // What a button opens, the first that starts: the phone's own panel
    // where there is one (Android 10 and later), then its settings screen.
    // Bluetooth, the screen and the flashlight have no panel; the
    // flashlight opens nothing. The panels' actions are written out: they
    // are Settings.Panel's, which an older phone's SDK lacks.
    fun settingsActions(toggle: QuickToggle, sdk: Int): List<String> {
        val panels = sdk >= PANEL_SDK
        return when (toggle) {
            QuickToggle.TORCH -> emptyList()
            QuickToggle.WIFI -> listOfNotNull(PANEL_WIFI.takeIf { panels }, Settings.ACTION_WIFI_SETTINGS)
            QuickToggle.INTERNET -> listOfNotNull(PANEL_INTERNET.takeIf { panels }, Settings.ACTION_WIRELESS_SETTINGS)
            QuickToggle.BLUETOOTH -> listOf(Settings.ACTION_BLUETOOTH_SETTINGS)
            QuickToggle.VOLUME -> listOfNotNull(PANEL_VOLUME.takeIf { panels }, Settings.ACTION_SOUND_SETTINGS)
            QuickToggle.NFC -> listOfNotNull(PANEL_NFC.takeIf { panels }, Settings.ACTION_NFC_SETTINGS)
            QuickToggle.DISPLAY -> listOf(Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    // Whether an action is one of the panels, which are started for a
    // result: a panel shows only for a caller it can name.
    fun isPanel(action: String): Boolean = action.startsWith(PANEL_PREFIX)

    // Android 10 (Q), where Settings.Panel came in.
    private const val PANEL_SDK = 29
    private const val PANEL_PREFIX = "android.settings.panel.action."
    private const val PANEL_WIFI = PANEL_PREFIX + "WIFI"
    private const val PANEL_INTERNET = PANEL_PREFIX + "INTERNET_CONNECTIVITY"
    private const val PANEL_VOLUME = PANEL_PREFIX + "VOLUME"
    private const val PANEL_NFC = PANEL_PREFIX + "NFC"
}

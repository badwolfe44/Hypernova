package com.hypernova.launcher.gesture

// A launcher action placed on the home screen as a tappable icon (a
// launcher-action shortcut). Encoded into LauncherItem.intentUri so launchItem can route
// it back through runAction - which respects live state like the feed toggle
// or the accessibility requirement - instead of firing a raw intent.
//
// Encoding: "hypernova://action/<ACTION>[?p=<payload>]". The payload backs
// JUMP_TO_PAGE (page index) and the launch-app/shortcut targets, matching the
// gesture payload conventions.
object ActionShortcut {

    const val PREFIX = "hypernova://action/"

    fun encode(action: GestureAction, payload: String? = null): String =
        PREFIX + action.name + (payload?.takeIf { it.isNotEmpty() }?.let { "?p=$it" }.orEmpty())

    // Null when the uri is not one of ours, so callers can fall through to the
    // arbitrary-intent path.
    fun decode(intentUri: String?): GestureBinding? {
        if (intentUri == null || !intentUri.startsWith(PREFIX)) return null
        val rest = intentUri.removePrefix(PREFIX)
        val name = rest.substringBefore("?p=")
        val payload = if (rest.contains("?p=")) rest.substringAfter("?p=").ifEmpty { null } else null
        val action = GestureAction.fromName(name)
        if (action.needsPayload && payload == null) return null
        return GestureBinding(action, payload)
    }

    // Actions that make sense as a standalone home icon: no NONE, and nothing
    // that only means something bound to a specific gesture direction. Payload
    // actions (launch app/shortcut, jump to page) are offered as their own
    // pickable targets by the UI, not from this list.
    val choices: List<GestureAction> = listOf(
        GestureAction.OPEN_DRAWER,
        GestureAction.OPEN_SEARCH,
        GestureAction.EXPAND_NOTIFICATIONS,
        GestureAction.QUICK_SETTINGS,
        GestureAction.RECENTS,
        GestureAction.SPLIT_SCREEN,
        GestureAction.LOCK_SCREEN,
        GestureAction.SCREENSHOT,
        GestureAction.POWER_MENU,
        GestureAction.OPEN_SETTINGS,
        GestureAction.DEFAULT_PAGE,
        GestureAction.TOGGLE_DOCK,
        GestureAction.TOGGLE_STATUS_BAR,
        GestureAction.DESKTOP_PREVIEWS,
        GestureAction.OPEN_FEED,
        GestureAction.ASSISTANT,
        GestureAction.VOICE_SEARCH,
        GestureAction.WEB_SEARCH,
        GestureAction.PRIVATE_SPACE,
        GestureAction.SWITCH_HOME_PROFILE,
        GestureAction.GUEST_MODE
    )

    // The home-screen shortcut list and the icon-swipe picker: the same,
    // with Jump to page right after Go to home page. Its page is picked
    // when it is added and rides in the uri's payload, so a placed icon
    // keeps it through a backup.
    val homeChoices: List<GestureAction> = choices.flatMap {
        if (it == GestureAction.DEFAULT_PAGE) listOf(it, GestureAction.JUMP_TO_PAGE) else listOf(it)
    }

    // The page a Jump to page payload lands on with pageCount pages: a page
    // removed since (fewer pages, another home profile) lands on the last
    // one; null for a payload that is no page, or with no pages at all.
    fun pageFor(payload: String?, pageCount: Int): Int? {
        val page = payload?.toIntOrNull() ?: return null
        if (pageCount < 1) return null
        return page.coerceIn(0, pageCount - 1)
    }

    // What a picker lists on this phone: the private space action only
    // where there is a private space to open.
    fun offered(actions: List<GestureAction>, hasPrivateSpace: Boolean): List<GestureAction> =
        if (hasPrivateSpace) actions else actions - GestureAction.PRIVATE_SPACE
}

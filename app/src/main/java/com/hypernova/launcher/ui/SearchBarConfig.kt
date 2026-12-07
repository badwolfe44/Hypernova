package com.hypernova.launcher.ui

import com.hypernova.launcher.runLogged
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Where the desktop search bar sits. PERSISTENT is the bottom bar that stays
// when the dock is off; TOP is pinned under the status bar on every page.
// WIDGET puts another app's search widget (the long-press Replace one) in
// the bar's place, in PERSISTENT's slot; until one is picked, or once it is
// gone, the built-in bar stands in.
enum class SearchBarPlacement {
    NONE, DOCK_ABOVE, DOCK_BELOW, PERSISTENT, TOP, WIDGET;

    companion object {
        fun fromName(name: String): SearchBarPlacement =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NONE
    }
}

// The buttons at a search bar's right end (SearchBarButtons), on the home
// bar in the order its config's chips list names them and in the drawer
// field in drawerActionButtons order. An App drawer chip was removed; a
// config still naming it decodes without it.
enum class SearchBarChip {
    VOICE, ASSISTANT, DATE, PLAY_STORE, SETTINGS;

    companion object {
        fun fromName(name: String): SearchBarChip? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

@Serializable
data class DesktopSearchBarConfig(
    // SearchBarPlacement name; tolerated free-form, unknown decodes as NONE.
    val placement: String = "NONE",
    // Pill corner radius in dp (0..24; 24 on the 48dp bar = full pill).
    val radius: Int = 24,
    // Background opacity 0..1.
    val alpha: Float = 1f,
    // Outline-only rendering: transparent fill, text-colored stroke.
    val wireframe: Boolean = false,
    val shadow: Boolean = false,
    // SearchBarChip names; unknown entries are ignored.
    val chips: List<String> = emptyList(),
    // The left icon used to be a choice; it is always the magnifier now.
    // This and logoMonochrome stay so older configs and backups decode.
    val logo: String = "SEARCH",
    val logoMonochrome: Boolean = true,
    // The "Search" text beside the magnifier. The fresh bar has none.
    val hint: Boolean = true,
    // IconGlass name: the pill as the same glass the icons get - white
    // frost, or dark for Smoked. It takes the place of wireframe and shadow.
    val glass: String = "OFF"
) {
    // These field defaults are what a config that leaves a field out has
    // always meant, so a bar set up before a field existed keeps its look. A
    // fresh install starts on FRESH instead.
    companion object {
        // Half the bar's height: rounder than this is the same pill. A
        // radius saved when the bar was 52dp tall (up to 26) draws as it.
        const val MAX_RADIUS = 24

        // The bar as a fresh install shows it: under the dock, with a
        // shadow, Voice search on the right and no text.
        val FRESH = DesktopSearchBarConfig(
            placement = SearchBarPlacement.DOCK_BELOW.name,
            shadow = true,
            chips = listOf(SearchBarChip.VOICE.name),
            hint = false
        )
    }
}

@Serializable
data class DrawerSearchBarConfig(
    // Whether the drawer's search field is shown at all. Kept alongside
    // placement for compat; HIDDEN placement and enabled=false mean the same.
    val enabled: Boolean = true,
    // Tapping the drawer field opens the global overlay instead of focusing
    // the local filter.
    val globalOnTap: Boolean = false,
    // DrawerBarPlacement name; "" derives from enabled (TOP or HIDDEN).
    val placement: String = "",
    // Box corner radius in dp; null keeps the stock outlined-box radius.
    // 24 on the 48dp field is a full pill, which is the default look.
    val radius: Int? = 24,
    // Solid filled box instead of the stock outline.
    val filled: Boolean = true,
    // Formerly the start icon's choice and tint; the field always shows the
    // magnifier now. Kept so older configs and backups decode.
    val logo: String = "SEARCH",
    val logoMonochrome: Boolean = true,
    // The "Search" text in the empty field, as the home bar's hint.
    val hint: Boolean = true,
    // IconGlass name: the field as the icons' glass, as the home bar's
    // glass. It takes the place of the filled box and the outline.
    val glass: String = "OFF"
) {
    companion object {
        // Half the field's height; a radius saved against the 52dp field
        // draws as the same pill.
        const val MAX_RADIUS = 24
    }
}

// The feed's search bar's own shape: its corner radius (dp) and shadow. Each
// null wears the home bar's, as the feed's bar always has, so a config saved
// before these existed draws the bar as it did.
@Serializable
data class FeedSearchBarConfig(
    val radius: Int? = null,
    val shadow: Boolean? = null
)

// Where the drawer's search field sits (C7).
enum class DrawerBarPlacement {
    TOP, BOTTOM, HIDDEN;

    companion object {
        fun fromConfig(config: DrawerSearchBarConfig): DrawerBarPlacement {
            entries.firstOrNull { it.name.equals(config.placement, ignoreCase = true) }?.let { return it }
            return if (config.enabled) TOP else HIDDEN
        }
    }
}

// The whole search-bar document behind the searchBarConfig pref. "" decodes to
// the defaults: no desktop bar, and a drawer field that is visible, locally
// filtering, and drawn as a filled pill.
@Serializable
data class SearchBarConfig(
    val desktop: DesktopSearchBarConfig = DesktopSearchBarConfig(),
    val drawer: DrawerSearchBarConfig = DrawerSearchBarConfig(),
    // The feed bar's radius and shadow; left out, it keeps the home bar's.
    val feed: FeedSearchBarConfig = FeedSearchBarConfig()
) {

    // The feed's bar as drawn: the home bar's look (opacity, wireframe,
    // glass, hint) with the feed's own buttons, and its own radius and
    // shadow where they are set.
    fun feedBar(chips: List<String>): DesktopSearchBarConfig = desktop.copy(
        chips = chips,
        radius = feed.radius ?: desktop.radius,
        shadow = feed.shadow ?: desktop.shadow
    )

    // The feed's radius as its slider sets it. While the feed follows the
    // home bar, a value equal to the one it already shows (the bar touched
    // and let go, or stepped back to where it was) keeps it following, so
    // a later change to the home bar's radius still reaches the feed.
    fun withFeedRadius(radius: Int): SearchBarConfig =
        if (feed.radius == null && radius == desktop.radius.coerceIn(0, DesktopSearchBarConfig.MAX_RADIUS)) this
        else copy(feed = feed.copy(radius = radius))

    fun encode(): String = if (this == DEFAULT) "" else json.encodeToString(serializer(), this)

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }

        val DEFAULT = SearchBarConfig()

        // The last text decoded, kept, as StyleConfig.decode does (E29).
        @Volatile
        private var last: Pair<String, SearchBarConfig>? = null

        fun decode(raw: String): SearchBarConfig {
            last?.takeIf { it.first == raw }?.let { return it.second }
            val decoded = if (raw.isBlank()) DEFAULT
            else runLogged("read search bar settings") {
                json.decodeFromString(serializer(), raw)
            }.getOrDefault(DEFAULT)
            last = raw to decoded
            return decoded
        }
    }
}

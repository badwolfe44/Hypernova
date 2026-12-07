package com.hypernova.launcher.ui.theme

import com.hypernova.launcher.runLogged
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Surfaces the style engine can recolor. SEARCH_BAR and POPUP are declared
// ahead of their consumers (phases 4 and 6) so backups written then decode
// now and vice versa.
@Serializable
// HOME is the home screen's own background: a color laid over the wallpaper,
// transparent unless one is picked. CARDS is the plate of every card (the
// feed's, the drawer's and search's), which wore POPUP's colours before it
// had its own and still does until it is styled.
enum class SurfaceId { DRAWER, DOCK, FOLDER, POPUP, SEARCH_BAR, DRAWER_SEARCH_BAR, SETTINGS, HOME, CARDS, FEED, FEED_SEARCH_BAR }

// Tonal-palette roles, matching Material's accent1/accent2/neutral1/neutral2
// ramps. SECONDARY is the themed icons' dark plate (ThemedColors); the Style
// picker doesn't offer it. Stored by name, so older styles read as before.
@Serializable
enum class PaletteRole { PRIMARY, SECONDARY, NEUTRAL, NEUTRAL_VARIANT }

// One color slot: a tone from the active palette, a fixed ARGB, or default
// (fall through to the legacy pref, then the theme).
@Serializable
data class ColorSpec(
    val role: PaletteRole? = null,
    val tone: Int? = null,
    // "#AARRGGBB" or "#RRGGBB"
    val fixed: String? = null
) {
    val isDefault: Boolean get() = fixed == null && (role == null || tone == null)
}

@Serializable
data class SurfaceStyle(
    val surface: ColorSpec = ColorSpec(),
    val text: ColorSpec = ColorSpec(),
    val accent: ColorSpec = ColorSpec(),
    // null = keep the surface's legacy/default opacity.
    val alpha: Float? = null,
    // Corner radii in dp, [topLeft, topRight, bottomRight, bottomLeft];
    // null = the surface's built-in shape.
    val cornerRadii: List<Float>? = null,
    // Minimum contrast: the least tone gap (Contrast) the text keeps
    // from the surface, shading itself to hold it; null = off.
    val minContrast: Int? = null,
    // The popup menu's Icons colour (#33): its rows' and action icons'
    // tint. Read for the popup alone (Styles.iconsFor). Missing = default:
    // the icons wear the text colour, as they always did.
    val icons: ColorSpec = ColorSpec()
) {
    fun isEmpty(): Boolean =
        surface.isDefault && text.isDefault && accent.isDefault &&
            alpha == null && cornerRadii == null && minContrast == null && icons.isDefault
}

// The whole per-surface style document, persisted as one JSON pref
// (StoreKeys.styleConfig). An empty config must reproduce the pre-style-engine
// rendering exactly.
@Serializable
data class StyleConfig(
    val surfaces: Map<SurfaceId, SurfaceStyle> = emptyMap(),
    // The colour picker's pinned custom colours (#95, ui/settings/
    // PinnedColors), "#RRGGBB", oldest pin first. Kept in this document, and
    // so in backups with it, as LauncherPrefs has no room left for another
    // field (a JVM method takes at most 255 arguments). Missing = none.
    val pinnedColors: List<String> = emptyList(),
    // Night mode's Auto's place (#98, NightLocation), "latitude,longitude"
    // in degrees; kept here, and so in backups, for the same lack of room.
    // Missing or "" = estimated from the time zone, as Auto always was.
    val nightLocation: String = "",
    // Home screen's Follow the system's animation setting (#114,
    // ui/Animations.followsSystem); kept here, and so in backups, for the
    // same lack of room. Missing = off: the launcher's animations play
    // whatever the system's setting, as they always did.
    val followSystemAnimations: Boolean = false,
    // Home screen's Load all home pages at start (#115, ui/HomePreload);
    // kept here, and so in backups, for the same lack of room. Missing =
    // off: only the default page and the dock are made ready at start.
    val loadAllPages: Boolean = false,
    // Icons' Greyscale icons (#121, ui/GreyIcons): the switch, whether it
    // holds only during set hours, and those hours in minutes since
    // midnight (an end before the start wraps past midnight, as the theme
    // schedule's does). Kept here, and so in backups, for the same lack of
    // room. Missing = off, all day, 21:00 to 07:00: icons in colour, as
    // they always were.
    val greyIcons: Boolean = false,
    val greyIconsTimed: Boolean = false,
    val greyIconsStart: Int = GREY_START,
    val greyIconsEnd: Int = GREY_END,
    // App drawer's Pause length (#123, ui/LaunchPause): how many seconds
    // the pause before an app picked for it counts down. Kept here, and so
    // in backups, for the same lack of room. Missing = 5 seconds; no app
    // pauses until the user picks one, so nothing changes until then.
    val pauseSeconds: Int = PAUSE_SECONDS,
    // Home screen's At a glance header (#128, ui/GlanceHeader): the switch,
    // and how many hours ahead a calendar event may start and still show.
    // Kept here, and so in backups, for the same lack of room. Missing =
    // off, 12 hours: no header, the grid where it always was.
    val glanceHeader: Boolean = false,
    val glanceEventHours: Int = GLANCE_EVENT_HOURS,
    // Home screen's Style (#134, ui/ListHome): List shows the favourite
    // apps as a list of names in place of the grid; whether its rows show
    // small icons; and the favourites, as app keys
    // ("userSerial/package/class") in the list's order. Kept here, and so
    // in backups, for the same lack of room. Missing = Grid, no icons, and
    // no favourites chosen yet (null: the first time List shows, they start
    // as the apps on the home page and the dock). Grid draws as it always
    // did, and List never changes it.
    val listHome: Boolean = false,
    val listHomeIcons: Boolean = false,
    val listHomeApps: List<String>? = null,
    // Icons' Notification lines (#32, ui/PopupNotificationLines): how many
    // of an app's notifications its long-press menu lists. Kept here, and
    // so in backups, for the same lack of room. Missing = 2, as the menu
    // always showed.
    val popupNotificationLines: Int = POPUP_NOTIFICATION_LINES,
    // Folders' Folder open animation (#39, ui/FolderOpenAnimation): how an
    // opened folder arrives and leaves. Kept here, and so in backups, for
    // the same lack of room. Missing (or a name this version does not know)
    // = DEFAULT: the card grows out of its icon, as folders always opened.
    val folderOpenAnimation: com.hypernova.launcher.ui.FolderOpenAnimation =
        com.hypernova.launcher.ui.FolderOpenAnimation.DEFAULT,
    // Icons' Apps' original icons (#41, data/OriginalAppIcons): each app's
    // icon read from its own package, without the plate a phone's skin adds
    // behind it. Kept here, and so in backups, for the same lack of room.
    // Missing = off: the icons the system gives, as they always were.
    val originalIcons: Boolean = false,
    // The settings added after 1.0 (StyleExtras), in one place of their
    // own. Missing = all at their defaults.
    val extras: StyleExtras = StyleExtras()
) {

    fun styleFor(id: SurfaceId): SurfaceStyle = surfaces[id] ?: EMPTY_SURFACE

    // Another surface's style, the pins and every other surface kept.
    fun with(id: SurfaceId, style: SurfaceStyle): StyleConfig =
        if (style.isEmpty()) copy(surfaces = surfaces - id) else copy(surfaces = surfaces + (id to style))

    // Nothing set is written as nothing at all.
    fun encode(): String =
        if (this == EMPTY) {
            ""
        } else {
            json.encodeToString(serializer(), this)
        }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }

        const val GREY_START = 21 * 60
        const val GREY_END = 7 * 60
        const val PAUSE_SECONDS = 5
        const val GLANCE_EVENT_HOURS = 12
        const val POPUP_NOTIFICATION_LINES = 2

        val EMPTY = StyleConfig()
        private val EMPTY_SURFACE = SurfaceStyle()

        // The last text decoded, kept: previews, binds and slider ticks ask
        // for the same settings over and over, and each parsed the JSON (E29).
        @Volatile
        private var last: Pair<String, StyleConfig>? = null

        fun decode(raw: String): StyleConfig {
            last?.takeIf { it.first == raw }?.let { return it.second }
            val decoded = if (raw.isBlank()) EMPTY
            else runLogged("read style settings") { json.decodeFromString(serializer(), raw) }.getOrDefault(EMPTY)
            last = raw to decoded
            return decoded
        }

        // The part of the settings anything is drawn from, for a bind's
        // signature: the picker's pins, the night location, the animation
        // switch and Load all home pages draw nothing, and pinning a colour
        // rebound every home page, which put back a widget's saved colours
        // under its open picker. Greyscale icons (#121) redraws the icons on
        // its own (GreyIcons), at its hours' boundaries too. The pause
        // length (#123) draws nothing either, and nor does the At a glance
        // header (#128) on any page: it stands above them, and the chrome
        // pass, which reads the whole text, shows it and makes room for it.
        // Of the settings added after 1.0 (StyleExtras), only those that
        // draw on a page count (StyleExtras.drawn).
        // List-style home (#134) draws on no page either: its list stands in
        // their place, and the grid under it is left as it was. The popup's
        // notification lines (#32) are read as a menu opens, on no page,
        // and the folder open animation (#39) as a folder opens. Apps'
        // original icons (#41) redraws the icons on its own, as Older app
        // icons does (LauncherViewModel bumps the icon generation).
        fun drawnKey(raw: String): String {
            val config = decode(raw)
            val drawn = config.copy(
                pinnedColors = emptyList(), nightLocation = "", followSystemAnimations = false,
                loadAllPages = false, greyIcons = false, greyIconsTimed = false,
                greyIconsStart = GREY_START, greyIconsEnd = GREY_END, pauseSeconds = PAUSE_SECONDS,
                glanceHeader = false, glanceEventHours = GLANCE_EVENT_HOURS,
                listHome = false, listHomeIcons = false, listHomeApps = null,
                popupNotificationLines = POPUP_NOTIFICATION_LINES,
                folderOpenAnimation = com.hypernova.launcher.ui.FolderOpenAnimation.DEFAULT,
                originalIcons = false,
                extras = config.extras.drawn()
            )
            return if (drawn == config) raw else drawn.encode()
        }
    }
}

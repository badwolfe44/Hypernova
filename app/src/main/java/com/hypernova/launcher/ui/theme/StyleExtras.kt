package com.hypernova.launcher.ui.theme

import kotlinx.serialization.Serializable

// The settings added after 1.0, kept together in the style settings
// (StyleConfig.extras) as LauncherPrefs has no room for more fields. They go
// in backups with the rest of the style settings. Every field is optional:
// settings and backups from before a field read as its default, which
// leaves the launcher as it was.
@Serializable
data class StyleExtras(
    // Settings > Modes > Low-spec mode (ui/LauncherModes): no animations,
    // page effects, wallpaper zoom or wallpaper scrolling, and only the
    // pages the first frame needs made ready, for slow phones. Off = the
    // launcher's own settings, as always.
    val lowSpec: Boolean = false,
    // Settings > Modes > E-ink mode (ui/LauncherModes.eink): for e-paper
    // screens - still, light, black on white, icons in grey. Off = as always.
    val eink: Boolean = false,
    // Settings > Modes > Easy mode (ui/LauncherModes.easy): bigger icons,
    // big bold labels, the layout locked. Off = as always.
    val easy: Boolean = false,
    // App drawer's All tab (ui/AllTab): its own name ("" = All), whether it
    // stands after the group tabs rather than first, and the tab bar's text
    // size in sp (0 = the bar's own). The drawer still opens on All, wherever
    // it stands, unless another default tab is picked.
    val allTabName: String = "",
    val allTabLast: Boolean = false,
    val tabTextSize: Int = 0,
    // Home screen's Press effect (ui/IconPress): what an icon does under
    // the finger. Missing = RIPPLE, as icons always pressed.
    val pressEffect: com.hypernova.launcher.ui.PressEffect = com.hypernova.launcher.ui.PressEffect.RIPPLE,
    // Home screen's Bar icons follow the drawer: while the app drawer
    // covers the screen, the status and navigation bar icons take the
    // drawer's text colour (dark text, dark icons), whatever Status bar
    // icons says. Missing = on.
    val barsFollowDrawer: Boolean = true,
    // App drawer's one-handed options (ui/DrawerController): how far down
    // the list starts, in percent of its height (it still scrolls up to the
    // top), and the fast scroller on the left. Missing = 0, the right: as
    // the drawer always was.
    val drawerReach: Int = 0,
    val scrollerLeft: Boolean = false,
    // Icons' Notification text in labels (ui/NotificationLabels). Missing =
    // off: labels are the apps' names, as always.
    val notificationLabels: Boolean = false,
    // Home screen's Style, Tiles (ui/ListHome, HomeStyle.TILES): the
    // favourites as a Start screen of coloured tiles. Missing = off: the
    // style is Grid or List, as listHome says.
    val tileHome: Boolean = false,
    // Home screen's Style, Mosaic (ui/Mosaic, HomeStyle.MOSAIC): every app
    // in category cards. Missing = off.
    val mosaicHome: Boolean = false
) {
    // The part a home page is drawn from, for StyleConfig.drawnKey: the
    // rest is read as it is needed (a swipe's effect, an animation), so a
    // change to it rebinds no page.
    // Tiles, like List, draws on no page: it stands in their place.
    fun drawn(): StyleExtras = copy(lowSpec = false, barsFollowDrawer = true, tileHome = false, mosaicHome = false)
}

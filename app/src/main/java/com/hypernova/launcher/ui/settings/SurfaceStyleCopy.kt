package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId

// The style sheet's Copy to (#95): one surface's colours and opacity put on
// the surfaces ticked in its checklist, and the Undo that takes those back.
// A colour slot goes over only where both sheets show it (the home
// background has no text or accent, the dock no accent), and the opacity
// only between surfaces that have one. Corners, minimum contrast and the
// popup menu's Icons colour (#33) stay each surface's own. Nothing new is stored: it writes the same style
// settings the sheet does.
object SurfaceStyleCopy {

    // The surfaces whose sheet shows an opacity. The home bar's opacity is
    // on its own page, with its radius.
    val OPACITY_SURFACES = setOf(
        SurfaceId.DRAWER, SurfaceId.DOCK, SurfaceId.FOLDER, SurfaceId.DRAWER_SEARCH_BAR, SurfaceId.HOME,
        SurfaceId.CARDS, SurfaceId.FEED
    )

    // The checklist's order: the Style page's.
    val ORDER = listOf(
        SurfaceId.HOME, SurfaceId.DRAWER, SurfaceId.DOCK, SurfaceId.FOLDER, SurfaceId.POPUP, SurfaceId.CARDS,
        SurfaceId.FEED, SurfaceId.SEARCH_BAR, SurfaceId.DRAWER_SEARCH_BAR, SurfaceId.FEED_SEARCH_BAR,
        SurfaceId.SETTINGS
    )

    // What a sheet for `source` can copy to: every other surface.
    fun targets(source: SurfaceId): List<SurfaceId> = ORDER.filter { it != source }

    private fun hasText(id: SurfaceId) = id != SurfaceId.HOME
    private fun hasAccent(id: SurfaceId) = id != SurfaceId.HOME && id != SurfaceId.DOCK

    // `prefs` with the source's colours and opacity on each target. The Dock's
    // and the drawer's opacity is their page's setting (SurfaceOpacity), so
    // there it is that setting that changes; elsewhere it is the style's own.
    // `shownOpacity` is the opacity the source is drawn at, 0 to 1, as its
    // sheet's slider shows it: a colour picked with the slider left alone
    // stores no opacity yet is drawn solid, and that is what the Dock and
    // the drawer take, not their factory default.
    fun copied(
        prefs: LauncherPrefs,
        source: SurfaceId,
        targets: Collection<SurfaceId>,
        shownOpacity: Float? = null
    ): LauncherPrefs {
        var config = StyleConfig.decode(prefs.styleConfig)
        val from = config.styleFor(source)
        // null: the surface's own default opacity.
        val opacity: Float? = when {
            SurfaceOpacity.handles(source) -> from.alpha ?: opacityPref(prefs, source)
            else -> from.alpha
        }
        // A source left at Default gives the targets their own default.
        val pageOpacity = opacity ?: shownOpacity?.takeUnless { from.surface.isDefault }?.coerceIn(0f, 1f)
        var result = prefs
        for (target in targets) {
            if (target == source) continue
            var style = config.styleFor(target).copy(surface = from.surface)
            if (hasText(source) && hasText(target)) style = style.copy(text = from.text)
            if (hasAccent(source) && hasAccent(target)) style = style.copy(accent = from.accent)
            if (source in OPACITY_SURFACES && target in OPACITY_SURFACES) {
                if (SurfaceOpacity.handles(target)) {
                    result = withOpacityPref(result, target, pageOpacity ?: opacityPref(LauncherPrefs(), target))
                    style = style.copy(alpha = null)
                } else {
                    style = style.copy(alpha = opacity)
                }
            }
            config = config.with(target, style)
        }
        return result.copy(styleConfig = config.encode())
    }

    // The Undo: each target's style, and the Dock's and the drawer's opacity
    // where they were targets, as they were in `before`. Anything else
    // changed since (the sheet's own surface) stays.
    fun undone(current: LauncherPrefs, before: LauncherPrefs, targets: Collection<SurfaceId>): LauncherPrefs {
        val was = StyleConfig.decode(before.styleConfig)
        var config = StyleConfig.decode(current.styleConfig)
        var result = current
        for (target in targets) {
            config = config.with(target, was.styleFor(target))
            if (SurfaceOpacity.handles(target)) result = withOpacityPref(result, target, opacityPref(before, target))
        }
        return result.copy(styleConfig = config.encode())
    }

    private fun opacityPref(prefs: LauncherPrefs, id: SurfaceId): Float =
        if (id == SurfaceId.DRAWER) prefs.drawerBgOpacity else prefs.dockBgOpacity

    private fun withOpacityPref(prefs: LauncherPrefs, id: SurfaceId, value: Float): LauncherPrefs =
        if (id == SurfaceId.DRAWER) prefs.copy(drawerBgOpacity = value) else prefs.copy(dockBgOpacity = value)
}

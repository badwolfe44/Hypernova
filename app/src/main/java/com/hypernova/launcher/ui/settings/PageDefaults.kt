package com.hypernova.launcher.ui.settings

import androidx.annotation.StringRes
import com.hypernova.launcher.R
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.IconGlass
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.data.PrefSpec
import com.hypernova.launcher.ui.DesktopSearchBarConfig
import com.hypernova.launcher.ui.LabelConfig
import com.hypernova.launcher.ui.LabelContext
import com.hypernova.launcher.ui.LabelStyler
import com.hypernova.launcher.ui.SearchBarConfig
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle

// What a settings page's "Reset this page to defaults" row puts back (#89):
// the settings its rows set, and its part of a setting several pages share
// (a search bar's slice of searchBarConfig, a page's label override, a
// surface's radius in styleConfig, the shared custom glass while the page
// shows it). Nothing else is touched: not the layout,
// not other pages' settings, and not the lists the user made (hidden apps,
// drawer groups, badged apps, calendars and albums left out, the custom
// search URL and icon shape), nor the desktop grid and the dock's slots and
// pages, whose change moves what is placed. Smart folders stays too: its
// switch makes and removes drawer groups.
// Nothing new is stored: the Undo is the same copy, taken from the settings
// as they were before the reset.
object PageDefaults {

    // A page's share of the settings: whole settings, and parts of shared
    // ones, each taking the page's slice from `source` into `current`. The
    // parts go first, in order, so each sees the page as it was shown.
    class Page(
        val settings: List<PrefSpec<*>>,
        val parts: List<(current: LauncherPrefs, source: LauncherPrefs) -> LauncherPrefs> = emptyList(),
        // The shared settings the parts rewrite.
        partSettings: List<PrefSpec<*>> = emptyList()
    ) {
        // Every setting a reset or its Undo may write.
        val written: List<PrefSpec<*>> = (settings + partSettings).distinct()
    }

    // The settings a fresh install on this screen starts with: its grid and
    // icon size, and the home screen's search bar under the dock.
    fun fresh(profile: DeviceProfile): LauncherPrefs = profile.applyTo(LauncherPrefs()).copy(
        searchBarConfig = SearchBarConfig(desktop = DesktopSearchBarConfig.FRESH).encode()
    )

    // The page shown under `title`, or null for one with nothing to reset
    // (Backup, About, Permissions).
    fun of(@StringRes title: Int): Page? = pages[title]

    // Every page that has a reset, by its title.
    internal val titles: Set<Int> get() = pages.keys

    // `current` with the page's settings taken from `source`: the defaults
    // for a reset, the settings as they were for its Undo.
    fun applied(current: LauncherPrefs, page: Page, source: LauncherPrefs): LauncherPrefs {
        val parted = page.parts.fold(current) { prefs, part -> part(prefs, source) }
        return LauncherPreferences.copied(parted, source, page.settings)
    }

    // Whether the page already shows its defaults, so a reset would change nothing.
    fun atDefaults(current: LauncherPrefs, page: Page, defaults: LauncherPrefs): Boolean =
        applied(current, page, defaults) == current

    // A shared setting's new text: unchanged, the source's own text when it
    // comes to the same (an Undo gives back exactly what was stored), else
    // encoded afresh.
    private fun <C> text(mine: C, next: C, theirs: C, currentText: String, sourceText: String, encode: (C) -> String) =
        when (next) {
            mine -> currentText
            theirs -> sourceText
            else -> encode(next)
        }

    // One context's label override (Customize labels and its rows).
    private fun labels(context: LabelContext) = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = LabelConfig.decode(current.labelConfig)
        val theirs = LabelConfig.decode(source.labelConfig)
        val next = mine.with(context, theirs.stored(context))
        current.copy(labelConfig = text(mine, next, theirs, current.labelConfig, source.labelConfig) { it.encode() })
    }

    // A page's Even row spacing. While the other page's shows the same in
    // both, all three switches come from the source (an Undo is exact);
    // otherwise the other page keeps what it shows (the old shared switch
    // goes, as when the switch is used).
    private fun evenRows(context: LabelContext) = { current: LauncherPrefs, source: LauncherPrefs ->
        val other = if (context == LabelContext.DRAWER) LabelContext.FOLDER else LabelContext.DRAWER
        if (LabelStyler.evenRows(other, current) == LabelStyler.evenRows(other, source)) {
            current.copy(
                labelEvenRows = source.labelEvenRows,
                drawerEvenRows = source.drawerEvenRows,
                folderEvenRows = source.folderEvenRows
            )
        } else {
            LauncherPreferences.applied(
                current, LabelStyler.evenRowsWrites(context, LabelStyler.evenRows(context, source), current)
            )
        }
    }

    // One field of a surface's style, the rest of it (its colors, the Style
    // tab's) kept.
    private fun style(id: SurfaceId, part: (mine: SurfaceStyle, theirs: SurfaceStyle) -> SurfaceStyle) =
        styles(listOf(id), part)

    // The same over several surfaces at once.
    private fun styles(ids: List<SurfaceId>, part: (mine: SurfaceStyle, theirs: SurfaceStyle) -> SurfaceStyle) =
        { current: LauncherPrefs, source: LauncherPrefs ->
            val mine = StyleConfig.decode(current.styleConfig)
            val theirs = StyleConfig.decode(source.styleConfig)
            val next = ids.fold(mine) { config, id -> config.with(id, part(config.styleFor(id), theirs.styleFor(id))) }
            current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
        }

    // Night mode's Auto's place (#98), the rest of the style settings kept.
    private val nightLocation = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(nightLocation = theirs.nightLocation)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Home screen's Follow the system's animation setting (#114), the rest
    // of the style settings kept.
    private val followSystemAnimations = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(followSystemAnimations = theirs.followSystemAnimations)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Home screen's Load all home pages at start (#115), the rest of the
    // style settings kept.
    private val loadAllPages = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(loadAllPages = theirs.loadAllPages)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Home screen's At a glance header (#128): the switch and its hours,
    // the rest of the style settings kept.
    private val glanceHeader = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(glanceHeader = theirs.glanceHeader, glanceEventHours = theirs.glanceEventHours)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Home screen's Style (#134): Grid or List and List's icons switch, the
    // rest of the style settings kept. The favourites are the user's own
    // list, and stay.
    private val listHome = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(listHome = theirs.listHome, listHomeIcons = theirs.listHomeIcons)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Icons' Greyscale icons (#121): the switch and its hours, the rest of
    // the style settings kept.
    private val greyIcons = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(
            greyIcons = theirs.greyIcons, greyIconsTimed = theirs.greyIconsTimed,
            greyIconsStart = theirs.greyIconsStart, greyIconsEnd = theirs.greyIconsEnd
        )
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Some of the settings added after 1.0 (StyleExtras), the rest of the
    // style settings kept.
    private fun extras(
        part: (mine: com.hypernova.launcher.ui.theme.StyleExtras, theirs: com.hypernova.launcher.ui.theme.StyleExtras) ->
        com.hypernova.launcher.ui.theme.StyleExtras
    ) = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(extras = part(mine.extras, theirs.extras))
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // App drawer's All tab name and place, and the tab text size (AllTab).
    private val allTab = extras { mine, theirs ->
        mine.copy(
            allTabName = theirs.allTabName, allTabLast = theirs.allTabLast, tabTextSize = theirs.tabTextSize,
            drawerReach = theirs.drawerReach, scrollerLeft = theirs.scrollerLeft
        )
    }

    // Modes (ui/LauncherModes): each mode's switch.
    private val modes = extras { mine, theirs -> mine.copy(lowSpec = theirs.lowSpec, eink = theirs.eink, easy = theirs.easy) }
    private val notificationLabels = extras { mine, theirs -> mine.copy(notificationLabels = theirs.notificationLabels) }
    private val pressEffect = extras { mine, theirs ->
        mine.copy(pressEffect = theirs.pressEffect, barsFollowDrawer = theirs.barsFollowDrawer)
    }

    // Icons' Apps' original icons (#41), the rest of the style settings
    // kept.
    private val originalIcons = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(originalIcons = theirs.originalIcons)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // App drawer's Pause length (#123), the rest of the style settings kept.
    // The apps picked for it are the user's own list, and stay.
    private val pauseSeconds = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(pauseSeconds = theirs.pauseSeconds)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Icons' popup Notification lines (#32), the rest of the style
    // settings kept.
    private val popupNotificationLines = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(popupNotificationLines = theirs.popupNotificationLines)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    // Folders' Folder open animation (#39), the rest of the style settings
    // kept.
    private val folderOpenAnimation = { current: LauncherPrefs, source: LauncherPrefs ->
        val mine = StyleConfig.decode(current.styleConfig)
        val theirs = StyleConfig.decode(source.styleConfig)
        val next = mine.copy(folderOpenAnimation = theirs.folderOpenAnimation)
        current.copy(styleConfig = text(mine, next, theirs, current.styleConfig, source.styleConfig) { it.encode() })
    }

    private val opacity = { mine: SurfaceStyle, theirs: SurfaceStyle -> mine.copy(alpha = theirs.alpha) }
    private val radius = { mine: SurfaceStyle, theirs: SurfaceStyle -> mine.copy(cornerRadii = theirs.cornerRadii) }
    private val wholeStyle = { _: SurfaceStyle, theirs: SurfaceStyle -> theirs }

    // What the Style tab's sheet sets: a surface's colors, opacity and
    // minimum contrast. The radius is the Folders and Icons pages' own.
    private val colors = { mine: SurfaceStyle, theirs: SurfaceStyle -> theirs.copy(cornerRadii = mine.cornerRadii) }

    // A search bar's slice of searchBarConfig.
    private fun bar(slice: (mine: SearchBarConfig, theirs: SearchBarConfig) -> SearchBarConfig) =
        { current: LauncherPrefs, source: LauncherPrefs ->
            val mine = SearchBarConfig.decode(current.searchBarConfig)
            val theirs = SearchBarConfig.decode(source.searchBarConfig)
            val next = slice(mine, theirs)
            current.copy(
                searchBarConfig = text(mine, next, theirs, current.searchBarConfig, source.searchBarConfig) { it.encode() }
            )
        }

    // Custom glass's tint, sheen and grain: the icons' and both bars' rows,
    // one set they share. A page takes them only while it shows them (its
    // glass is Custom, before a reset or, for an Undo, as it was), so a page
    // whose glass is something else leaves the others' glass alone.
    private val customGlass = listOf(Pref.iconGlassCustomTint, Pref.iconGlassCustomSheen, Pref.iconGlassCustomGrain)

    private fun customGlassWhile(shows: (LauncherPrefs) -> Boolean) = { current: LauncherPrefs, source: LauncherPrefs ->
        if (shows(current) || shows(source)) LauncherPreferences.copied(current, source, customGlass) else current
    }

    private val desktopGlass = customGlassWhile { IconGlass.fromName(SearchBarPrefs.desktopBar(it).glass) == IconGlass.CUSTOM }
    private val drawerGlass = customGlassWhile { IconGlass.fromName(SearchBarPrefs.drawerBar(it).glass) == IconGlass.CUSTOM }
    private val iconsGlass = customGlassWhile { it.iconGlass == IconGlass.CUSTOM }

    private val pages: Map<Int, Page> = mapOf(
        R.string.settings_section_home to Page(
            listOf(
                Pref.iconScale, Pref.showLabels, Pref.labelSize, Pref.labelFont, Pref.labelShadow,
                Pref.labelSingleLine, Pref.wallpaperScroll, Pref.wallpaperScrollMode, Pref.wallpaperZoom,
                Pref.showScrims, Pref.dockShadow, Pref.autoAddApps, Pref.autoAddPlace, Pref.autoAddPage,
                Pref.autoAddWorkApps, Pref.disableAnimations, Pref.animationSpeed, Pref.scrollEffect,
                Pref.launchAnimation, Pref.hideStatusBar, Pref.darkStatusIcons, Pref.navBarButtons,
                Pref.transparentStatus, Pref.transparentNav, Pref.homeRotation, Pref.homeOrientation,
                Pref.homeUpsideDown, Pref.pageIndicatorStyle, Pref.pageIndicatorColor, Pref.pageIndicatorAutoHide,
                Pref.pageIndicatorTouch, Pref.infiniteScroll, Pref.removeEmptyPages, Pref.desktopPaddingH,
                Pref.desktopPaddingV, Pref.dropTargets, Pref.dropTargetsZoom, Pref.dragWiggle, Pref.dropToNextPage,
                Pref.undoRemove, Pref.desktopLocked, Pref.widgetOverlap, Pref.overlapWhenPlacing,
                Pref.widgetPadding, Pref.widgetCornerRadius, Pref.widgetColorMode, Pref.widgetColorAccent,
                Pref.widgetColorCustom
            ),
            listOf(followSystemAnimations, loadAllPages, glanceHeader, listHome, pressEffect),
            listOf(Pref.styleConfig)
        ),
        R.string.settings_section_dock to Page(
            listOf(
                Pref.dockEnabled, Pref.dockBgStyle, Pref.dockBgOpacity, Pref.dockBgRadius, Pref.dockBgBehindNav,
                Pref.dockBgPadding, Pref.dockMatchDesktop, Pref.dockIconScale, Pref.dockLabels, Pref.dockPaddingH,
                Pref.dockPaddingV, Pref.dockSideLargePortrait, Pref.dockSideLandscape, Pref.dockSideEdge,
                Pref.dockSideSearchPill, Pref.dockInfiniteScroll, Pref.dockRememberPosition, Pref.dockOverlay,
                Pref.dockAutoClose
            ),
            listOf(labels(LabelContext.DOCK), style(SurfaceId.DOCK, opacity)),
            listOf(Pref.labelConfig, Pref.styleConfig)
        ),
        R.string.settings_section_drawer to Page(
            listOf(
                Pref.drawerStyle, Pref.drawerSort, Pref.drawerSortButtons, Pref.drawerTransition, Pref.drawerColumns,
                Pref.drawerRows, Pref.drawerColumnsLandscape, Pref.drawerRowsLandscape, Pref.drawerAutoKeyboard,
                Pref.drawerSwipeIndicator, Pref.drawerSwipeHaptic, Pref.drawerFrequentRow,
                Pref.drawerFrequentShortcuts, Pref.drawerMediaCard, Pref.drawerInfiniteScroll,
                Pref.drawerPageEffect, Pref.drawerMatchDesktop, Pref.drawerIconScale, Pref.drawerPaddingH,
                Pref.drawerPaddingV, Pref.drawerBgOpacity, Pref.drawerLabels, Pref.drawerFastScroller,
                Pref.drawerScrubberColor, Pref.drawerPullToSearch, Pref.drawerTabBar, Pref.drawerTabStyle,
                Pref.drawerTabContent, Pref.drawerTabAlign, Pref.drawerWorkTab, Pref.drawerDefaultTab,
                Pref.drawerHideAllTab, Pref.drawerTopRowsOnDefaultTab, Pref.drawerTabsNoSwipe, Pref.drawerTabsLoop,
                Pref.drawerFoldersFirst, Pref.drawerRememberPosition, Pref.drawerAutoClose
            ),
            listOf(
                labels(LabelContext.DRAWER), evenRows(LabelContext.DRAWER), style(SurfaceId.DRAWER, opacity),
                pauseSeconds, allTab
            ),
            listOf(Pref.labelConfig, Pref.labelEvenRows, Pref.drawerEvenRows, Pref.folderEvenRows, Pref.styleConfig)
        ),
        R.string.settings_section_search to Page(
            listOf(
                Pref.searchWebProvider, Pref.searchContacts, Pref.searchCalendar, Pref.searchCalendarRange,
                Pref.searchShortcuts, Pref.searchFolders, Pref.searchCards, Pref.searchCalculator,
                Pref.searchAddresses, Pref.searchHiddenApps, Pref.searchChips, Pref.searchSectionOrder,
                Pref.searchWindowMode, Pref.searchAppsOneRow, Pref.searchWindowHint, Pref.searchContactCards,
                Pref.searchPrivateKeyboard, Pref.searchHistory
            )
        ),
        R.string.desktop_search_bar to Page(
            emptyList(),
            listOf(desktopGlass, bar { mine, theirs -> mine.copy(desktop = theirs.desktop) }),
            customGlass + Pref.searchBarConfig
        ),
        R.string.drawer_search_bar to Page(
            listOf(Pref.drawerActionButtons),
            listOf(drawerGlass, bar { mine, theirs -> mine.copy(drawer = theirs.drawer) }),
            customGlass + Pref.searchBarConfig
        ),
        R.string.settings_section_feed to Page(
            listOf(
                Pref.feedEnabled, Pref.feedEdgeSwipe, Pref.feedTransition, Pref.feedTheme, Pref.feedShowSearch,
                Pref.feedAutoKeyboard, Pref.feedBarButtons, Pref.feedShowFrequent, Pref.feedShowShortcuts,
                Pref.feedShortcutRows, Pref.feedShowMedia, Pref.feedShowCalendar, Pref.feedCalendarDays,
                Pref.feedCalendarEvents, Pref.feedCalendarHideDeclined, Pref.feedShowContacts,
                Pref.feedContactsCount, Pref.feedShowPhotos, Pref.feedShowScreenshots, Pref.feedShowGames,
                Pref.feedShowFrequentShortcuts
            ),
            listOf(
                bar { mine, theirs -> mine.copy(feed = theirs.feed) },
                style(SurfaceId.FEED_SEARCH_BAR, wholeStyle),
                style(SurfaceId.CARDS, wholeStyle),
                style(SurfaceId.FEED, wholeStyle)
            ),
            listOf(Pref.searchBarConfig, Pref.styleConfig)
        ),
        R.string.settings_section_folders to Page(
            listOf(
                Pref.folderPreviewStyle, Pref.folderPrioritizeFirst, Pref.folderIconShape, Pref.folderIconOutline,
                Pref.folderMatchWindowColor, Pref.folderPlateColor, Pref.folderBadges, Pref.folderColumns,
                Pref.folderRows, Pref.folderMatchDesktop, Pref.folderIconScale, Pref.folderLabels,
                Pref.folderCloseOnLaunch, Pref.folderShowName, Pref.folderShowCount, Pref.folderMode,
                Pref.folderAlignBottom, Pref.folderShadow, Pref.folderScroll
            ),
            listOf(
                labels(LabelContext.FOLDER), evenRows(LabelContext.FOLDER), style(SurfaceId.FOLDER, radius),
                folderOpenAnimation
            ),
            listOf(Pref.labelConfig, Pref.labelEvenRows, Pref.drawerEvenRows, Pref.folderEvenRows, Pref.styleConfig)
        ),
        R.string.settings_section_icons to Page(
            listOf(
                Pref.reshapeLegacy, Pref.iconNormalize, Pref.iconNormalization, Pref.workBadge, Pref.iconShadow,
                Pref.legacyIcons, Pref.iconSwipeIndicator, Pref.themedIcons, Pref.themedIconsAutogen,
                Pref.iconPack, Pref.iconShape, Pref.iconGlass, Pref.labelColor, Pref.badges, Pref.badgeStyle,
                Pref.badgeCounts, Pref.badgeColor, Pref.badgeTextColor, Pref.badgeCornerRadius, Pref.badgeOutline,
                Pref.badgePosition, Pref.badgeOnCorner, Pref.badgeScale, Pref.popupItemsHome,
                Pref.popupItemsDrawer, Pref.popupActionIcons, Pref.popupNotifications, Pref.popupStyle,
                Pref.popupGroupShortcuts, Pref.popupCardBg
            ),
            listOf(
                iconsGlass, style(SurfaceId.POPUP, radius), greyIcons, popupNotificationLines, originalIcons,
                notificationLabels
            ),
            customGlass + Pref.styleConfig
        ),
        R.string.gestures to Page(
            listOf(
                Pref.gestureBindings, Pref.swipeDownHaptic, Pref.homeButtonAction, Pref.homeSearch,
                Pref.homeButtonOnMainPage, Pref.homeReturnToDefaultPage, Pref.backButtonAction, Pref.lockMethod
            )
        ),
        R.string.modes to Page(emptyList(), listOf(modes), listOf(Pref.styleConfig)),
        // Labs' own switch stays: it is what shows this page.
        R.string.labs to Page(
            listOf(Pref.labsShowComponent, Pref.labsBigGrid, Pref.labsExportPng, Pref.labsExportAsShown)
        ),
        // The Style tab: the theme, and every surface's colors and opacity
        // (the Dock's and App drawer's among them). The folder window's and
        // the popup's radius stay: the Folders and Icons pages set them.
        R.string.style_tab to Page(
            listOf(
                Pref.paletteSource, Pref.paletteSeed, Pref.themeMode, Pref.themeScheduleStart,
                Pref.themeScheduleEnd, Pref.pureBlack, Pref.accentColor, Pref.drawerBgColor,
                Pref.folderBgColor, Pref.dockBgOpacity, Pref.drawerBgOpacity
            ),
            listOf(styles(SurfaceId.entries, colors), nightLocation),
            listOf(Pref.styleConfig)
        )
    )
}

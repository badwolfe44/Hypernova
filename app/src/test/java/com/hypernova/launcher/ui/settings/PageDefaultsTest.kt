package com.hypernova.launcher.ui.settings

import com.hypernova.launcher.R
import com.hypernova.launcher.data.DeviceProfile
import com.hypernova.launcher.data.IconGlass
import com.hypernova.launcher.data.LauncherPreferences
import com.hypernova.launcher.data.LauncherPrefs
import com.hypernova.launcher.data.LockMethod
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.ui.DesktopSearchBarConfig
import com.hypernova.launcher.ui.DrawerSearchBarConfig
import com.hypernova.launcher.ui.DrawerStyle
import com.hypernova.launcher.ui.FeedSearchBarConfig
import com.hypernova.launcher.ui.LabelConfig
import com.hypernova.launcher.ui.LabelContext
import com.hypernova.launcher.ui.LabelOverride
import com.hypernova.launcher.ui.LabelStyler
import com.hypernova.launcher.ui.SearchBarConfig
import com.hypernova.launcher.ui.theme.AccentColor
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// A settings page's Reset this page to defaults (#89): only that page's
// options go back, the layout, the user's lists and the other pages stay,
// and the Undo puts the page back exactly as it was.
class PageDefaultsTest {

    private val defaults = PageDefaults.fresh(DeviceProfile.PHONE)
    private val radii = List(4) { 8f }

    // Something changed on every page, in its own settings and in its share
    // of the shared ones, beside a layout and lists of the user's own.
    private val changed = LauncherPreferences.applied(
        defaults.copy(
            gridRows = 7, gridCols = 6, dockCount = 4, dockPages = 2,
            hiddenApps = setOf("com.example/.Hidden"), badgeApps = setOf("com.example"),
            drawerGroups = setOf("a group"), smartFolders = false,
            iconScale = 1.3f, showLabels = false, infiniteScroll = true,
            dockEnabled = false, dockLabels = true, dockBgOpacity = 0.8f,
            drawerStyle = DrawerStyle.PAGED_GRID, drawerColumns = 4,
            searchHistory = false,
            feedEnabled = false,
            folderColumns = 3,
            iconShadow = false, badges = true,
            gestureBindings = setOf("SWIPE_LEFT:OPEN_SEARCH"), lockMethod = LockMethod.DEVICE_ADMIN,
            labsBigGrid = true,
            accentColor = AccentColor.entries.first { it != defaults.accentColor },
            labelEvenRows = true,
            labelConfig = LabelConfig(
                dock = LabelOverride(size = 14),
                drawer = LabelOverride(size = 12),
                folder = LabelOverride(font = "SERIF")
            ).encode(),
            searchBarConfig = SearchBarConfig(
                desktop = DesktopSearchBarConfig.FRESH.copy(radius = 8),
                drawer = DrawerSearchBarConfig(hint = false),
                feed = FeedSearchBarConfig(radius = 4)
            ).encode(),
            styleConfig = StyleConfig(
                extras = com.hypernova.launcher.ui.theme.StyleExtras(
                    lowSpec = true, eink = true, easy = true, allTabName = "Apps", allTabLast = true, tabTextSize = 18,
                    pressEffect = com.hypernova.launcher.ui.PressEffect.SHRINK,
                    barsFollowDrawer = false, drawerReach = 30, scrollerLeft = true,
                    notificationLabels = true
                )
            )
                .with(SurfaceId.DOCK, SurfaceStyle(alpha = 0.5f))
                .with(SurfaceId.FOLDER, SurfaceStyle(cornerRadii = radii))
                .with(SurfaceId.POPUP, SurfaceStyle(cornerRadii = radii))
                .with(SurfaceId.CARDS, SurfaceStyle(alpha = 0.4f))
                .encode()
        ),
        emptyList()
    )

    private fun page(title: Int): PageDefaults.Page = assertNotNull(PageDefaults.of(title))

    private fun reset(title: Int, from: LauncherPrefs = changed) = PageDefaults.applied(from, page(title), defaults)

    @Test
    fun everyOptionsPageHasAReset() {
        val expected = setOf(
            R.string.settings_section_home, R.string.settings_section_dock, R.string.settings_section_drawer,
            R.string.settings_section_search, R.string.desktop_search_bar, R.string.drawer_search_bar,
            R.string.settings_section_feed, R.string.settings_section_folders, R.string.settings_section_icons,
            R.string.gestures, R.string.labs, R.string.style_tab, R.string.modes
        )
        assertEquals(expected, PageDefaults.titles)
        assertNull(PageDefaults.of(R.string.settings_section_backup))
        assertNull(PageDefaults.of(R.string.about))
    }

    @Test
    fun eachPageChangesSomethingAndItsUndoPutsItBackExactly() {
        for (title in PageDefaults.titles) {
            val afterReset = reset(title)
            assertNotEquals(changed, afterReset, "page $title")
            assertEquals(changed, PageDefaults.applied(afterReset, page(title), changed), "page $title")
        }
    }

    // An Undo after another change elsewhere keeps that change.
    @Test
    fun undoKeepsChangesMadeSinceOnOtherPages() {
        val afterReset = reset(R.string.settings_section_dock)
        val later = afterReset.copy(searchHistory = true)
        val undone = PageDefaults.applied(later, page(R.string.settings_section_dock), changed)
        assertEquals(changed.copy(searchHistory = true), undone)
    }

    @Test
    fun noPageTouchesTheLayoutOrTheUsersLists() {
        val kept = listOf(
            Pref.gridRows, Pref.gridCols, Pref.subgrid, Pref.dockCount, Pref.dockPages, Pref.hiddenApps,
            Pref.drawerGroups, Pref.badgeApps, Pref.smartFolders, Pref.smartFoldersDismissed,
            Pref.smartCategoryApps, Pref.frequentShortcutsHidden, Pref.searchCalendarExcluded,
            Pref.feedPhotosAlbums, Pref.searchBarWidgetId, Pref.searchBarWidgetProvider,
            Pref.searchWebCustomUrl, Pref.iconShapeCustom, Pref.labsEnabled
        )
        for (title in PageDefaults.titles) {
            assertTrue(page(title).written.none { it in kept }, "page $title")
            val afterReset = reset(title)
            assertEquals(changed.gridRows, afterReset.gridRows)
            assertEquals(changed.dockCount, afterReset.dockCount)
            assertEquals(changed.hiddenApps, afterReset.hiddenApps)
            assertEquals(changed.drawerGroups, afterReset.drawerGroups)
            assertEquals(changed.badgeApps, afterReset.badgeApps)
            assertEquals(changed.smartFolders, afterReset.smartFolders)
        }
    }

    @Test
    fun theDockPageResetsOnlyTheDock() {
        val afterReset = reset(R.string.settings_section_dock)
        assertEquals(defaults.dockEnabled, afterReset.dockEnabled)
        assertEquals(defaults.dockLabels, afterReset.dockLabels)
        assertEquals(defaults.dockBgOpacity, afterReset.dockBgOpacity)
        val labels = LabelConfig.decode(afterReset.labelConfig)
        assertEquals(LabelOverride(), labels.stored(LabelContext.DOCK))
        assertEquals(LabelOverride(size = 12), labels.stored(LabelContext.DRAWER))
        val style = StyleConfig.decode(afterReset.styleConfig)
        assertNull(style.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(radii, style.styleFor(SurfaceId.FOLDER).cornerRadii)
        // Other pages' settings stay.
        assertEquals(changed.iconScale, afterReset.iconScale)
        assertEquals(changed.drawerStyle, afterReset.drawerStyle)
        assertEquals(changed.searchBarConfig, afterReset.searchBarConfig)
        assertEquals(changed.accentColor, afterReset.accentColor)
    }

    @Test
    fun eachSearchBarPageResetsItsOwnBar() {
        val desktop = SearchBarConfig.decode(reset(R.string.desktop_search_bar).searchBarConfig)
        assertEquals(DesktopSearchBarConfig.FRESH, desktop.desktop)
        assertEquals(DrawerSearchBarConfig(hint = false), desktop.drawer)
        assertEquals(FeedSearchBarConfig(radius = 4), desktop.feed)

        val drawer = SearchBarConfig.decode(reset(R.string.drawer_search_bar).searchBarConfig)
        assertEquals(DrawerSearchBarConfig(), drawer.drawer)
        assertEquals(DesktopSearchBarConfig.FRESH.copy(radius = 8), drawer.desktop)

        val feed = SearchBarConfig.decode(reset(R.string.settings_section_feed).searchBarConfig)
        assertEquals(FeedSearchBarConfig(), feed.feed)
        assertEquals(DesktopSearchBarConfig.FRESH.copy(radius = 8), feed.desktop)
    }

    // The old shared Even row spacing switch was on: the drawer's goes back,
    // and the folders keep theirs.
    @Test
    fun evenRowSpacingGoesBackOnlyOnItsPage() {
        val afterReset = reset(R.string.settings_section_drawer)
        assertFalse(LabelStyler.evenRows(LabelContext.DRAWER, afterReset))
        assertTrue(LabelStyler.evenRows(LabelContext.FOLDER, afterReset))
        assertEquals(
            LabelOverride(font = "SERIF"),
            LabelConfig.decode(afterReset.labelConfig).stored(LabelContext.FOLDER)
        )
    }

    @Test
    fun theFolderAndPopupRadiiGoBackWithTheirPages() {
        val folders = StyleConfig.decode(reset(R.string.settings_section_folders).styleConfig)
        assertNull(folders.styleFor(SurfaceId.FOLDER).cornerRadii)
        assertEquals(radii, folders.styleFor(SurfaceId.POPUP).cornerRadii)
        assertEquals(0.5f, folders.styleFor(SurfaceId.DOCK).alpha)

        val icons = StyleConfig.decode(reset(R.string.settings_section_icons).styleConfig)
        assertNull(icons.styleFor(SurfaceId.POPUP).cornerRadii)
        assertEquals(radii, icons.styleFor(SurfaceId.FOLDER).cornerRadii)
    }

    // The Style tab's sheet sets colors and opacity, never a radius: the
    // folder window's and popup's stay with the Folders and Icons pages.
    @Test
    fun theStyleTabKeepsTheFolderAndPopupRadii() {
        val afterReset = reset(R.string.style_tab)
        val style = StyleConfig.decode(afterReset.styleConfig)
        assertEquals(radii, style.styleFor(SurfaceId.FOLDER).cornerRadii)
        assertEquals(radii, style.styleFor(SurfaceId.POPUP).cornerRadii)
        assertNull(style.styleFor(SurfaceId.DOCK).alpha)
        assertNull(style.styleFor(SurfaceId.CARDS).alpha)
        assertEquals(defaults.accentColor, afterReset.accentColor)

        // A radius changed on the Folders page before the Undo stays.
        val folder = StyleConfig.decode(afterReset.styleConfig)
        val later = afterReset.copy(
            styleConfig = folder.with(
                SurfaceId.FOLDER, folder.styleFor(SurfaceId.FOLDER).copy(cornerRadii = List(4) { 4f })
            ).encode()
        )
        val undone = StyleConfig.decode(PageDefaults.applied(later, page(R.string.style_tab), changed).styleConfig)
        assertEquals(List(4) { 4f }, undone.styleFor(SurfaceId.FOLDER).cornerRadii)
        assertEquals(radii, undone.styleFor(SurfaceId.POPUP).cornerRadii)
        assertEquals(0.5f, undone.styleFor(SurfaceId.DOCK).alpha)
        assertEquals(0.4f, undone.styleFor(SurfaceId.CARDS).alpha)
    }

    // Auto's place (#98) is the Style tab's: its reset goes back to the time
    // zone's estimate, keeping the pinned colours, the Folders page leaves
    // it, and the Undo brings it back.
    @Test
    fun theStyleTabResetsAutosPlaceAndItsUndoBringsItBack() {
        val config = StyleConfig.decode(changed.styleConfig)
        val placed = changed.copy(
            styleConfig = config.copy(nightLocation = "48.8566,2.3522", pinnedColors = listOf("#112233")).encode()
        )
        val afterReset = PageDefaults.applied(placed, page(R.string.style_tab), defaults)
        val style = StyleConfig.decode(afterReset.styleConfig)
        assertEquals("", style.nightLocation)
        assertEquals(listOf("#112233"), style.pinnedColors)
        assertEquals(placed, PageDefaults.applied(afterReset, page(R.string.style_tab), placed))

        val folders = PageDefaults.applied(placed, page(R.string.settings_section_folders), defaults)
        assertEquals("48.8566,2.3522", StyleConfig.decode(folders.styleConfig).nightLocation)
    }

    // Custom glass's tint, sheen and grain are one set the icons and both
    // bars share: a page whose glass is not Custom does not show them, and
    // its reset leaves them alone.
    @Test
    fun customGlassGoesBackOnlyFromAPageShowingIt() {
        val iconsGlass = LauncherPreferences.applied(
            defaults.copy(
                iconGlass = IconGlass.CUSTOM, iconGlassCustomTint = 80,
                searchBarConfig = SearchBarConfig(
                    desktop = DesktopSearchBarConfig.FRESH.copy(radius = 8),
                    drawer = DrawerSearchBarConfig(hint = false)
                ).encode()
            ),
            emptyList()
        )
        assertEquals(80, reset(R.string.desktop_search_bar, iconsGlass).iconGlassCustomTint)
        assertEquals(80, reset(R.string.drawer_search_bar, iconsGlass).iconGlassCustomTint)
        val icons = reset(R.string.settings_section_icons, iconsGlass)
        assertEquals(defaults.iconGlassCustomTint, icons.iconGlassCustomTint)
        assertEquals(iconsGlass, PageDefaults.applied(icons, page(R.string.settings_section_icons), iconsGlass))

        // A bar at its defaults says so: the icons' glass is not its to reset.
        val barsAtDefaults = iconsGlass.copy(searchBarConfig = defaults.searchBarConfig)
        assertTrue(PageDefaults.atDefaults(barsAtDefaults, page(R.string.desktop_search_bar), defaults))
        assertTrue(PageDefaults.atDefaults(barsAtDefaults, page(R.string.drawer_search_bar), defaults))

        // The home bar's glass is Custom: its page takes the set, the Icons
        // page (glass Off) leaves it, and the Undo gives it back.
        val barGlass = LauncherPreferences.applied(
            defaults.copy(
                iconGlassCustomTint = 80,
                searchBarConfig = SearchBarConfig(
                    desktop = DesktopSearchBarConfig.FRESH.copy(glass = IconGlass.CUSTOM.name)
                ).encode()
            ),
            emptyList()
        )
        assertEquals(80, reset(R.string.settings_section_icons, barGlass).iconGlassCustomTint)
        val desktop = reset(R.string.desktop_search_bar, barGlass)
        assertEquals(defaults.iconGlassCustomTint, desktop.iconGlassCustomTint)
        assertEquals(DesktopSearchBarConfig.FRESH, SearchBarConfig.decode(desktop.searchBarConfig).desktop)
        assertEquals(barGlass, PageDefaults.applied(desktop, page(R.string.desktop_search_bar), barGlass))
    }

    @Test
    fun aFreshInstallIsAtEveryPagesDefaults() {
        for (title in PageDefaults.titles) {
            assertTrue(PageDefaults.atDefaults(defaults, page(title), defaults), "page $title")
            assertFalse(PageDefaults.atDefaults(changed, page(title), defaults), "page $title")
            assertTrue(PageDefaults.atDefaults(reset(title), page(title), defaults), "page $title")
        }
    }

    // The defaults are a fresh install's on this screen: its grid and icon
    // size, and the home screen's search bar under the dock.
    @Test
    fun freshIsWhatANewInstallStartsWith() {
        val tablet = PageDefaults.fresh(DeviceProfile.EXPANDED)
        assertEquals(DeviceProfile.EXPANDED.iconScale, tablet.iconScale)
        assertEquals(DeviceProfile.EXPANDED.gridCols, tablet.gridCols)
        assertEquals(
            DesktopSearchBarConfig.FRESH,
            SearchBarConfig.decode(defaults.searchBarConfig).desktop
        )
    }

    // Older saved settings, with none of the page's keys written, read back
    // the same after a reset as before it: nothing new is stored.
    @Test
    fun settingsSavedBeforeReadTheSameAfterAReset() {
        val old = LauncherPreferences.decode(
            androidx.datastore.preferences.core.mutablePreferencesOf(Pref.searchHistory.key to false)
        )
        val afterReset = reset(R.string.settings_section_search, old)
        assertEquals(LauncherPrefs(), afterReset)
    }
}

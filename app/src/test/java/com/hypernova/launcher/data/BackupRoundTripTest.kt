package com.hypernova.launcher.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.hypernova.launcher.search.WebProvider
import com.hypernova.launcher.ui.AnimationSpeed
import com.hypernova.launcher.ui.DrawerSort
import com.hypernova.launcher.ui.DrawerTabBar
import com.hypernova.launcher.ui.FolderMode
import com.hypernova.launcher.ui.FolderScroll
import com.hypernova.launcher.ui.LabelFont
import com.hypernova.launcher.ui.LaunchAnimation
import com.hypernova.launcher.ui.PopupMenuStyle
import com.hypernova.launcher.ui.ScrollEffect
import com.hypernova.launcher.ui.NavBarButtons
import com.hypernova.launcher.ui.StatusBarIcons
import com.hypernova.launcher.ui.theme.PaletteSourceMode
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.reflect.full.primaryConstructor

// Guards the bug class where a preference exists but silently falls out of
// backup/restore: the payload must round-trip every field, and writeAll must
// persist one key per LauncherPrefs property.
class BackupRoundTripTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // Every field deliberately non-default so a dropped field can't hide
    // behind a default value.
    private fun nonDefaultPrefs() = LauncherPrefs(
        gridRows = 7,
        gridCols = 6,
        dockCount = 4,
        iconScale = 1.25f,
        showLabels = false,
        wallpaperScroll = false,
        wallpaperScrollMode = "REVERSE",
        iconPack = "com.example.iconpack",
        scrollEffect = ScrollEffect.CUBE,
        iconShape = IconShape.HEXAGON,
        iconShapeCustom = """{"radii":[10,20,30,40],"cuts":["ROUND","CUT","SQUIRCLE","ROUND"]}""",
        subgrid = true,
        badges = true,
        badgeCounts = true,
        badgeStyle = "DYNAMIC",
        badgeApps = setOf("0/com.a/com.a.Main"),
        iconShadow = true,
        legacyIcons = true,
        iconGlass = IconGlass.SMOKED,
        iconSwipeIndicator = false,
        themedIcons = true,
        themedIconsAutogen = false,
        lockMethod = LockMethod.DEVICE_ADMIN,
        hiddenApps = setOf("0/com.a/com.a.Main"),
        gestureBindings = setOf("SWIPE_UP:OPEN_SETTINGS", "DOUBLE_TAP:LOCK_SCREEN"),
        drawerGroups = setOf("Games|0/com.a/com.a.Main"),
        drawerRows = 4,
        drawerColumnsLandscape = 7,
        drawerRowsLandscape = 0,
        drawerAutoKeyboard = true,
        drawerTabBar = DrawerTabBar.BOTTOM,
        drawerFrequentRow = true,
        drawerSort = DrawerSort.RECENTLY_USED,
        drawerSortButtons = true,
        drawerRememberPosition = true,
        drawerAutoClose = false,
        drawerFoldersFirst = false,
        smartFolders = true,
        smartFoldersDismissed = setOf("Games"),
        smartCategoryApps = setOf("0/com.a/com.a.Main|GAMES"),
        folderMode = FolderMode.IMMERSIVE,
        folderAlignBottom = true,
        folderScroll = FolderScroll.HORIZONTAL,
        folderIconShape = "CIRCLE",
        folderIconOutline = true,
        folderMatchWindowColor = true,
        folderBadges = true,
        paletteSource = PaletteSourceMode.WALLPAPER,
        paletteSeed = "#336699",
        styleConfig = """{"surfaces":{"DRAWER":{"alpha":0.8}}}""",
        widgetCornerRadius = 8,
        pageIndicatorColor = "#FF1E88E5",
        pageIndicatorTouch = true,
        showScrims = true,
        dockShadow = com.hypernova.launcher.ui.DockShadow.OFF,
        wallpaperZoom = false,
        autoAddApps = false,
        autoAddPlace = AutoAddPlace.FOLDER,
        autoAddPage = 2,
        autoAddWorkApps = true,
        labelFont = LabelFont.SERIF,
        labelConfig = """{"dock":{"size":10},"folder":{"shadow":true}}""",
        labelSingleLine = false,
        labelEvenRows = true,
        dockInfiniteScroll = true,
        dockMatchDesktop = true,
        dockOverlay = true,
        dockAutoClose = true,
        dockRememberPosition = true,
        dockPaddingH = 8,
        dockPaddingV = 4,
        drawerPaddingH = 16,
        drawerPaddingV = 10,
        searchWebProvider = WebProvider.DUCKDUCKGO,
        searchContacts = true,
        searchShortcuts = false,
        searchFolders = false,
        searchWindowMode = SearchWindowMode.WINDOW,
        searchAppsOneRow = true,
        searchContactCards = true,
        searchCards = false,
        searchCalculator = false,
        searchAddresses = false,
        searchSectionOrder = "WEB,APPS",
        searchHiddenApps = true,
        searchHistory = false,
        searchPrivateKeyboard = true,
        searchWindowHint = false,
        homeSearch = true,
        homeButtonAction = "EXPAND_NOTIFICATIONS",
        backButtonAction = "OPEN_SEARCH",
        searchBarConfig = """{"desktop":{"placement":"DOCK_ABOVE","chips":["VOICE","DATE"]}}""",
        popupNotifications = false,
        popupCardBg = true,
        popupGroupShortcuts = true,
        popupStyle = PopupMenuStyle.PILLS,
        popupItemsHome = "PLAY_STORE,CLOSE_APP",
        popupItemsDrawer = "NONE",
        dockSideLandscape = true,
        dockSideEdge = com.hypernova.launcher.ui.SideDockEdge.LEFT,
        dockSideLargePortrait = true,
        dockSideSearchPill = true,
        dropTargets = true,
        dropTargetsZoom = true,
        dragWiggle = false,
        dropToNextPage = true,
        workBadge = false,
        searchCalendar = true,
        searchCalendarRange = com.hypernova.launcher.search.CalendarSearchRange.THREE_MONTHS,
        searchCalendarExcluded = setOf("com.google|me@example.com|Holidays"),
        feedShowPhotos = true,
        feedPhotosAlbums = setOf("Camera", "WhatsApp Images"),
        feedShowScreenshots = true,
        feedShowGames = true,
        feedShowFrequentShortcuts = true,
        widgetColorMode = com.hypernova.launcher.data.WidgetColorMode.ACCENT,
        widgetColorAccent = com.hypernova.launcher.ui.theme.AccentColor.TEAL,
        widgetColorCustom = "#FF8D6E63",
        folderRows = 3,
        drawerFrequentShortcuts = true,
        frequentShortcutsHidden = setOf("com.a|compose@0"),
        drawerMediaCard = true,
        feedAutoKeyboard = true,
        feedTheme = com.hypernova.launcher.ui.FeedTheme.DARK,
        feedTransition = com.hypernova.launcher.ui.FeedTransition.PAGE,
        undoRemove = false,
        disableAnimations = true,
        animationSpeed = AnimationSpeed.FAST,
        launchAnimation = LaunchAnimation.SLIDE_UP,
        hideStatusBar = true,
        darkStatusIcons = StatusBarIcons.LIGHT,
        navBarButtons = NavBarButtons.DARK,
        transparentNav = false,
        homeRotation = true,
        homeOrientation = "LANDSCAPE",
        homeUpsideDown = true,
        themeScheduleStart = 1200,
        themeScheduleEnd = 360,
        pureBlack = true,
        overlapWhenPlacing = true,
        reshapeLegacy = "ON",
        drawerPullToSearch = true,
        drawerSwipeIndicator = true,
        drawerSwipeHaptic = false,
        drawerScrubberColor = "#FF00FF00",
        drawerActionButtons = "DATE,SETTINGS",
        feedBarButtons = "VOICE",
        drawerIsolateTabs = true,
        folderPrioritizeFirst = true,
        folderIconScale = 1.3f,
        folderMatchDesktop = true,
        folderShowName = false,
        drawerMatchDesktop = true,
        dockBgBehindNav = true,
        feedEnabled = true,
        feedEdgeSwipe = false,
        feedShowSearch = false,
        feedShowFrequent = false,
        feedShowShortcuts = true,
        feedShowMedia = false,
        feedShowCalendar = true,
        feedShowContacts = true,
        feedContactsCount = 12,
        feedCalendarDays = 14,
        feedCalendarEvents = 9,
        feedCalendarHideDeclined = true,
        feedShortcutRows = 3,
        labsEnabled = true,
        labsShowComponent = true,
        labsExportPng = true,
        labsBigGrid = true,
        labsExportAsShown = true
    )

    // A pinned app shortcut with its own Edit: hidden label and a picked
    // icon ride along with its own picture.
    private val editedShortcut = LauncherItem(
        id = "pinned",
        itemType = ItemType.SHORTCUT,
        container = ContainerType.FOLDER,
        folderId = "folder",
        label = "Call Mum",
        packageName = "com.d",
        className = "com.d.Main",
        shortcutId = "contact-7",
        iconBase64 = "BBBB",
        shortcutEdit = AppOverride(
            hideLabel = true, iconShape = "CIRCLE", iconPackPackage = "com.pack", iconDrawableName = "phone",
            iconVariant = "THEMED"
        )
    )

    private fun sampleModel() = LauncherModel(
        version = CURRENT_MODEL_VERSION,
        items = listOf(
            LauncherItem(
                id = "app",
                itemType = ItemType.APP,
                page = 1,
                cellX = 2,
                cellY = 3,
                label = "App",
                packageName = "com.a",
                className = "com.a.Main",
                userSerial = 10L,
                swipeAction = "com.b/com.b.Main",
                swipeLabel = "B",
                swipeActionDown = "com.c/com.c.Main",
                swipeLabelDown = "C"
            ),
            LauncherItem(
                id = "folder",
                itemType = ItemType.FOLDER,
                page = 1,
                cellX = 0,
                cellY = 0,
                label = "Games",
                swipeToOpen = true, newAppsFolder = true, keepSorted = true,
                coverId = "a", showCover = true
            ),
            LauncherItem(
                id = "widget",
                itemType = ItemType.WIDGET,
                spanX = 2,
                spanY = 2,
                appWidgetId = 42,
                widgetProvider = "com.w/com.w.Provider",
                widgetPadding = 12,
                widgetColors = "#FF607D8B"
            ),
            // A launcher-action item and an activity item exercise the new
            // intentUri/iconBase64 fields through the backup round-trip.
            LauncherItem(
                id = "action",
                itemType = ItemType.SHORTCUT,
                page = 0,
                cellX = 0,
                cellY = 0,
                label = "Open drawer",
                intentUri = "hypernova://action/OPEN_DRAWER"
            ),
            LauncherItem(
                id = "activity",
                itemType = ItemType.SHORTCUT,
                page = 0,
                cellX = 1,
                cellY = 0,
                label = "Some activity",
                intentUri = "intent:#Intent;component=com.x/.Act;end",
                iconBase64 = "AAAA"
            )
        ) + editedShortcut,
        pageCount = 3,
        defaultPage = 1,
        // A drawer entry's edit, its search keywords (#116) included.
        appOverrides = mapOf(
            "10/com.a/com.a.Main" to AppOverride(customLabel = "My bank", searchKeywords = "money, cash")
        )
    )

    @Test
    fun backupPayloadRoundTripsEveryField() {
        val payload = BackupPayload(
            exportedAtEpochMs = 1_722_000_000_000,
            model = sampleModel(),
            prefs = nonDefaultPrefs()
        )
        val decoded = json.decodeFromString<BackupPayload>(json.encodeToString(BackupPayload.serializer(), payload))
        assertEquals(payload, decoded)
    }

    // A backup written before this session's fields existed must still decode:
    // omitted prefs fall back to their defaults and omitted item fields to null,
    // so an older export imports without loss or crash.
    @Test
    fun backupOmittingNewFieldsDecodesToDefaults() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[
               {"id":"a","itemType":"APP","label":"A","packageName":"p","className":"c"}
             ],"pageCount":1,"defaultPage":0},
             "prefs":{"gridRows":5,"gridCols":4}}
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayload>(raw)
        // New item fields default to null.
        val item = decoded.model.items.single()
        assertEquals(null, item.intentUri)
        assertEquals(null, item.iconBase64)
        // New prefs fall back to their declared defaults.
        assertEquals(false, decoded.prefs.themedIcons)
        assertEquals(false, decoded.prefs.folderBadges)
        assertEquals(LockMethod.ACCESSIBILITY, decoded.prefs.lockMethod)
        assertEquals(com.hypernova.launcher.ui.AnimationSpeed.RELAXED, decoded.prefs.animationSpeed)
        assertEquals(0, decoded.prefs.dockPaddingH)
        assertEquals(0, decoded.prefs.drawerPaddingH)
        assertEquals(0, decoded.prefs.drawerPaddingV)
        assertEquals(true, decoded.prefs.searchAddresses)
        assertEquals("", decoded.prefs.searchSectionOrder)
        assertEquals(com.hypernova.launcher.ui.DockShadow.FOLLOW, decoded.prefs.dockShadow)
        assertEquals(false, decoded.prefs.pureBlack)
        assertEquals("NONE", decoded.prefs.backButtonAction)
        assertEquals(DrawerGridOrientation.FOLLOW, decoded.prefs.drawerColumnsLandscape)
        assertEquals(DrawerGridOrientation.FOLLOW, decoded.prefs.drawerRowsLandscape)
        assertEquals(com.hypernova.launcher.ui.FeedTransition.OVERLAY, decoded.prefs.feedTransition)
        assertEquals(emptySet<String>(), decoded.prefs.frequentShortcutsHidden)
        assertEquals(com.hypernova.launcher.search.CalendarSearchRange.MONTH, decoded.prefs.searchCalendarRange)
        assertEquals(emptySet<String>(), decoded.prefs.searchCalendarExcluded)
        assertEquals(emptySet<String>(), decoded.prefs.feedPhotosAlbums)
        assertEquals(emptySet<String>(), decoded.prefs.smartCategoryApps)
        assertEquals(com.hypernova.launcher.ui.SideDockEdge.NAV_BAR, decoded.prefs.dockSideEdge)
        assertEquals(false, decoded.prefs.dockSideLargePortrait)
        assertEquals(false, decoded.prefs.dockSideSearchPill)
        assertEquals(false, decoded.prefs.homeUpsideDown)
        assertEquals(false, decoded.prefs.pageIndicatorTouch)
        assertEquals(false, decoded.prefs.legacyIcons)
        assertEquals(false, decoded.prefs.dropToNextPage)
        assertEquals(false, decoded.prefs.labsExportAsShown)
        assertEquals(8, decoded.prefs.feedContactsCount)
    }

    // The calendar card's options came later (#87): a store without their
    // keys looks a week ahead, lists five and keeps declined invitations, as
    // the card always did; out-of-range numbers are held to their ranges,
    // and what was set comes back from a write.
    @Test
    fun feedCalendarOptionsMissingKeepTheCardAsItWas() {
        val store = mutablePreferencesOf(Pref.feedShowCalendar.key to true)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(true, prefs.feedShowCalendar)
        assertEquals(7, prefs.feedCalendarDays)
        assertEquals(5, prefs.feedCalendarEvents)
        assertEquals(false, prefs.feedCalendarHideDeclined)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(
            target, prefs.copy(feedCalendarDays = 21, feedCalendarEvents = 2, feedCalendarHideDeclined = true)
        )
        val back = LauncherPreferences.decode(target)
        assertEquals(21, back.feedCalendarDays)
        assertEquals(2, back.feedCalendarEvents)
        assertEquals(true, back.feedCalendarHideDeclined)

        val tooMany = mutablePreferencesOf(Pref.feedCalendarDays.key to 400, Pref.feedCalendarEvents.key to 99)
        assertEquals(Pref.FEED_CALENDAR_DAYS_MAX, LauncherPreferences.decode(tooMany).feedCalendarDays)
        assertEquals(Pref.FEED_CALENDAR_EVENTS_MAX, LauncherPreferences.decode(tooMany).feedCalendarEvents)
        val none = mutablePreferencesOf(Pref.feedCalendarDays.key to 0, Pref.feedCalendarEvents.key to -3)
        assertEquals(1, LauncherPreferences.decode(none).feedCalendarDays)
        assertEquals(1, LauncherPreferences.decode(none).feedCalendarEvents)
    }

    // Starred contacts shown came later (#85): a store without its key shows
    // eight, as the card always did; a count outside 1..16 is held to it,
    // and what was set comes back from a write.
    @Test
    fun feedContactsCountMissingShowsEight() {
        val store = mutablePreferencesOf(Pref.feedShowContacts.key to true)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(true, prefs.feedShowContacts)
        assertEquals(8, prefs.feedContactsCount)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(feedContactsCount = 3))
        assertEquals(3, LauncherPreferences.decode(target).feedContactsCount)

        val tooMany = mutablePreferencesOf(Pref.feedContactsCount.key to 40)
        assertEquals(Pref.FEED_CONTACTS_MAX, LauncherPreferences.decode(tooMany).feedContactsCount)
        val none = mutablePreferencesOf(Pref.feedContactsCount.key to 0)
        assertEquals(1, LauncherPreferences.decode(none).feedContactsCount)
    }

    // Export icons as shown came later (#80): a store without its key
    // exports the apps' own icons, as Export icons always did, and the
    // switch comes back from a write.
    @Test
    fun exportAsShownMissingExportsTheOwnIcons() {
        val store = mutablePreferencesOf(Pref.labsBigGrid.key to true)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(true, prefs.labsBigGrid)
        assertEquals(false, prefs.labsExportAsShown)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(labsExportAsShown = true))
        assertEquals(true, LauncherPreferences.decode(target).labsExportAsShown)
    }

    // Where new apps go and the work-apps switch came later: a store or
    // backup without them adds new installs of the launcher's own user to the
    // first free spot, as it always did, no folder being the New apps one;
    // and what was set comes back from a write.
    @Test
    fun autoAddPlaceMissingKeepsTheFirstFreeSpot() {
        val store = mutablePreferencesOf(Pref.autoAddApps.key to true)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(true, prefs.autoAddApps)
        assertEquals(AutoAddPlace.FIRST_FREE, prefs.autoAddPlace)
        assertEquals(0, prefs.autoAddPage)
        assertEquals(false, prefs.autoAddWorkApps)

        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[
               {"id":"f","itemType":"FOLDER","label":"Games"}
             ],"pageCount":1,"defaultPage":0},
             "prefs":{"autoAddApps":false}}
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayload>(raw)
        assertEquals(false, decoded.model.items.single().newAppsFolder)
        // Keep sorted A to Z came later still: such a folder keeps its order.
        assertEquals(false, decoded.model.items.single().keepSorted)
        assertEquals(false, decoded.prefs.autoAddApps)
        assertEquals(AutoAddPlace.FIRST_FREE, decoded.prefs.autoAddPlace)
        assertEquals(0, decoded.prefs.autoAddPage)
        assertEquals(false, decoded.prefs.autoAddWorkApps)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(
            target,
            prefs.copy(autoAddPlace = AutoAddPlace.PAGE, autoAddPage = 3, autoAddWorkApps = true)
        )
        val back = LauncherPreferences.decode(target)
        assertEquals(AutoAddPlace.PAGE, back.autoAddPlace)
        assertEquals(3, back.autoAddPage)
        assertEquals(true, back.autoAddWorkApps)
    }

    // Tap or drag the page indicator came later (#78): a store without its
    // key leaves the indicator taking no touches, as it always did, and the
    // switch comes back from a write.
    @Test
    fun pageIndicatorTouchMissingTakesNoTouches() {
        val store = mutablePreferencesOf(Pref.pageIndicatorAutoHide.key to false)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(false, prefs.pageIndicatorAutoHide)
        assertEquals(false, prefs.pageIndicatorTouch)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(pageIndicatorTouch = true))
        assertEquals(true, LauncherPreferences.decode(target).pageIndicatorTouch)
    }

    // Older app icons came later: a store without its key keeps the
    // adaptive icons it always drew, and the switch comes back from a write.
    @Test
    fun legacyIconsMissingKeepsAdaptiveIcons() {
        val store = mutablePreferencesOf(Pref.iconShadow.key to false)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(false, prefs.iconShadow)
        assertEquals(false, prefs.legacyIcons)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(legacyIcons = true))
        assertEquals(true, LauncherPreferences.decode(target).legacyIcons)
    }

    // Widget colours' custom colour and a widget's own colours came later: a
    // backup without them wears what it did, each widget following the
    // setting and the setting at its mode with no custom colour.
    @Test
    fun widgetColoursMissingFollowTheSetting() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[
               {"id":"w","itemType":"WIDGET","appWidgetId":7,"widgetProvider":"p/c","spanX":2,"spanY":2}
             ],"pageCount":1,"defaultPage":0},
             "prefs":{"widgetColorMode":"ACCENT","widgetColorAccent":"RED"}}
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayload>(raw)
        assertEquals(null, decoded.model.items.single().widgetColors)
        assertEquals("", decoded.prefs.widgetColorCustom)
        assertEquals(WidgetColorMode.ACCENT, decoded.prefs.widgetColorMode)
        assertEquals(com.hypernova.launcher.ui.theme.AccentColor.RED, decoded.prefs.widgetColorAccent)
    }

    // Latest photos' albums came later: a store without the key shows every
    // album but Screenshots, as it always did, and chosen albums come back
    // from a write.
    @Test
    fun feedPhotosAlbumsMissingShowsEveryAlbum() {
        val store = mutablePreferencesOf(Pref.feedShowPhotos.key to true)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(true, prefs.feedShowPhotos)
        assertEquals(emptySet<String>(), prefs.feedPhotosAlbums)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(feedPhotosAlbums = setOf("Camera", "Download")))
        assertEquals(setOf("Camera", "Download"), LauncherPreferences.decode(target).feedPhotosAlbums)
    }

    // Calendar search's range and calendars came later: a store without
    // their keys looks a month ahead in every calendar, as it always did,
    // and what was set comes back from a write.
    @Test
    fun calendarSearchOptionsMissingKeepTheMonthAndEveryCalendar() {
        val store = mutablePreferencesOf(Pref.searchCalendar.key to true)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(true, prefs.searchCalendar)
        assertEquals(com.hypernova.launcher.search.CalendarSearchRange.MONTH, prefs.searchCalendarRange)
        assertEquals(emptySet<String>(), prefs.searchCalendarExcluded)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(
            target,
            prefs.copy(
                searchCalendarRange = com.hypernova.launcher.search.CalendarSearchRange.YEAR,
                searchCalendarExcluded = setOf("com.google|me@example.com|Holidays")
            )
        )
        val read = LauncherPreferences.decode(target)
        assertEquals(com.hypernova.launcher.search.CalendarSearchRange.YEAR, read.searchCalendarRange)
        assertEquals(setOf("com.google|me@example.com|Holidays"), read.searchCalendarExcluded)
    }

    // Don't suggest came later: a store without its key suggests every
    // shortcut, and the shortcuts told it come back from a write.
    @Test
    fun frequentShortcutsHiddenMissingHidesNothing() {
        val store = mutablePreferencesOf(Pref.drawerFrequentShortcuts.key to true)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(true, prefs.drawerFrequentShortcuts)
        assertEquals(emptySet<String>(), prefs.frequentShortcutsHidden)

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(frequentShortcutsHidden = setOf("com.a|compose@0")))
        assertEquals(setOf("com.a|compose@0"), LauncherPreferences.decode(target).frequentShortcutsHidden)
    }

    // The drawer's landscape grid came later: a store or backup without it
    // follows the portrait grid, and Auto (0) survives a round trip as Auto.
    @Test
    fun drawerLandscapeGridMissingFollowsPortrait() {
        val store = mutablePreferencesOf(Pref.drawerColumns.key to 5, Pref.drawerRows.key to 6)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(DrawerGridOrientation.FOLLOW, prefs.drawerColumnsLandscape)
        assertEquals(DrawerGridOrientation.FOLLOW, prefs.drawerRowsLandscape)
        assertEquals(5, DrawerGridOrientation.columns(prefs, landscape = true))
        assertEquals(6, DrawerGridOrientation.rows(prefs, landscape = true))

        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(drawerColumnsLandscape = 0, drawerRowsLandscape = 3))
        val back = LauncherPreferences.decode(target)
        assertEquals(0, back.drawerColumnsLandscape)
        assertEquals(3, back.drawerRowsLandscape)
    }

    // The top row's own order was retired (#164): a backup or store that
    // still holds it reads as if it weren't there, and the sort button
    // keeps the choice stored with it.
    @Test
    fun theRetiredTopRowOrderIsIgnored() {
        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"drawerTopRowSort":"INSTALL_DATE","drawerSortButtons":true}}
        """.trimIndent()
        assertEquals(true, json.decodeFromString<BackupPayload>(raw).prefs.drawerSortButtons)

        val store = mutablePreferencesOf(
            androidx.datastore.preferences.core.stringPreferencesKey("drawer_top_row_sort") to "ALPHA",
            Pref.drawerSortButtons.key to true
        )
        assertEquals(true, LauncherPreferences.decode(store).drawerSortButtons)
        assertEquals(false, LauncherPreferences.decode(mutablePreferencesOf()).drawerSortButtons)
    }

    @Test
    fun writeAllPersistsOneKeyPerPrefsField() {
        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, nonDefaultPrefs())

        val fieldCount = LauncherPrefs::class.primaryConstructor!!.parameters.size
        assertEquals(
            "writeAll must persist exactly one key per LauncherPrefs field; " +
                "a new pref was probably added without a writeAll line",
            fieldCount,
            target.asMap().size
        )
    }

    // A grid set with Labs' Big grid size options on has to come back from
    // a backup or preset as it was: clamped to the normal limits, its items
    // would sit off the grid.
    @Test
    fun writeAllKeepsBigGridSizes() {
        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(
            target,
            nonDefaultPrefs().copy(
                gridRows = GridLimits.DESKTOP_BIG,
                gridCols = 16,
                dockCount = GridLimits.DOCK_BIG,
                drawerColumns = GridLimits.DRAWER_COLUMNS_BIG,
                drawerRows = GridLimits.DRAWER_ROWS_BIG,
                folderColumns = GridLimits.FOLDER_COLUMNS_BIG
            )
        )
        assertEquals(GridLimits.DESKTOP_BIG, target[Pref.gridRows.key])
        assertEquals(16, target[Pref.gridCols.key])
        assertEquals(GridLimits.DOCK_BIG, target[Pref.dockCount.key])
        assertEquals(GridLimits.DRAWER_COLUMNS_BIG, target[Pref.drawerColumns.key])
        assertEquals(GridLimits.DRAWER_ROWS_BIG, target[Pref.drawerRows.key])
        assertEquals(GridLimits.FOLDER_COLUMNS_BIG, target[Pref.folderColumns.key])
    }

    @Test
    fun writeAllPersistsTheValuesItWasGiven() {
        val target = mutablePreferencesOf()
        val prefs = nonDefaultPrefs()
        LauncherPreferences.writeAll(target, prefs)

        assertEquals(7, target[Pref.gridRows.key])
        assertEquals(6, target[Pref.gridCols.key])
        assertEquals(4, target[Pref.dockCount.key])
        assertEquals(1.25f, target[Pref.iconScale.key])
        assertEquals(false, target[Pref.showLabels.key])
        assertEquals(false, target[Pref.wallpaperScroll.key])
        assertEquals("com.example.iconpack", target[Pref.iconPack.key])
        assertEquals("CUBE", target[Pref.scrollEffect.key])
        assertEquals("HEXAGON", target[Pref.iconShape.key])
        assertEquals(true, target[Pref.subgrid.key])
        assertEquals(true, target[Pref.badges.key])
        assertEquals(true, target[Pref.badgeCounts.key])
        assertEquals(prefs.hiddenApps, target[Pref.hiddenApps.key])
        assertEquals(prefs.gestureBindings, target[Pref.gestureBindings.key])
        assertEquals(prefs.drawerGroups, target[Pref.drawerGroups.key])
    }

    @Test
    fun aWidgetKeepsItsIdOnlyWhileItIsStillBoundToItsProvider() {
        val model = LauncherModel(
            items = listOf(
                LauncherItem(id = "live", itemType = ItemType.WIDGET, appWidgetId = 7, widgetProvider = "a/.B"),
                LauncherItem(id = "stale", itemType = ItemType.WIDGET, appWidgetId = 8, widgetProvider = "a/.C")
            ),
            feedCards = listOf(
                com.hypernova.launcher.feed.FeedCard(id = "card", appWidgetId = 9, widgetProvider = "a/.D")
            )
        )
        val cleared = RestoredWidgets.withStaleCleared(model) { id, provider -> id == 7 && provider == "a/.B" }
        assertEquals(7, cleared.items[0].appWidgetId)
        assertEquals(null, cleared.items[1].appWidgetId)
        assertEquals("a/.C", cleared.items[1].widgetProvider)
        assertEquals(null, cleared.feedCards[0].appWidgetId)
        assertEquals("a/.D", cleared.feedCards[0].widgetProvider)
        assertEquals(2, RestoredWidgets.needingRebind(cleared))
    }

    @Test
    fun widgetsFollowTheIdsAndroidsOwnRestoreReBound() {
        val model = LauncherModel(
            items = listOf(
                LauncherItem(id = "moved", itemType = ItemType.WIDGET, appWidgetId = 7, widgetProvider = "a/.B"),
                LauncherItem(id = "notInMap", itemType = ItemType.WIDGET, appWidgetId = 8, widgetProvider = "a/.C"),
                LauncherItem(id = "otherProvider", itemType = ItemType.WIDGET, appWidgetId = 9, widgetProvider = "a/.D")
            ),
            feedCards = listOf(
                com.hypernova.launcher.feed.FeedCard(id = "card", appWidgetId = 10, widgetProvider = "a/.E")
            )
        )
        val map = mapOf(7 to 70, 9 to 90, 10 to 100)
        // 90 came back bound to something else: that item keeps its dead id
        // and its placeholder rather than showing a stranger's widget.
        val remapped = RestoredWidgets.withRemappedIds(model, map) { id, provider ->
            (id == 70 && provider == "a/.B") || (id == 100 && provider == "a/.E")
        }
        assertEquals(70, remapped.items[0].appWidgetId)
        assertEquals(8, remapped.items[1].appWidgetId)
        assertEquals(9, remapped.items[2].appWidgetId)
        assertEquals(100, remapped.feedCards[0].appWidgetId)
        assertEquals(model, RestoredWidgets.withRemappedIds(model, emptyMap()) { _, _ -> true })
    }

    // The custom label font (#122) is a font choice and a file name in the
    // labelConfig document; a store or backup without them draws Default,
    // and with them they come back as written. The font file isn't in it.
    @Test
    fun customLabelFontMissingStaysDefault() {
        val store = mutablePreferencesOf(Pref.labelSize.key to 12)
        val prefs = LauncherPreferences.decode(store)
        assertEquals(LabelFont.DEFAULT, prefs.labelFont)
        assertEquals(null, com.hypernova.launcher.ui.LabelConfig.decode(prefs.labelConfig).customFont)

        val config = com.hypernova.launcher.ui.LabelConfig().withCustomFont("label_font_5").encode()
        val target = mutablePreferencesOf()
        LauncherPreferences.writeAll(target, prefs.copy(labelFont = LabelFont.CUSTOM, labelConfig = config))
        val back = LauncherPreferences.decode(target)
        assertEquals(LabelFont.CUSTOM, back.labelFont)
        assertEquals("label_font_5", com.hypernova.launcher.ui.LabelConfig.decode(back.labelConfig).customFont)

        val raw = """
            {"version":1,"exportedAtEpochMs":1,
             "model":{"version":5,"items":[],"pageCount":1,"defaultPage":0},
             "prefs":{"labelFont":"CUSTOM","labelConfig":${json.encodeToString(String.serializer(), config)}}}
        """.trimIndent()
        val decoded = json.decodeFromString<BackupPayload>(raw).prefs
        assertEquals(LabelFont.CUSTOM, decoded.labelFont)
        assertEquals("label_font_5", com.hypernova.launcher.ui.LabelConfig.decode(decoded.labelConfig).customFont)
        // A name this version doesn't know (a later font) reads as Default.
        val later = json.decodeFromString<BackupPayload>(raw.replace("\"CUSTOM\"", "\"LATER_FONT\"")).prefs
        assertEquals(LabelFont.DEFAULT, later.labelFont)
    }
}

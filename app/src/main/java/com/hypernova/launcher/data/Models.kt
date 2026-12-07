package com.hypernova.launcher.data

import com.hypernova.launcher.search.WebProvider
import com.hypernova.launcher.ui.AnimationSpeed
import com.hypernova.launcher.ui.BadgePosition
import com.hypernova.launcher.ui.DockBgStyle
import com.hypernova.launcher.ui.DockShadow
import com.hypernova.launcher.ui.DrawerSort
import com.hypernova.launcher.ui.DrawerStyle
import com.hypernova.launcher.ui.DrawerTabAlign
import com.hypernova.launcher.ui.DrawerTabBar
import com.hypernova.launcher.ui.DrawerTabContent
import com.hypernova.launcher.ui.DrawerTabStyle
import com.hypernova.launcher.ui.DrawerTransition
import com.hypernova.launcher.ui.FolderMode
import com.hypernova.launcher.ui.FolderPreviewStyle
import com.hypernova.launcher.ui.FolderScroll
import com.hypernova.launcher.ui.IndicatorStyle
import com.hypernova.launcher.ui.FeedTheme
import com.hypernova.launcher.ui.FeedTransition
import com.hypernova.launcher.ui.LabelFont
import com.hypernova.launcher.ui.LaunchAnimation
import com.hypernova.launcher.ui.PopupMenuStyle
import com.hypernova.launcher.ui.ScrollEffect
import com.hypernova.launcher.ui.NavBarButtons
import com.hypernova.launcher.ui.StatusBarIcons
import com.hypernova.launcher.ui.theme.AccentColor
import com.hypernova.launcher.ui.theme.PaletteSourceMode
import com.hypernova.launcher.ui.theme.ThemeMode
import kotlinx.serialization.Serializable

@Serializable
enum class ItemType {
    APP,
    FOLDER,
    WIDGET,
    SHORTCUT
}

@Serializable
enum class ContainerType {
    WORKSPACE,
    DOCK,
    FOLDER
}

@Serializable
data class LauncherItem(
    val id: String,
    val itemType: ItemType,
    val container: ContainerType = ContainerType.WORKSPACE,
    val page: Int = 0,
    val cellX: Int = 0,
    val cellY: Int = 0,
    val workspaceX: Float? = null,
    val workspaceY: Float? = null,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val rank: Int = 0,
    val label: String = "",
    val packageName: String? = null,
    val className: String? = null,
    val folderId: String? = null,
    val appWidgetId: Int? = null,
    val widgetProvider: String? = null,
    val shortcutId: String? = null,
    // UserManager serial; 0 = primary user, so legacy persisted items resolve correctly
    val userSerial: Long = 0L,
    // Swipe-up action bound to this icon, as "pkg/cls" of the app to launch
    val swipeAction: String? = null,
    val swipeLabel: String? = null,
    // Swipe-down twin of swipeAction/swipeLabel; same encoding.
    val swipeActionDown: String? = null,
    val swipeLabelDown: String? = null,
    // Folders only, "Swipe to open folder": a tap launches the first
    // app in the folder and a swipe up opens it. A swipe-up action the folder
    // holds is kept, unused, until this goes off again.
    val swipeToOpen: Boolean = false,
    // Widgets only, per-widget padding: this widget's inset in dp
    // inside its cells. Null follows the Widget padding setting.
    val widgetPadding: Int? = null,
    // Widgets only, the widget's own colours (WidgetColors): null follows the
    // Widget colours setting, else "own", "launcher" or a colour as #AARRGGBB.
    val widgetColors: String? = null,
    // Widgets only: cellX/cellY/spanX/spanY count half cells, for a widget
    // placed or sized with subgrid positioning on. WorkspaceGeometry.itemRect
    // reads it; nothing else should use those four fields raw.
    val halfCells: Boolean = false,
    // Custom icon override for folders: a drawable inside an icon pack.
    val customIconPack: String? = null,
    val customIconName: String? = null,
    // Set on SHORTCUT items that are not app shortcuts: a launcher action
    // ("hypernova://action/..." - see gesture/ActionShortcut) or an explicit
    // intent to fire (Intent.toUri(URI_INTENT_SCHEME), e.g. an activity or a
    // legacy created shortcut). Default-supplied so older items and backups
    // decode unchanged; launchItem routes on it before the app-shortcut path.
    val intentUri: String? = null,
    // Inline base64 PNG icon (GalleryIconCodec) for items with no app to draw
    // an icon from - activities and legacy shortcuts snapshot theirs here so
    // backups stay self-contained. Launcher actions use a built-in vector.
    val iconBase64: String? = null,
    // Folders only, Edit's Reshape switched off: the custom icon (a pack
    // drawable or a photo) is drawn as it is, not fitted to the icon shape.
    val iconRaw: Boolean = false,
    // Shortcuts that aren't launcher actions: what the item's own Edit
    // changed - hidden label, a custom icon (pack drawable, app icon or
    // photo), shape and style. Its label stays in `label`; the shortcut's
    // own picture stays in iconBase64 and comes back when the custom icon
    // is reset.
    val shortcutEdit: AppOverride? = null,
    // APP items only: this copy's own edit from its Edit on the home screen,
    // the dock or a folder. Its name and hidden label are the copy's own; an
    // icon, shape or style set here is too, and with none set the copy draws
    // the drawer's (appOverrides) - see AppItemEdits.
    val appEdit: AppOverride? = null,
    // Folders only: the New apps folder, which "Add new apps to Home screen"
    // fills when set to put new installs in a folder (AutoAdd). False on
    // every folder saved before it.
    val newAppsFolder: Boolean = false,
    // Folders only, Edit's Keep sorted A to Z: the folder's apps are sorted
    // by name again after every change (FolderSort.keptSorted), and an order
    // set by hand turns it off. False on every folder saved before it, whose
    // order stays as it was set.
    val keepSorted: Boolean = false,
    // APP and app SHORTCUT items only: a placeholder (#103), its app not
    // installed here yet - a backup, or a restore to a new phone, brought
    // the item ahead of the app. It stays in its place, greyed, and comes
    // alive when the app is installed (Placeholders). False on every item
    // saved before it.
    val placeholder: Boolean = false,
    // Folders only, folder covers (#127), both read only while Swipe to open
    // folder is on (FolderCover). coverId: the member a tap opens, picked in
    // Edit; null, or a member no longer in the folder, is its first app, as
    // before. showCover: the folder wears that app's icon and name in place
    // of its preview. Null and false on every folder saved before them.
    val coverId: String? = null,
    val showCover: Boolean = false,
    // Widgets only, widget stacks (#130): the other widgets sharing this
    // spot, in the stack's order, and the place among them of the one
    // showing - this item's own appWidgetId, widgetProvider, label,
    // userSerial and widgetColors (WidgetStacks). Empty and 0 on every
    // widget saved before them: a single widget.
    val stackWidgets: List<StackedWidget> = emptyList(),
    val stackIndex: Int = 0,
    // Folders only, Edit's Hide label: the icon shows no label. The name
    // stays, for the open folder, search and screen readers. Apps and
    // shortcuts keep theirs in appEdit and shortcutEdit. False on every
    // folder saved before it.
    val hideLabel: Boolean = false
) {
    // The label as drawn under the icon. A folder's hidden one is blank, not
    // gone, so it keeps its line and the icon stays level with its row.
    val shownLabel: String get() = if (hideLabel) "" else label
}

// A widget of a stack (#130) that isn't the one showing: bound and kept by
// its own host id, with what a placed widget keeps of its own. A backup
// carries the provider, for a new id to be bound to after a restore.
@Serializable
data class StackedWidget(
    val appWidgetId: Int? = null,
    val widgetProvider: String? = null,
    val label: String = "",
    val userSerial: Long = 0L,
    val widgetColors: String? = null
)

// Per-app customization, keyed "userSerial/pkg/cls" in LauncherModel: the
// drawer entry's. A placed copy of the app draws its icon too unless it has
// an icon of its own (LauncherItem.appEdit); names and hidden labels are each
// copy's own.
@Serializable
data class AppOverride(
    val customLabel: String? = null,
    val hideLabel: Boolean = false,
    // IconShape name; null = follow the global shape.
    val iconShape: String? = null,
    // A drawable inside an installed icon pack; both or neither.
    val iconPackPackage: String? = null,
    val iconDrawableName: String? = null,
    // A user-picked gallery image, center-cropped and stored as base64 PNG so
    // backups carry it. Mutually exclusive with the pack icon fields.
    val iconBase64: String? = null,
    // Per-app icon variant when no explicit icon is set: THEMED (system
    // monochrome) or ORIGINAL (the app's own icon, unshaped); null = default.
    val iconVariant: String? = null,
    // Drawer entries only (#116): extra words that find the app in search
    // and the drawer's search, comma-separated as typed (AppKeywords); null
    // = none, as on every override saved before it.
    val searchKeywords: String? = null,
    // Drawer entries only (#123): opening the app from the launcher first
    // shows a short pause (ui/LaunchPause), wherever its icon is. False =
    // opens at once, as on every override saved before it.
    val pauseBeforeOpening: Boolean = false,
    // Drawer entries only (#129): the widget an icon's Show widget swipe pops
    // up (ui/WidgetPopup). popupWidgetProvider is the provider as a flattened
    // ComponentName, what a backup carries; popupWidgetId is its host id on
    // this install, null when none is bound (after a restore, say), and then
    // a new one is bound to the provider on the next swipe. Null on every
    // override saved before them: nothing picked.
    val popupWidgetProvider: String? = null,
    val popupWidgetId: Int? = null
) {
    fun isEmpty(): Boolean =
        customLabel == null && !hideLabel && iconShape == null &&
            iconPackPackage == null && iconDrawableName == null && iconBase64 == null &&
            iconVariant == null && searchKeywords == null && !pauseBeforeOpening &&
            popupWidgetProvider == null && popupWidgetId == null

    // The same edit with no pop-up widget picked.
    fun withoutPopupWidget(): AppOverride = copy(popupWidgetProvider = null, popupWidgetId = null)
}

const val CURRENT_MODEL_VERSION = 6

@Serializable
data class LauncherModel(
    // Default stays 1: legacy persisted JSON omits the field entirely, so an
    // absent version must decode as v1 for migrations to run.
    val version: Int = 1,
    val items: List<LauncherItem> = emptyList(),
    val pageCount: Int = 1,
    val defaultPage: Int = 0,
    val appOverrides: Map<String, AppOverride> = emptyMap(),
    // v5: custom feed-page cards (see feed/FeedCards.kt).
    val feedCards: List<com.hypernova.launcher.feed.FeedCard> = emptyList(),
    // The feed's card order, built-in cards included (feed/FeedOrder.kt);
    // empty = the order it always had. Default-supplied, so no migration.
    val feedOrder: List<String> = emptyList()
)

@Serializable
data class LauncherPrefs(
    // Phone grid, 5 columns by 6 rows (see DeviceProfile).
    val gridRows: Int = 6,
    val gridCols: Int = 5,
    val dockCount: Int = 5,
    val iconScale: Float = 1f,
    val showLabels: Boolean = true,
    val wallpaperScroll: Boolean = true,
    // WallpaperScrollMode name adding REVERSE; "" derives from the legacy
    // wallpaperScroll flag (true = ON) so old configs and backups keep their
    // meaning without a migration.
    val wallpaperScrollMode: String = "",
    val iconPack: String = "",
    val scrollEffect: ScrollEffect = ScrollEffect.NONE,
    val iconShape: IconShape = IconShape.SYSTEM,
    // JSON CustomShapeSpec backing IconShape.CUSTOM; "" = default 25% ROUND.
    val iconShapeCustom: String = "",
    val subgrid: Boolean = false,
    val badges: Boolean = false,
    val badgeCounts: Boolean = false,
    // "" = legacy-derive from badgeCounts; else DOTS/NUMERIC/DYNAMIC.
    val badgeStyle: String = "",
    // Empty = badges on every app; else only these "userSerial/pkg/cls" keys.
    val badgeApps: Set<String> = emptySet(),
    val hiddenApps: Set<String> = emptySet(),
    val gestureBindings: Set<String> = emptySet(),
    // Drawer tabs as "Name|key1,key2,..." entries; the All tab is implicit.
    val drawerGroups: Set<String> = emptySet(),
    // Line by default.
    val pageIndicatorStyle: IndicatorStyle = IndicatorStyle.LINE,
    // The indicator only shows while the page moves; off keeps it up.
    val pageIndicatorAutoHide: Boolean = true,
    // Indicator color; "" draws it in the labels' color, as the swipe
    // arrow is.
    val pageIndicatorColor: String = "",
    // The indicator takes touches: a tap on a dot goes to its page, a drag
    // along it scrubs through them, a long-press opens the page overview.
    // Off, it takes none and the home screen under it gets them all.
    val pageIndicatorTouch: Boolean = false,
    val infiniteScroll: Boolean = false,
    // A page left with nothing on it goes once a drag ends or the pager
    // leaves it; the home page and the page in view always stay.
    val removeEmptyPages: Boolean = true,
    // Workspace page padding in dp per axis. None across: the
    // columns span the whole width, 216px apiece on a 1080px phone.
    val desktopPaddingH: Int = 0,
    val desktopPaddingV: Int = 12,
    val desktopLocked: Boolean = false,
    val dockEnabled: Boolean = true,
    // Dock rank space is page * dockCount + slot; extra pages swipe in place.
    val dockPages: Int = 1,
    val dockBgStyle: DockBgStyle = DockBgStyle.NONE,
    val dockBgOpacity: Float = 0.3f,
    // The dock background's corner radius, in dp.
    val dockBgRadius: Int = 14,
    // Dock background runs flush to the window's bottom edge (no side or
    // bottom margins, square bottom corners), meeting the transparent nav
    // bar the way a draw-behind-navigation option reads. The window
    // itself is not edge-to-edge, so this is visual, not literal.
    val dockBgBehindNav: Boolean = false,
    // The dock background's "Padding": on, the background slab is inset from
    // the screen edges; off, it spans the full width and sits flush on the
    // navigation bar (square bottom corners), without reaching under it -
    // that is what dockBgBehindNav adds on top. Off by default.
    val dockBgPadding: Boolean = false,
    // Off by default: dock icons go unlabelled.
    val dockLabels: Boolean = false,
    val dockIconScale: Float = 1f,
    val widgetOverlap: Boolean = false,
    // Placement drops may land on occupied cells (grid bounds still apply);
    // auto-placement (new apps, pins) keeps looking for free cells.
    val overlapWhenPlacing: Boolean = false,
    // Inset in dp applied inside each widget's cell-derived frame.
    val widgetPadding: Int = 0,
    val drawerStyle: DrawerStyle = DrawerStyle.VERTICAL_GRID,
    // 0 = derive from screen width (the pre-setting behavior).
    val drawerColumns: Int = 0,
    // Rows for the paged drawer style; 0 = derive from the sheet height.
    val drawerRows: Int = 0,
    // The two above for landscape (DrawerGridOrientation): -1 follows the
    // portrait value (the default, as before), 0 = Auto, else the count.
    val drawerColumnsLandscape: Int = DrawerGridOrientation.FOLLOW,
    val drawerRowsLandscape: Int = DrawerGridOrientation.FOLLOW,
    // Opening the drawer focuses search and shows the IME; the keyboard goes
    // back down with the sheet on close.
    val drawerAutoKeyboard: Boolean = true,
    // Paged drawer style only, the Horizontal Scroll group:
    // wrap past the last page, and the effect used between pages.
    val drawerInfiniteScroll: Boolean = false,
    val drawerPageEffect: ScrollEffect = ScrollEffect.NONE,
    // How the drawer arrives: SLIDE_UP/ZOOM/FADE (DrawerTransition names).
    val drawerTransition: DrawerTransition = DrawerTransition.SLIDE_UP,
    // Where the group tab bar renders: TOP/BOTTOM/NONE (DrawerTabBar names).
    // NONE hides tabs entirely, so the drawer always shows the All list.
    val drawerTabBar: DrawerTabBar = DrawerTabBar.TOP,
    // Tab type: CLASSIC (a bar under the label) or BUBBLE (a pill
    // behind it); DrawerTabStyle names.
    val drawerTabStyle: DrawerTabStyle = DrawerTabStyle.CLASSIC,
    // What each tab shows (DrawerTabContent names), and where the tabs sit
    // in their row (DrawerTabAlign names).
    val drawerTabContent: DrawerTabContent = DrawerTabContent.LABEL,
    val drawerTabAlign: DrawerTabAlign = DrawerTabAlign.START,
    // Isolate tabs: a sideways swipe on the list stays on the tab.
    val drawerTabsNoSwipe: Boolean = false,
    val drawerTabsLoop: Boolean = false,
    // The top row over the drawer list: the recently opened apps.
    val drawerFrequentRow: Boolean = true,
    // A second row above the apps: the first shortcuts of the most used apps
    // (SuggestedShortcuts). Off: the drawer shows what it always did.
    val drawerFrequentShortcuts: Boolean = false,
    // Shortcuts the user said not to suggest again (a Frequent shortcuts
    // entry's Don't suggest), as SuggestedShortcuts.key writes them. Empty:
    // every shortcut can be suggested, as before.
    val frequentShortcutsHidden: Set<String> = emptySet(),
    // The now-playing card at the top of the drawer while something plays.
    // Off: the drawer shows no cards for media, as before.
    val drawerMediaCard: Boolean = false,
    // Keep the scroll position across close/reopen instead of resetting to top.
    val drawerRememberPosition: Boolean = false,
    // Hide the drawer when an app is launched from it; false keeps it open
    // behind the launched app, which is the default.
    val drawerAutoClose: Boolean = false,
    // FOLDER-type groups render before apps in the drawer grid; false merges
    // them into the list alphabetically.
    val drawerFoldersFirst: Boolean = true,
    // Auto-generate FOLDER groups from on-device app categories.
    val smartFolders: Boolean = true,
    // Smart folders the user deleted, or a fresh install left out as too big,
    // by name: regenerating on an install leaves them out. Turning Smart
    // Folders on again clears it.
    val smartFoldersDismissed: Set<String> = emptySet(),
    // The smart-folder category the user picked for an app in its Edit
    // sheet, over the automatic one, as "userSerial/pkg/cls|CATEGORY"
    // (SmartCategoryPicks). An app not listed keeps its automatic category.
    val smartCategoryApps: Set<String> = emptySet(),
    val drawerIconScale: Float = 1f,
    // Extra padding around the drawer's app list, in dp per axis: the
    // columns share out what the sides leave, the rows what top and bottom
    // leave.
    val drawerPaddingH: Int = 0,
    val drawerPaddingV: Int = 0,
    // When on, the drawer follows iconScale and its scale slider hides. On
    // by default.
    val drawerMatchDesktop: Boolean = true,
    val drawerBgOpacity: Float = 1f,
    // On by default.
    val drawerFastScroller: Boolean = true,
    // Overscrolling past the bottom of the drawer list opens global search.
    val drawerPullToSearch: Boolean = false,
    // Open App Drawer options, for a swipe up bound to the drawer: a
    // small arrow above the dock that hints at the swipe, and a haptic tick
    // when the swipe starts pulling the drawer in. The arrow starts off
    // and the tick on.
    val drawerSwipeIndicator: Boolean = false,
    val drawerSwipeHaptic: Boolean = true,
    // Expand notifications option (the gear by Swipe down): a tick as
    // a swipe down pulls the shade. On by default.
    val swipeDownHaptic: Boolean = true,
    // Fast-scroller active-letter color; "" follows the drawer accent.
    val drawerScrubberColor: String = "",
    // The buttons inside the drawer search field (comma-joined
    // SearchBarChip names, see SearchBarButtons); "" = none. Play Store
    // until changed.
    val drawerActionButtons: String = "PLAY_STORE",
    // Apps living in TAB-type drawer groups leave the All tab (tab
    // isolation); folder-type groups always did.
    val drawerIsolateTabs: Boolean = false,
    val drawerSort: DrawerSort = DrawerSort.ALPHA,
    // The sort button at the top of the drawer's list. Off by default.
    val drawerSortButtons: Boolean = false,
    // On by default; it only shows with a work profile.
    val drawerWorkTab: Boolean = true,
    // Name of the group tab selected on open ("" = All), and whether the
    // implicit All tab is suppressed once groups exist.
    val drawerDefaultTab: String = "",
    val drawerHideAllTab: Boolean = false,
    // With the All tab hidden, the default tab shows All's top rows (recent
    // apps, frequent shortcuts, drawer cards). Off: they show nowhere then,
    // as before.
    val drawerTopRowsOnDefaultTab: Boolean = false,
    val labelSize: Int = 12,
    // Per-context (dock/drawer/folder) label overrides as one JSON document
    // (see ui/LabelConfig); "" = every context inherits the desktop labels.
    val labelConfig: String = "",
    // "" = default white; else #AARRGGBB.
    val labelColor: String = "",
    val labelShadow: Boolean = false,
    val drawerLabels: Boolean = true,
    val folderLabels: Boolean = true,
    val iconNormalize: Boolean = false,
    // ReshapeLegacy name (OFF/AUTO/ON); "" derives from the legacy
    // iconNormalize flag (true = AUTO, the old rescale-only behavior).
    // ON additionally bakes a plate behind raw legacy icons
    // ("Reshape legacy icons"), on out of the box.
    val reshapeLegacy: String = "ON",
    // Normalize icon size (#332): with Reshape legacy Off, legacy icons and
    // a pack's art shrink to the Material icon guidelines. On out of the
    // box, as in the reference.
    val iconNormalization: Boolean = true,
    // On by default. The shadow falls outside the icon, which keeps
    // its size (ShadowedIconDrawable).
    // The work-profile briefcase on the icons of work apps. On: the system
    // always drew it.
    val workBadge: Boolean = true,
    val iconShadow: Boolean = true,
    // Older app icons: an app's pre-adaptive bitmap icon in place of its
    // adaptive one, when it ships both (LegacyAppIcons). Off by default.
    val legacyIcons: Boolean = false,
    // IconGlass name (OFF/FROSTED/CLEAR/SMOKED/CUSTOM): icon backgrounds as glass.
    val iconGlass: IconGlass = IconGlass.OFF,
    // Custom glass's tint and sheen in percent, and its grain (CustomGlass),
    // for icons and search bars set to Custom. The defaults draw it as Frosted.
    val iconGlassCustomTint: Int = CustomGlass.DEFAULT_TINT,
    val iconGlassCustomSheen: Int = CustomGlass.DEFAULT_SHEEN,
    val iconGlassCustomGrain: Boolean = true,
    // A short bar under any icon that has a swipe action bound. An icon swipe
    // is invisible without it, so it stays on by default; it only ever draws
    // on icons that actually carry one.
    val iconSwipeIndicator: Boolean = true,
    // Draw adaptive icons' monochrome layer, palette-tinted (API 33+).
    val themedIcons: Boolean = false,
    // Synthesize a monochrome layer for apps that ship none (D8). On, so
    // Themed icons alone themes every app.
    val themedIconsAutogen: Boolean = true,
    // Screen-lock mechanism: ACCESSIBILITY (default) or DEVICE_ADMIN.
    val lockMethod: LockMethod = LockMethod.ACCESSIBILITY,
    val badgeColor: String = "",
    val badgePosition: BadgePosition = BadgePosition.TOP_RIGHT,
    val badgeScale: Float = 1f,
    // Numeric dots' number color; "" = white.
    val badgeTextColor: String = "",
    // Numeric dots' corners, 0 = square .. 100 = round (Corner radius).
    val badgeCornerRadius: Int = BadgeLimits.CORNER_ROUND,
    // A thin dark ring around every badge (Outline).
    val badgeOutline: Boolean = true,
    // The badge centred near the icon's corner, half outside it (#250).
    val badgeOnCorner: Boolean = false,
    val folderPreviewStyle: FolderPreviewStyle = FolderPreviewStyle.GRID,
    // Draw the first member large in the preview, remaining members small.
    val folderPrioritizeFirst: Boolean = false,
    // 0 = derive from member count.
    val folderColumns: Int = 0,
    // The most rows an open folder shows before it scrolls or pages; 0 = as
    // many as fit, as it always did.
    val folderRows: Int = 0,
    val folderCloseOnLaunch: Boolean = true,
    // Scale of member icons inside the open folder window; matchDesktop
    // follows iconScale instead and hides the slider.
    val folderIconScale: Float = 1f,
    val folderMatchDesktop: Boolean = false,
    // Title text in the open folder window (the edit button stays).
    val folderShowName: Boolean = true,
    // The folder window's app count, between its name and its menu button.
    val folderShowCount: Boolean = false,
    // WINDOW = anchored popup card; IMMERSIVE = full-screen folder (FolderMode).
    val folderMode: FolderMode = FolderMode.WINDOW,
    // IMMERSIVE only: the card sits at the bottom of the screen instead of
    // its middle. Off: the middle, as it always was.
    val folderAlignBottom: Boolean = false,
    // Drop shadow under the folder card. Off flattens it onto the wallpaper,
    // which is what a translucent folder surface usually wants.
    val folderShadow: Boolean = true,
    // VERTICAL scrolls the folder grid; HORIZONTAL, the default, pages it
    // (FolderScroll).
    val folderScroll: FolderScroll = FolderScroll.HORIZONTAL,
    // IconShape name clipping the folder preview plate; "" = the default
    // rounded plate.
    val folderIconShape: String = "",
    // 2dp FOLDER-accent stroke around the plate.
    val folderIconOutline: Boolean = false,
    // Plate uses the resolved FOLDER window surface instead of the
    // translucent default plate.
    val folderMatchWindowColor: Boolean = false,
    // The folder icon plate while it doesn't match the window; "" = the
    // see-through white default.
    val folderPlateColor: String = "",
    // Badge folder icons with the summed unread count of their members.
    val folderBadges: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    // SCHEDULE mode's dark window, minutes since midnight; end < start wraps
    // past midnight (defaults: 19:00-07:00).
    val themeScheduleStart: Int = 1140,
    val themeScheduleEnd: Int = 420,
    // Pure black: the theme's dark shades go true black while the theme is
    // dark (ui/theme/PureBlack). Off by default.
    val pureBlack: Boolean = false,
    val accentColor: AccentColor = AccentColor.BLUE,
    // "" = follow the theme; else #AARRGGBB.
    val drawerBgColor: String = "",
    val folderBgColor: String = "",
    // Style engine: where tonal palettes come from (SYSTEM/WALLPAPER/CUSTOM),
    // the CUSTOM seed as #RRGGBB, and per-surface overrides as one JSON
    // document (see ui/theme/StyleConfig).
    val paletteSource: PaletteSourceMode = PaletteSourceMode.SYSTEM,
    val paletteSeed: String = "",
    val styleConfig: String = "",
    // Corner clip radius for widget host views in dp; 0 = no clip.
    val widgetCornerRadius: Int = 16,
    // Colours for the widgets that use the system palette (Android 14 and up).
    val widgetColorMode: WidgetColorMode = WidgetColorMode.DEFAULT,
    val widgetColorAccent: com.hypernova.launcher.ui.theme.AccentColor = com.hypernova.launcher.ui.theme.AccentColor.BLUE,
    // The Custom colour mode's colour as #AARRGGBB ("" wears widgetColorAccent).
    val widgetColorCustom: String = "",
    // The status bar's shade; the dock's follows it until its own switch
    // is used (DockShadow).
    val showScrims: Boolean = false,
    val dockShadow: DockShadow = DockShadow.FOLLOW,
    val wallpaperZoom: Boolean = true,
    // New installs go on the home screen. On by default.
    val autoAddApps: Boolean = true,
    // Where they go (AutoAddPlace): the first free spot by default, as before.
    val autoAddPlace: AutoAddPlace = AutoAddPlace.FIRST_FREE,
    // The page for AutoAddPlace.PAGE, from 0.
    val autoAddPage: Int = 0,
    // A work profile's installs too. Off by default: only the launcher's
    // own user's were ever added.
    val autoAddWorkApps: Boolean = false,
    val labelFont: LabelFont = LabelFont.DEFAULT,
    // One line everywhere by default: a wrapped name reads as a
    // broken word ("OpenWeathe" over "r"). Per-surface overrides in
    // labelConfig can still allow two lines.
    val labelSingleLine: Boolean = true,
    // With two-line labels, drawer and folder rows keep room for a second
    // line even when none of their labels wraps, so every row of icons is
    // spaced the same (#347). Off by default. labelEvenRows is v0.2.9's one
    // switch for both, read as both until either page's switch is used
    // (LabelStyler.evenRowsWrites).
    val labelEvenRows: Boolean = false,
    val drawerEvenRows: Boolean = false,
    val folderEvenRows: Boolean = false,
    val dockInfiniteScroll: Boolean = false,
    // When on, the dock follows iconScale and the dock scale slider hides.
    // On by default.
    val dockMatchDesktop: Boolean = true,
    // The dock draws over the workspace instead of reserving bottom space.
    // A phone on its side stands the dock up as a column at its bottom
    // edge (SideDock). Off: the dock stays a row under the page, as it was.
    val dockSideLandscape: Boolean = false,
    // The edge the side dock stands on: following the navigation bar (the
    // phone's bottom), as it always did, or pinned left or right.
    val dockSideEdge: com.hypernova.launcher.ui.SideDockEdge = com.hypernova.launcher.ui.SideDockEdge.NAV_BAR,
    // A large screen (smallest width 600dp and up) held upright stands its
    // dock up as a column too. Off: its dock stays a row, as it was.
    val dockSideLargePortrait: Boolean = false,
    // Beside a side dock, the desktop search bar stands up as a pill next
    // to the column instead of lying across the bottom (SideDock.pillShown).
    // Off: it stays at the bottom, as it was.
    val dockSideSearchPill: Boolean = false,
    val dockOverlay: Boolean = false,
    val dockAutoClose: Boolean = false,
    val dockRememberPosition: Boolean = false,
    // Extra padding inside the dock bar, in dp per axis.
    val dockPaddingH: Int = 0,
    val dockPaddingV: Int = 0,
    // Global search: web engine (WebProvider name) and per-provider toggles.
    val searchWebProvider: WebProvider = WebProvider.GOOGLE,
    // The search URL for the Custom engine, %s where the query goes.
    val searchWebCustomUrl: String = "",
    val searchContacts: Boolean = false,
    // Upcoming calendar events by title in the search window (needs READ_CALENDAR).
    val searchCalendar: Boolean = false,
    // How far ahead calendar search looks; a month, as it always did.
    val searchCalendarRange: com.hypernova.launcher.search.CalendarSearchRange =
        com.hypernova.launcher.search.CalendarSearchRange.MONTH,
    // The calendars calendar search leaves out, by CalendarSearchOptions.key.
    // Empty: every calendar, as it always was, and new ones join by themselves.
    val searchCalendarExcluded: Set<String> = emptySet(),
    val searchShortcuts: Boolean = true,
    // Folder names (workspace and drawer groups) as search results. Off by
    // default.
    val searchFolders: Boolean = false,
    // Search window presentation: IMMERSIVE (full-screen, the original) or
    // WINDOW (floating rounded card).
    val searchWindowMode: SearchWindowMode = SearchWindowMode.IMMERSIVE,
    // App results as one horizontal strip instead of vertical rows. On by
    // default.
    val searchAppsOneRow: Boolean = true,
    // Contacts as cards with call/message actions instead of plain rows. On
    // by default; it only matters once contact search is on.
    val searchContactCards: Boolean = true,
    // Custom cards match by name and render as full cards in the results.
    val searchCards: Boolean = true,
    val searchCalculator: Boolean = true,
    // A web or IP address typed in full becomes an Open row, and Enter opens
    // it (LinkSearchProvider). On by default, as it always was.
    val searchAddresses: Boolean = true,
    // Apps hidden from the drawer still turn up in search. Off by default.
    val searchHiddenApps: Boolean = false,
    val searchHistory: Boolean = true,
    // Sets IME_FLAG_NO_PERSONALIZED_LEARNING on the search field. On by
    // default.
    val searchPrivateKeyboard: Boolean = true,
    // The "Search" text in the search window's empty field (#324), as the
    // drawer field's own switch. On by default.
    val searchWindowHint: Boolean = true,
    // Long-pressing a recent search offers to keep it as a home-screen
    // shortcut that re-runs the query.
    val searchQueryShortcuts: Boolean = true,
    // Replace (the search-bar menu): an app widget standing in for the
    // built-in desktop bar. 0 = the built-in bar. The id dies with the host,
    // so a restore keeps the provider and re-binds.
    val searchBarWidgetId: Int = 0,
    val searchBarWidgetProvider: String = "",
    // Which alternate-target chips the results row offers, in order
    // (SearchChip names); "" = the built-in four, "NONE" = no row.
    val searchChips: String = "",
    // The order of the search results' groups (#73), as SearchSection names;
    // "" = the order they always had (SearchSection.decode).
    val searchSectionOrder: String = "",
    // Pressing home while already on the default page opens search. Kept for
    // compat: homeButtonAction supersedes it ("" derives from this flag).
    val homeSearch: Boolean = false,
    // Home re-press action (HomeButtonAction); "" = derive from homeSearch.
    // The app drawer by default.
    val homeButtonAction: String = "OPEN_DRAWER",
    // On: the first home press returns to the main page and only a second one
    // runs the action (the behavior before this pref existed). Off runs the
    // action straight away, wherever the workspace was.
    val homeButtonOnMainPage: Boolean = true,
    // On (the default): Home from an app, from recents or the screen turning
    // off goes to the default page. Off keeps the page the user left (#317).
    val homeReturnToDefaultPage: Boolean = true,
    // Back pressed on an idle home screen (nothing open for it to close):
    // the action it runs (BackButtonAction), stored as the Home button's is.
    // "NONE" by default, so Back does nothing there, as it always did (#59).
    val backButtonAction: String = "NONE",
    // Desktop/drawer search bar configuration as one JSON document (see
    // ui/SearchBarConfig); "" = defaults (no desktop bar, local drawer filter).
    val searchBarConfig: String = "",
    // Notification title/text lines at the top of the item popup menu.
    val popupNotifications: Boolean = true,
    // App-shortcut rows render inside a rounded inner card (C3). On by
    // default.
    val popupCardBg: Boolean = true,
    // "Visually group shortcuts": the shortcut and notification rows
    // stand apart from the menu as tiles of their own.
    val popupGroupShortcuts: Boolean = false,
    // The menu's own actions (Remove, Widgets, App info...) as one row of
    // icons, named by their tooltips, instead of a labelled row each.
    val popupActionIcons: Boolean = false,
    // Long-press menu layout (ui/PopupMenuStyle name): BLOCK/PILLS/ANDROID12.
    val popupStyle: PopupMenuStyle = PopupMenuStyle.BLOCK,
    // Optional popup rows (ui/HypernovaPopupMenu PopupRows tokens, comma
    // joined). "" = defaults; "NONE" = explicitly none.
    val popupItemsHome: String = "",
    val popupItemsDrawer: String = "",
    // Top drop-target bar (Remove / Edit / App info / Uninstall) during item drags.
    // Off by default: it was removed once by choice, so it returns opt-in.
    val dropTargets: Boolean = false,
    // With the drop targets showing, the home page shrinks under them while
    // a drag lasts. Off: the page stays full size, as it always did.
    val dropTargetsZoom: Boolean = false,
    // The workspace rocks gently while an item is dragged. On: it always did.
    val dragWiggle: Boolean = true,
    // A drag let go on a home page with no room lands on the next page with
    // room (a new one under the page limit), as a tapped add does. Off: it
    // flies back with "No room on this page", as it always did.
    val dropToNextPage: Boolean = false,
    // Undo snackbar after a workspace item removal.
    val undoRemove: Boolean = true,
    // Master animation kill switch consulted via ui/Animations.enabled.
    val disableAnimations: Boolean = false,
    // Playback speed multiplier (ui/AnimationSpeed): RELAXED or FAST.
    val animationSpeed: AnimationSpeed = AnimationSpeed.RELAXED,
    // App-launch transition style (ui/LaunchAnimation name). REVEAL is the
    // pre-phase-6 clip-reveal behavior; Adaptive icon is the default.
    val launchAnimation: LaunchAnimation = LaunchAnimation.ADAPTIVE_ICON,
    // System chrome: status bar hidden on the launcher, forced icon tint
    // (ui/StatusBarIcons name; AUTO follows the theme), nav bar transparency.
    val hideStatusBar: Boolean = false,
    val darkStatusIcons: StatusBarIcons = StatusBarIcons.AUTO,
    val transparentNav: Boolean = true,
    // Nav bar button tint (ui/NavBarButtons); AUTO follows the theme.
    val navBarButtons: NavBarButtons = NavBarButtons.AUTO,
    // The status bar's twin of transparentNav: off paints it black over the
    // wallpaper instead of letting the wallpaper through.
    val transparentStatus: Boolean = true,
    // Allow the launcher activity to rotate to landscape.
    val homeRotation: Boolean = false,
    // HomeOrientation name (DEFAULT/AUTO_ROTATE/PORTRAIT/LANDSCAPE); ""
    // derives from the legacy homeRotation flag (true = AUTO_ROTATE).
    val homeOrientation: String = "",
    // Auto-rotate may also turn the home screen upside down (reverse
    // portrait). Off keeps the system's own rotations, as before.
    val homeUpsideDown: Boolean = false,
    // Feed page (Phase 7): master toggle, the left-edge-swipe open path, and
    // which built-in sections/cards render. Calendar/contacts stay off by
    // default because they are permission-gated. The page itself starts on.
    val feedEnabled: Boolean = true,
    val feedEdgeSwipe: Boolean = true,
    val feedShowSearch: Boolean = true,
    // Opening the feed opens the search window, keyboard up, at once. Off:
    // the feed just opens, as it always did. Needs the feed's search bar.
    val feedAutoKeyboard: Boolean = false,
    // The feed page's light or dark apart from the launcher's. Follow: the launcher's.
    val feedTheme: FeedTheme = FeedTheme.FOLLOW,
    // How the feed comes in: over the desktop, which fades under it (Overlay,
    // as it always has), or as a page that pushes the desktop aside (Page).
    val feedTransition: FeedTransition = FeedTransition.OVERLAY,
    // The buttons at the feed bar's right end, as drawerActionButtons; the
    // date and Settings (the Feed page) until changed.
    val feedBarButtons: String = "DATE,SETTINGS",
    val feedShowFrequent: Boolean = true,
    // A strip of app shortcuts pulled from the most-launched apps (D7).
    val feedShowShortcuts: Boolean = true,
    val feedShowMedia: Boolean = true,
    val feedShowCalendar: Boolean = false,
    // The calendar card's look-ahead in days (1..30) and its most events
    // (1..20); a week and five, as the card always showed, until changed.
    val feedCalendarDays: Int = 7,
    val feedCalendarEvents: Int = 5,
    // Leave out events whose invitation the user declined; off, as before.
    val feedCalendarHideDeclined: Boolean = false,
    val feedShowContacts: Boolean = false,
    // How many starred contacts that card shows, 1..16; eight, as it
    // always showed, until changed.
    val feedContactsCount: Int = 8,
    // The feed's latest photos, latest screenshots and games cards.
    val feedShowPhotos: Boolean = false,
    // The albums (MediaStore folder names) the Latest photos card shows.
    // Empty: every picture outside Screenshots, as it always was.
    val feedPhotosAlbums: Set<String> = emptySet(),
    val feedShowScreenshots: Boolean = false,
    val feedShowGames: Boolean = false,
    // The feed card of the most used apps' shortcuts (not feedShowShortcuts, which defaults on).
    val feedShowFrequentShortcuts: Boolean = false,
    // How many rows of suggested-shortcut pills the feed shows
    // ("Suggested shortcuts rows"), 1..3.
    val feedShortcutRows: Int = 1,
    // Labs used to be hidden until volume down was held on the settings
    // root; it is always listed since 2026-11-11 and this is no longer read.
    // Kept so the key 0.1.8 stored stays a known setting (PrefRegistryTest).
    val labsEnabled: Boolean = false,
    // Labs' switches.
    // The app's component name in its edit sheet, for icon theme makers.
    val labsShowComponent: Boolean = false,
    // Export PNG in a desktop item's long-press menu.
    val labsExportPng: Boolean = false,
    // The grid pickers offer GridLimits' big sizes.
    val labsBigGrid: Boolean = false,
    // Export icons draws each app the way the launcher does (shape, themed
    // colours, glass, its Edit), work apps included, instead of the app's
    // own icon. Off: the original icons, as Export icons always saved.
    val labsExportAsShown: Boolean = false
)

object BadgeLimits {
    // badgeCornerRadius at its roundest: a circle, the look before the
    // setting existed.
    const val CORNER_ROUND = 100
}

// How a drawer group renders: a filter tab (the original behavior) or a
// folder icon inside the drawer grid.
enum class DrawerGroupType {
    TAB,
    FOLDER;

    companion object {
        fun fromName(name: String?): DrawerGroupType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: TAB
    }
}

data class DrawerGroup(
    val name: String,
    val members: Set<String>,
    val order: Int = Int.MAX_VALUE,
    val type: DrawerGroupType = DrawerGroupType.TAB,
    // Set on groups generated by Smart Folders so disabling the feature can
    // remove exactly those and leave user-created groups alone.
    val smart: Boolean = false,
    // "Keep apps in main app tab": true leaves the group's apps in the
    // All list as well, false takes them out of it. Null is a group from
    // before the choice existed, which keeps its old behaviour: a folder's
    // apps leave the list, a tab's follow the old global Isolate tabs switch
    // (see LauncherViewModel.leavesMainList).
    val keepInMain: Boolean? = null,
    // A folder's own icon, as a placed folder has: a pack drawable (both or
    // neither) or a picked photo, and Reshape off in iconRaw.
    val iconPack: String? = null,
    val iconName: String? = null,
    val iconBase64: String? = null,
    val iconRaw: Boolean = false,
    // The group's identity: what tabs (folder keys), the default tab and
    // every edit look it up by. The name is only a label, so two groups may
    // share one. A group stored before ids existed has its name as its id,
    // which is what tabs and the default tab already hold for it; a new
    // group gets a fresh one (newId).
    val id: String = name,
    // A drawer folder whose apps were dragged into an order of their own
    // (#76): its card and preview list them in members' order. False, as
    // every group from before it, follows the drawer's order.
    val manualOrder: Boolean = false,
    // A folder's Hide label, as a placed folder has (LauncherItem.hideLabel).
    // Never set on a tab. False on every group saved before it.
    val hideLabel: Boolean = false
) {
    // As LauncherItem.shownLabel.
    val shownLabel: String get() = if (hideLabel) "" else name

    val hasCustomIcon: Boolean get() = iconName != null || !iconBase64.isNullOrEmpty()

    // A home or dock folder made from this drawer folder (Add to Home, or
    // a drag) wears the same icon: the pack drawable, else the photo, and
    // Reshape as it was set.
    fun withIconOn(folder: LauncherItem): LauncherItem {
        if (!hasCustomIcon) return folder
        val packIcon = iconName != null
        return folder.copy(
            customIconPack = iconPack.takeIf { packIcon },
            customIconName = iconName,
            iconBase64 = iconBase64.takeIf { !packIcon },
            iconRaw = iconRaw
        )
    }


    // "Name|key1,key2|order|type|smart|keep" - the order segment is absent in
    // pre-v2 entries and decodes as MAX_VALUE, which sorts after explicitly
    // ordered groups. The type (v5) and smart (v5) segments are absent in
    // older entries and decode as TAB/user-created; old builds split('|') and
    // read parts 0..2, so a FOLDER group degrades to a TAB there. The keep
    // segment is "keep", "move" or absent (null). A custom icon adds pack,
    // name, "raw" and photo after it; none of them can hold a "|". An id
    // other than the name comes last; an entry without one has its name as
    // its id, so groups stored before ids keep the identity tabs hold them by.
    // A folder in an order of its own has "ordered" after the id (written
    // then even when it is the name); old builds ignore it. A folder whose
    // label is hidden ends with "hide" one place further on, after an empty
    // order segment when it is not ordered. The original project writes "hide"
    // straight after the id, in the order segment; that reads too.
    fun encode(): String {
        val base = "$name|${members.joinToString(",")}|$order|${type.name}|${if (smart) SMART_MARKER else ""}"
        val keep = when (keepInMain) {
            null -> ""
            true -> KEEP_MARKER
            false -> MOVE_MARKER
        }
        val raw = if (iconRaw) RAW_MARKER else ""
        val icon = "${iconPack.orEmpty()}|${iconName.orEmpty()}|$raw|${iconBase64.orEmpty()}"
        val ordered = if (manualOrder) ORDERED_MARKER else ""
        return when {
            hideLabel -> "$base|$keep|$icon|$id|$ordered|$HIDE_MARKER"
            manualOrder -> "$base|$keep|$icon|$id|$ORDERED_MARKER"
            // An id other than the name follows every other segment.
            id != name -> "$base|$keep|$icon|$id"
            hasCustomIcon -> "$base|$keep|$icon"
            keepInMain == null -> base
            else -> "$base|$keep"
        }
    }

    companion object {
        const val SMART_MARKER = "smart"
        private const val KEEP_FIELD = 5
        private const val KEEP_MARKER = "keep"
        private const val MOVE_MARKER = "move"
        private const val ICON_PACK_FIELD = 6
        private const val ICON_NAME_FIELD = 7
        private const val ICON_RAW_FIELD = 8
        private const val ICON_PHOTO_FIELD = 9
        private const val ID_FIELD = 10
        private const val ORDER_FIELD = 11
        private const val ORDERED_MARKER = "ordered"
        private const val HIDE_LABEL_FIELD = 12
        private const val HIDE_MARKER = "hide"
        private const val RAW_MARKER = "raw"
        private const val ID_PREFIX = "#"

        // A fresh id: "#" and 12 random hex digits, never a ',' or
        // '|'. A group named exactly that from before ids is not a concern.
        fun newId(): String =
            ID_PREFIX + java.util.UUID.randomUUID().toString().replace("-", "").take(ID_LENGTH)

        private const val ID_LENGTH = 12

        fun decode(raw: String): DrawerGroup? {
            val parts = raw.split('|')
            val name = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
            val members = parts.getOrNull(1).orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
                .toSet()
            val order = parts.getOrNull(2)?.toIntOrNull() ?: Int.MAX_VALUE
            val type = DrawerGroupType.fromName(parts.getOrNull(3))
            val smart = parts.getOrNull(4) == SMART_MARKER
            val keepInMain = when (parts.getOrNull(KEEP_FIELD)) {
                KEEP_MARKER -> true
                MOVE_MARKER -> false
                else -> null
            }
            return DrawerGroup(
                name, members, order, type, smart, keepInMain,
                iconPack = parts.getOrNull(ICON_PACK_FIELD)?.ifEmpty { null },
                iconName = parts.getOrNull(ICON_NAME_FIELD)?.ifEmpty { null },
                iconBase64 = parts.getOrNull(ICON_PHOTO_FIELD)?.ifEmpty { null },
                iconRaw = parts.getOrNull(ICON_RAW_FIELD) == RAW_MARKER,
                id = parts.getOrNull(ID_FIELD)?.takeIf { it.isNotBlank() } ?: name,
                manualOrder = parts.getOrNull(ORDER_FIELD) == ORDERED_MARKER,
                // Ours one place after the order's; upstream's in it.
                hideLabel = parts.getOrNull(HIDE_LABEL_FIELD) == HIDE_MARKER ||
                    parts.getOrNull(ORDER_FIELD) == HIDE_MARKER
            )
        }
    }
}

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val exportedAtEpochMs: Long,
    val model: LauncherModel,
    val prefs: LauncherPrefs,
    // Launch counts and recent apps and searches (#111), only in an export
    // taken with Include usage data on. Left out of the file altogether when
    // there is none, so a backup without it reads as one always did; a file
    // without the key, any older one, decodes to null.
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val usage: BackupUsage? = null,
    // Home profiles (#132): the saved layouts, and which of them the layout
    // above is, written only when there are any. A file without the keys,
    // any older one, decodes to none, and its restore keeps this phone's.
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val homeProfiles: List<HomeProfile>? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val activeHomeProfile: String? = null
)

// Serializable for AppListCache, the drawer's list kept between runs.
@Serializable
data class LaunchableApp(
    val packageName: String,
    val className: String,
    val label: String,
    val userSerial: Long = 0L,
    val installTime: Long = 0L,
    // Resolved from the app's override so list surfaces can honor it.
    val hideLabel: Boolean = false,
    // In the private space: drawer and search only, never the home screen.
    val privateSpace: Boolean = false,
    // In a work profile: the drawer's Work tab. A clone profile's apps
    // (dual apps) are not work apps and stay on the personal list.
    val work: Boolean = false,
    // Resolved from the app's override (searchKeywords, #116) like
    // hideLabel; never written to the list cache.
    @kotlinx.serialization.Transient
    val keywords: List<String> = emptyList()
)

data class PrivateSpace(
    val userSerial: Long,
    val locked: Boolean,
    // The system setting that hides the space's entry point while locked.
    val hiddenWhenLocked: Boolean
)
